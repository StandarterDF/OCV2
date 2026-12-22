package pro.opencode.mobile.data

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

/**
 * Microphone capture on raw AudioRecord instead of MediaRecorder: we need reliable
 * per-chunk loudness for the live waveform (MediaRecorder.maxAmplitude returns 0 or
 * near-zero peaks on many devices/emulators), and raw PCM lets us compute RMS directly.
 * The recording is saved as a 16 kHz mono 16-bit WAV that all ASR providers accept.
 */
class VoiceCapture(
    private val output: File,
    private val sampleRate: Int = VOICE_WAV_SAMPLE_RATE,
) {
    /** Latest smoothed visual level 0..1, written by the capture thread. */
    @Volatile
    var lastLevel: Float = 0f
        private set

    @Volatile
    private var running = false
    private var record: AudioRecord? = null
    private var worker: Thread? = null
    private val pcm = ByteArrayOutputStream(sampleRate * 2 * 8)
    private var smoothed = 0f

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) return false
        val bufferBytes = max(minBuf * 2, sampleRate * 2 / 20)
        val r = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes,
            )
        }.getOrNull() ?: return false
        if (r.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { r.release() }
            return false
        }
        val started = runCatching { r.startRecording() }.isSuccess &&
            r.recordingState == AudioRecord.RECORDSTATE_RECORDING
        if (!started) {
            runCatching { r.release() }
            return false
        }
        record = r
        running = true
        val chunk = ByteArray(max(640, sampleRate * 2 / 50)) // ~20 ms
        worker = Thread {
            while (running) {
                val n = try {
                    r.read(chunk, 0, chunk.size)
                } catch (_: Exception) {
                    -1
                }
                if (n > 0) {
                    pcm.write(chunk, 0, n)
                    val target = pcm16RmsLevel(chunk, n)
                    // Fast attack, slower decay so the bars punch on syllables and settle smoothly.
                    smoothed = if (target > smoothed) {
                        smoothed + (target - smoothed) * 0.65f
                    } else {
                        smoothed * 0.86f + target * 0.14f
                    }
                    lastLevel = smoothed.coerceIn(0f, 1f)
                } else if (n < 0) {
                    break
                }
            }
        }.apply {
            name = "voice-capture"
            isDaemon = true
            start()
        }
        return true
    }

    /** Stops capture, writes the WAV file and returns true if any audio was recorded. */
    fun stop(): Boolean {
        running = false
        val r = record
        runCatching { r?.stop() }
        worker?.let { w -> runCatching { w.join(800) } }
        runCatching { r?.release() }
        record = null
        worker = null
        val data = pcm.toByteArray()
        lastLevel = 0f
        if (data.size < 2) return false
        return runCatching {
            output.writeBytes(pcm16ToWav(data, sampleRate))
            output.length() > 44
        }.getOrDefault(false)
    }

    /** Stops capture and discards everything without touching the output file. */
    fun cancel() {
        running = false
        val r = record
        runCatching { r?.stop() }
        worker?.let { w -> runCatching { w.join(400) } }
        runCatching { r?.release() }
        record = null
        worker = null
        lastLevel = 0f
    }
}
