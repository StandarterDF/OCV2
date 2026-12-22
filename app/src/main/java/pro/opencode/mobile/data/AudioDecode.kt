package pro.opencode.mobile.data

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.ByteArrayOutputStream

/**
 * Decodes the MediaRecorder M4A/AAC recording to mono 16-bit PCM and resamples it to 16 kHz,
 * returning a WAV that both DeepSeek ASR (PCM WAV, ≤ 8 MiB, ≤ 120 s) and Google Cloud
 * Speech-to-Text (LINEAR16) accept.
 */
object AudioDecoder {
    fun decodeToWav16k(path: String): WavAudio? {
        // Already a WAV from VoiceCapture: no codec round-trip needed.
        runCatching {
            val raw = java.io.File(path).readBytes()
            if (raw.size >= 44 && String(raw, 0, 4, Charsets.US_ASCII) == "RIFF") {
                decodeWavTo16k(raw)?.let { return it }
            }
        }
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(path)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            val fmt = format ?: return null
            if (trackIndex < 0) return null
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            val channels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1) else 1

            extractor.selectTrack(trackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(fmt, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            val pcmOut = ByteArrayOutputStream()
            var inputDone = false
            var outputDone = false
            val deadline = System.currentTimeMillis() + 30_000L
            while (!outputDone && System.currentTimeMillis() < deadline) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)
                        if (buf != null) {
                            val size = extractor.readSampleData(buf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx >= 0 -> {
                        if (info.size > 0) {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null) {
                                val chunk = ByteArray(info.size)
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                outBuf.get(chunk)
                                pcmOut.write(if (channels <= 1) chunk else downmix(chunk, channels))
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        // Decoder output format (sample rate/channels) arrived; keep collecting PCM.
                    }
                }
            }
            val pcm = pcmOut.toByteArray()
            if (pcm.isEmpty()) return null
            val mono16k = resamplePcm16Mono(pcm, sampleRate, VOICE_WAV_SAMPLE_RATE)
            if (mono16k.isEmpty()) return null
            return WavAudio(pcm16ToWav(mono16k, VOICE_WAV_SAMPLE_RATE), VOICE_WAV_SAMPLE_RATE)
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Averages interleaved 16-bit PCM channels into mono. */
    private fun downmix(pcm: ByteArray, channels: Int): ByteArray {
        val frames = pcm.size / (2 * channels)
        if (frames <= 0) return ByteArray(0)
        val mono = ByteArray(frames * 2)
        for (f in 0 until frames) {
            var sum = 0
            for (c in 0 until channels) {
                val idx = (f * channels + c) * 2
                val lo = pcm[idx].toInt() and 0xFF
                val hi = pcm[idx + 1].toInt()
                sum += ((hi shl 8) or lo).toShort().toInt()
            }
            val v = (sum / channels).coerceIn(-32768, 32767)
            mono[f * 2] = (v and 0xFF).toByte()
            mono[f * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        return mono
    }
}
