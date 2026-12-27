package pro.opencode.mobile.data

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/** One selectable recognition language of tinyasr and the model file that contains it. */
data class TinyAsrLanguage(val code: String, val title: String, val modelId: String)

/** tinyasr model files (sizes are the compressed `.tzf.gz` downloads from the upstream repository). */
object TinyAsrCatalog {
    val models: Map<String, Long> = linkedMapOf(
        "en-ru-uk" to 33_400_935L,
        "en-es-it-pt" to 32_201_841L,
        "en-fa" to 30_111_631L,
        "fa" to 35_815_700L,
        "fr-de" to 32_274_593L,
        "ar" to 31_288_207L,
        "hi-mr-ur" to 31_845_599L,
        "bn" to 35_834_382L,
        "zh" to 37_248_441L,
        "ja" to 38_764_152L,
        "ko" to 37_771_646L,
        "vi" to 36_794_081L,
        "th-lo" to 36_804_890L,
        "id-ms" to 31_307_751L,
        "tr-az" to 31_313_514L,
        "pl-cs-sk" to 31_813_790L,
        "ro-sq" to 36_809_390L,
        "nl-sv-no-da-is-af" to 38_278_216L,
        "el" to 35_845_004L,
        "he" to 37_799_563L,
        "hu-fi-et" to 37_774_766L,
        "bg-sr-hr-bs-sl-mk" to 36_792_926L,
        "kk-ky" to 37_766_871L,
        "ku" to 36_787_172L,
        "ka-hy" to 36_813_389L,
        "lt-lv" to 36_807_639L,
        "mn" to 36_715_471L,
        "my" to 35_838_550L,
        "tg" to 36_742_404L,
        "tk" to 36_728_359L,
        "tt-ba" to 37_754_690L,
        "uz" to 34_192_850L,
        "am" to 36_730_123L,
        "ta-te-kn-ml" to 38_749_394L,
        "gu-bn-pa-si-or-as" to 38_290_793L,
        "yue" to 39_728_127L,
        "be" to 36_771_925L,
    )

    const val VAD_SIZE_BYTES = 1_936_861L
    const val PARA_SIZE_BYTES = 714_848L

    val languages: List<TinyAsrLanguage> = listOf(
        TinyAsrLanguage("ru", "Русский", "en-ru-uk"),
        TinyAsrLanguage("en", "Английский", "en-ru-uk"),
        TinyAsrLanguage("uk", "Украинский", "en-ru-uk"),
        TinyAsrLanguage("es", "Испанский", "en-es-it-pt"),
        TinyAsrLanguage("it", "Итальянский", "en-es-it-pt"),
        TinyAsrLanguage("pt", "Португальский", "en-es-it-pt"),
        TinyAsrLanguage("fa", "Персидский", "fa"),
        TinyAsrLanguage("fr", "Французский", "fr-de"),
        TinyAsrLanguage("de", "Немецкий", "fr-de"),
        TinyAsrLanguage("ar", "Арабский", "ar"),
        TinyAsrLanguage("hi", "Хинди", "hi-mr-ur"),
        TinyAsrLanguage("mr", "Маратхи", "hi-mr-ur"),
        TinyAsrLanguage("ur", "Урду", "hi-mr-ur"),
        TinyAsrLanguage("bn", "Бенгальский", "bn"),
        TinyAsrLanguage("zh", "Китайский", "zh"),
        TinyAsrLanguage("ja", "Японский", "ja"),
        TinyAsrLanguage("ko", "Корейский", "ko"),
        TinyAsrLanguage("vi", "Вьетнамский", "vi"),
        TinyAsrLanguage("th", "Тайский", "th-lo"),
        TinyAsrLanguage("lo", "Лаосский", "th-lo"),
        TinyAsrLanguage("id", "Индонезийский", "id-ms"),
        TinyAsrLanguage("ms", "Малайский", "id-ms"),
        TinyAsrLanguage("tr", "Турецкий", "tr-az"),
        TinyAsrLanguage("az", "Азербайджанский", "tr-az"),
        TinyAsrLanguage("pl", "Польский", "pl-cs-sk"),
        TinyAsrLanguage("cs", "Чешский", "pl-cs-sk"),
        TinyAsrLanguage("sk", "Словацкий", "pl-cs-sk"),
        TinyAsrLanguage("ro", "Румынский", "ro-sq"),
        TinyAsrLanguage("sq", "Албанский", "ro-sq"),
        TinyAsrLanguage("nl", "Нидерландский", "nl-sv-no-da-is-af"),
        TinyAsrLanguage("sv", "Шведский", "nl-sv-no-da-is-af"),
        TinyAsrLanguage("no", "Норвежский", "nl-sv-no-da-is-af"),
        TinyAsrLanguage("da", "Датский", "nl-sv-no-da-is-af"),
        TinyAsrLanguage("is", "Исландский", "nl-sv-no-da-is-af"),
        TinyAsrLanguage("af", "Африкаанс", "nl-sv-no-da-is-af"),
        TinyAsrLanguage("el", "Греческий", "el"),
        TinyAsrLanguage("he", "Иврит", "he"),
        TinyAsrLanguage("hu", "Венгерский", "hu-fi-et"),
        TinyAsrLanguage("fi", "Финский", "hu-fi-et"),
        TinyAsrLanguage("et", "Эстонский", "hu-fi-et"),
        TinyAsrLanguage("bg", "Болгарский", "bg-sr-hr-bs-sl-mk"),
        TinyAsrLanguage("sr", "Сербский", "bg-sr-hr-bs-sl-mk"),
        TinyAsrLanguage("hr", "Хорватский", "bg-sr-hr-bs-sl-mk"),
        TinyAsrLanguage("bs", "Боснийский", "bg-sr-hr-bs-sl-mk"),
        TinyAsrLanguage("sl", "Словенский", "bg-sr-hr-bs-sl-mk"),
        TinyAsrLanguage("mk", "Македонский", "bg-sr-hr-bs-sl-mk"),
        TinyAsrLanguage("kk", "Казахский", "kk-ky"),
        TinyAsrLanguage("ky", "Кыргызский", "kk-ky"),
        TinyAsrLanguage("ku", "Курдский", "ku"),
        TinyAsrLanguage("ka", "Грузинский", "ka-hy"),
        TinyAsrLanguage("hy", "Армянский", "ka-hy"),
        TinyAsrLanguage("lt", "Литовский", "lt-lv"),
        TinyAsrLanguage("lv", "Латышский", "lt-lv"),
        TinyAsrLanguage("mn", "Монгольский", "mn"),
        TinyAsrLanguage("my", "Бирманский", "my"),
        TinyAsrLanguage("tg", "Таджикский", "tg"),
        TinyAsrLanguage("tk", "Туркменский", "tk"),
        TinyAsrLanguage("tt", "Татарский", "tt-ba"),
        TinyAsrLanguage("ba", "Башкирский", "tt-ba"),
        TinyAsrLanguage("uz", "Узбекский", "uz"),
        TinyAsrLanguage("am", "Амхарский", "am"),
        TinyAsrLanguage("te", "Телугу", "ta-te-kn-ml"),
        TinyAsrLanguage("ta", "Тамильский", "ta-te-kn-ml"),
        TinyAsrLanguage("kn", "Каннада", "ta-te-kn-ml"),
        TinyAsrLanguage("ml", "Малаялам", "ta-te-kn-ml"),
        TinyAsrLanguage("gu", "Гуджарати", "gu-bn-pa-si-or-as"),
        TinyAsrLanguage("pa", "Панджаби", "gu-bn-pa-si-or-as"),
        TinyAsrLanguage("si", "Сингальский", "gu-bn-pa-si-or-as"),
        TinyAsrLanguage("or", "Ория", "gu-bn-pa-si-or-as"),
        TinyAsrLanguage("as", "Ассамский", "gu-bn-pa-si-or-as"),
        TinyAsrLanguage("yue", "Кантонский", "yue"),
        TinyAsrLanguage("be", "Белорусский", "be"),
    )

    val DEFAULT_LANGUAGE = "ru"

    fun normalizeLanguage(code: String?): String {
        val c = code?.trim()?.lowercase().orEmpty()
        return if (languages.any { it.code == c }) c else DEFAULT_LANGUAGE
    }

    fun language(code: String?): TinyAsrLanguage =
        languages.firstOrNull { it.code == normalizeLanguage(code) } ?: languages.first()

    fun modelFor(code: String?): TinyAsrLanguage = language(code)
}

/** Downloads and stores tinyasr models in app-private storage (`filesDir/tinyasr`). */
object TinyAsrStore {
    private const val BASE_URL = "https://raw.githubusercontent.com/dkaraush/tinyasr/main/models/"
    const val ASR_DIR = "tinyasr"
    const val VAD_FILE = "silero_vad.onnx"
    const val PARA_FILE = "tinypar.tpar"
    private const val MIN_MODEL_BYTES = 10_000_000L
    private const val MIN_VAD_BYTES = 500_000L
    private const val MIN_PARA_BYTES = 100_000L

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    fun dir(context: Context): File = File(context.filesDir, ASR_DIR).apply { mkdirs() }

    fun modelFile(context: Context, modelId: String): File = File(dir(context), "$modelId.tzf")

    fun vadFile(context: Context): File = File(dir(context), VAD_FILE)

    fun paraFile(context: Context): File = File(dir(context), PARA_FILE)

    fun isModelInstalled(context: Context, modelId: String): Boolean {
        val model = modelFile(context, modelId)
        val vad = vadFile(context)
        val para = paraFile(context)
        return model.isFile && model.length() >= MIN_MODEL_BYTES &&
            vad.isFile && vad.length() >= MIN_VAD_BYTES &&
            para.isFile && para.length() >= MIN_PARA_BYTES
    }

    fun installedModels(context: Context): Set<String> =
        TinyAsrCatalog.models.keys.filter { isModelInstalled(context, it) }.toSet()

    /** Deletes downloaded model files (used when the app removes an old/partial download). */
    fun deleteModel(context: Context, modelId: String) {
        runCatching { modelFile(context, modelId).delete() }
    }

    /**
     * Downloads the VAD, paragraph model and the language model if they are missing.
     * Blocking — call from Dispatchers.IO. [onProgress] receives 0..1.
     */
    fun download(context: Context, languageCode: String, onProgress: (Float) -> Unit) {
        val lang = TinyAsrCatalog.language(languageCode)
        val modelBytes = TinyAsrCatalog.models[lang.modelId]
            ?: throw IOException("Неизвестная модель tinyasr: ${lang.modelId}")
        val total = TinyAsrCatalog.VAD_SIZE_BYTES + TinyAsrCatalog.PARA_SIZE_BYTES + modelBytes
        var done = 0L
        fun advance(size: Long) {
            done = (done + size).coerceAtMost(total)
            onProgress((done.toFloat() / total.toFloat()).coerceIn(0f, 1f))
        }
        if (!valid(vadFile(context), MIN_VAD_BYTES)) {
            downloadGz("silero_vad.onnx.gz", vadFile(context), TinyAsrCatalog.VAD_SIZE_BYTES) { advance(it) }
        } else advance(TinyAsrCatalog.VAD_SIZE_BYTES)
        if (!valid(paraFile(context), MIN_PARA_BYTES)) {
            downloadGz("tinypar.tpar.gz", paraFile(context), TinyAsrCatalog.PARA_SIZE_BYTES) { advance(it) }
        } else advance(TinyAsrCatalog.PARA_SIZE_BYTES)
        if (!valid(modelFile(context, lang.modelId), MIN_MODEL_BYTES)) {
            downloadGz("${lang.modelId}.tzf.gz", modelFile(context, lang.modelId), modelBytes) { advance(it) }
        } else advance(modelBytes)
        if (!isModelInstalled(context, lang.modelId)) {
            throw IOException("Файлы модели tinyasr повреждены — скачайте ещё раз")
        }
        onProgress(1f)
    }

    private fun valid(file: File, minBytes: Long): Boolean = file.isFile && file.length() >= minBytes

    private fun downloadGz(name: String, target: File, expectedBytes: Long, onBytes: (Long) -> Unit) {
        val gzFile = File(target.parentFile, "${target.name}.gz.part")
        val partFile = File(target.parentFile, "${target.name}.part")
        try {
            val request = Request.Builder().url(BASE_URL + name).build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} при загрузке $name")
                val body = resp.body ?: throw IOException("Пустой ответ при загрузке $name")
                val reported = if (body.contentLength() > 0) body.contentLength() else expectedBytes
                var got = 0L
                var lastAdvance = 0L
                body.byteStream().use { input ->
                    FileOutputStream(gzFile).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            got += n
                            val delta = got - lastAdvance
                            if (delta >= 256 * 1024 || got == reported) {
                                lastAdvance = got
                                onBytes(delta.coerceAtMost(reported))
                            }
                        }
                    }
                }
                if (got < reported) {
                    // Flush any remainder so the sum still ends at the expected size.
                    val rest = reported - lastAdvance
                    if (rest > 0) onBytes(rest)
                }
            }
            FileInputStream(gzFile).use { raw ->
                GZIPInputStream(raw, 64 * 1024).use { gz ->
                    FileOutputStream(partFile).use { out ->
                        val buf = ByteArray(128 * 1024)
                        while (true) {
                            val n = gz.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                        }
                    }
                }
            }
            if (target.exists()) target.delete()
            if (!partFile.renameTo(target)) {
                partFile.copyTo(target, overwrite = true)
                partFile.delete()
            }
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            throw if (e is IOException) e else IOException(e.message ?: "Ошибка загрузки $name")
        } finally {
            runCatching { gzFile.delete() }
            runCatching { if (partFile.exists() && !target.exists()) partFile.delete() }
        }
    }
}

/** Parses 16-bit mono PCM WAV (as produced by [AudioDecoder.decodeToWav16k]) into float samples [-1, 1]. */
fun wavPcm16ToFloat(wav: ByteArray): FloatArray {
    if (wav.size < 44) return FloatArray(0)
    if (String(wav, 0, 4, Charsets.US_ASCII) != "RIFF" ||
        String(wav, 8, 4, Charsets.US_ASCII) != "WAVE"
    ) return FloatArray(0)
    var pos = 12
    var dataOffset = -1
    var dataSize = 0
    while (pos + 8 <= wav.size) {
        val id = String(wav, pos, 4, Charsets.US_ASCII)
        val size = (wav[pos + 4].toInt() and 0xFF).toLong() or
            ((wav[pos + 5].toInt() and 0xFF).toLong() shl 8) or
            ((wav[pos + 6].toInt() and 0xFF).toLong() shl 16) or
            ((wav[pos + 7].toInt() and 0xFF).toLong() shl 24)
        val body = pos + 8
        if (id == "data") {
            dataOffset = body
            val remaining = wav.size - body
            dataSize = if (size == 0L || size == 0xFFFFFFFFL || size > remaining) remaining else size.toInt()
            break
        }
        if (size > (wav.size - body).toLong()) break
        pos = body + size.toInt() + (size and 1L).toInt()
    }
    if (dataOffset < 0 || dataSize < 2) return FloatArray(0)
    val frames = dataSize / 2
    val out = FloatArray(frames)
    for (i in 0 until frames) {
        val lo = wav[dataOffset + i * 2].toInt() and 0xFF
        val hi = wav[dataOffset + i * 2 + 1].toInt()
        val s = ((hi shl 8) or lo).toShort().toInt()
        out[i] = s / 32768f
    }
    return out
}

/** JNI entry points implemented in `third_party/tinyasr-android` (libtinyasr.so). */
private object TinyAsrNative {
    init {
        System.loadLibrary("tinyasr")
    }

    @JvmStatic external fun nativeVersion(): Int

    @JvmStatic external fun nativeLoad(asrPath: String, vadPath: String, paraPath: String, threads: Int): Long

    @JvmStatic external fun nativeFree(handle: Long)

    @JvmStatic external fun nativeTranscribe(handle: Long, lang: String, samples: FloatArray, beam: Int): String
}

/** Keeps one loaded tinyasr model in memory and transcribes recordings on-device. */
object TinyAsrEngine {
    private var handle = 0L
    private var loadedKey: String? = null

    @Synchronized
    fun isAvailable(): Boolean = runCatching { TinyAsrNative.nativeVersion() > 0 }.getOrDefault(false)

    @Synchronized
    fun transcribe(context: Context, languageCode: String, pcm: FloatArray, beam: Int = 4): String {
        if (pcm.isEmpty()) return ""
        val lang = TinyAsrCatalog.language(languageCode)
        val asr = TinyAsrStore.modelFile(context, lang.modelId)
        val vad = TinyAsrStore.vadFile(context)
        val para = TinyAsrStore.paraFile(context)
        if (!asr.isFile || !vad.isFile) {
            throw IOException("Модель tinyasr не скачана")
        }
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val key = "${asr.absolutePath}|${threads}"
        if (handle == 0L || loadedKey != key) {
            release()
            val paraPath = if (para.isFile) para.absolutePath else ""
            handle = try {
                TinyAsrNative.nativeLoad(asr.absolutePath, vad.absolutePath, paraPath, threads)
            } catch (e: Throwable) {
                throw IOException(e.message ?: "Не удалось загрузить модель tinyasr")
            }
            if (handle == 0L) throw IOException("Не удалось загрузить модель tinyasr")
            loadedKey = key
        }
        return try {
            TinyAsrNative.nativeTranscribe(handle, lang.code, pcm, beam).trim()
        } catch (e: Throwable) {
            throw IOException(e.message ?: "Ошибка распознавания tinyasr")
        }
    }

    @Synchronized
    fun release() {
        if (handle != 0L) {
            runCatching { TinyAsrNative.nativeFree(handle) }
            handle = 0L
            loadedKey = null
        }
    }
}
