package pro.opencode.mobile.data

import org.json.JSONArray
import org.json.JSONObject

const val KIE_DEFAULT_TRANSCRIPTION_MODEL = "nvidia/nemotron-3-5-transcribe"
const val KIE_DEFAULT_TTS_MODEL = "elevenlabs/text-to-speech-turbo-2-5"
/** ElevenLabs built-in voice "Sarah" (mature, reassuring). */
const val KIE_DEFAULT_ELEVEN_VOICE = "EXAVITQu4vr4xnSDxMaL"
/** Gemini TTS default preset voice. */
const val KIE_DEFAULT_GEMINI_VOICE = "Fola"

/** A model from the KIE catalog (`GET https://api.kie.ai/api/v1/models`). */
data class KieVoiceModel(
    val model: String,
    val title: String,
    val provider: String,
    val taskTypes: List<String>,
    val pricingDesc: String,
) {
    val displayTitle: String get() = title.ifBlank { model }
    val priceLabel: String get() = briefKiePrice(pricingDesc)
}

fun briefKiePrice(desc: String): String {
    val first = desc.trim().lineSequence()
        .firstOrNull { it.isNotBlank() }
        ?.replace(Regex("\\s+"), " ")
        ?.trim()
        .orEmpty()
    if (first.isEmpty()) return "цена не указана"
    return if (first.length > 220) first.take(217).trimEnd() + "…" else first
}

fun parseKieModels(raw: String): List<KieVoiceModel> {
    if (raw.isBlank()) return emptyList()
    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
    val arr = root.optJSONObject("data")?.optJSONArray("models") ?: return emptyList()
    val out = ArrayList<KieVoiceModel>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val model = o.optString("model").trim()
        if (model.isBlank()) continue
        val types = o.optJSONArray("taskType")?.let { a ->
            (0 until a.length()).mapNotNull { j -> a.optString(j).takeIf { it.isNotBlank() } }
        }.orEmpty()
        out.add(
            KieVoiceModel(
                model = model,
                title = o.optString("title").trim(),
                provider = o.optString("provider").trim(),
                taskTypes = types,
                pricingDesc = o.optString("pricingDesc").trim(),
            ),
        )
    }
    return out
}

/** TTS models whose KIE input we can build from plain chat text. */
fun isSupportedKieTtsModel(model: String): Boolean =
    model.startsWith("elevenlabs/") || (model.startsWith("google/gemini-") && !model.contains("omni"))

/** Task input for KIE speech models: ElevenLabs (single voice/dialogue) and Gemini TTS. */
fun kieSpeechInput(model: String, text: String, voice: String? = null): JSONObject {
    val body = text.trim()
    return when {
        model.startsWith("google/gemini-") -> JSONObject()
            .put(
                "speakers",
                JSONArray().put(
                    JSONObject()
                        .put("speaker_id", "Speaker 1")
                        .put("voice_name", voice?.takeIf { it.isNotBlank() } ?: KIE_DEFAULT_GEMINI_VOICE),
                ),
            )
            .put(
                "dialogue_turns",
                JSONArray().put(JSONObject().put("speaker_id", "Speaker 1").put("text", body)),
            )
            .put("temperature", 1)
        model.startsWith("elevenlabs/text-to-dialogue") -> JSONObject()
            .put(
                "dialogue",
                JSONArray().put(
                    JSONObject()
                        .put("text", body)
                        .put("voice", voice?.takeIf { it.isNotBlank() } ?: KIE_DEFAULT_ELEVEN_VOICE),
                ),
            )
        else -> JSONObject()
            .put("text", body)
            .put("voice", voice?.takeIf { it.isNotBlank() } ?: KIE_DEFAULT_ELEVEN_VOICE)
    }
}

/** Result of a KIE task (`GET /api/v1/jobs/recordInfo`). */
data class KieTaskInfo(
    val state: String,
    val taskId: String = "",
    val failCode: String = "",
    val failMsg: String = "",
    val text: String = "",
    val urls: List<String> = emptyList(),
)

fun parseKieTask(data: JSONObject): KieTaskInfo {
    val root = data.optJSONObject("response")
        ?: runCatching { JSONObject(data.optString("resultJson")) }.getOrNull()
    val resultObject = root?.optJSONObject("resultObject")
    val text = resultObject?.optString("text")?.takeIf { it.isNotBlank() }
        ?: root?.optString("text")?.takeIf { it.isNotBlank() }
        ?: ""
    val urlsArr = root?.optJSONArray("resultUrls")
    val urls = if (urlsArr != null) {
        (0 until urlsArr.length()).mapNotNull { urlsArr.optString(it).takeIf { s -> s.isNotBlank() } }
    } else emptyList()
    return KieTaskInfo(
        state = data.optString("state").ifBlank { "unknown" },
        taskId = data.optString("taskId"),
        failCode = data.optString("failCode"),
        failMsg = data.optString("failMsg"),
        text = text,
        urls = urls,
    )
}
