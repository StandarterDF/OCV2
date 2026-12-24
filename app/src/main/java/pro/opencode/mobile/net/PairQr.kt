package pro.opencode.mobile.net

import org.json.JSONObject
import java.net.URI

/**
 * What we managed to extract from a pairing QR code.
 *
 * - [baseUrl] is the server origin (http://host:port or https://…); null when the QR only had a
 *   loopback address (127.0.0.1 / localhost) and no fallback server URL was supplied.
 * - [code] is a one-time pairing code from `opencode pair` to redeem via /auth/connect/{code}.
 * - [password] is a direct password/token (for QRs that embed credentials).
 * - [loopbackOnly] tells the UI to ask the user for the computer's LAN address.
 */
data class PairQrData(
    val baseUrl: String?,
    val code: String?,
    val password: String? = null,
    val loopbackOnly: Boolean = false,
)

private val codeRegex = Regex("^[A-Za-z0-9_\\-]{8,128}$")

private fun isLoopbackHost(host: String?): Boolean {
    val h = host?.lowercase()?.trim('[', ']') ?: return false
    return h == "localhost" || h == "127.0.0.1" || h == "0.0.0.0" || h == "::1" || h == "[::1]"
}

private fun originOf(uri: URI): String {
    val port = if (uri.port > 0) ":${uri.port}" else ""
    return "${uri.scheme}://${uri.host}$port"
}

/**
 * Parses the payload of a pairing QR code.
 *
 * Supported forms:
 *  - `http://host:port/auth/connect/<code>` (what `opencode pair` prints)
 *  - `https://<tunnel>/auth/connect/<code>`
 *  - `http://host:port/?code=<code>` / `?pair=<code>` / `?token=<password>`
 *  - `opencode://pair?url=...&code=...` or `opencode://pair?url=...&password=...`
 *  - JSON: `{"url": "...", "code": "..."}` or `{"url": "...", "password": "..."}`
 *  - a bare pairing code (uses [fallbackUrl] as the server address)
 *
 * If the QR contains a loopback address (127.0.0.1/localhost) and [fallbackUrl] is provided,
 * the fallback address is used instead, keeping the code from the QR.
 */
fun parsePairQr(raw: String, fallbackUrl: String = ""): PairQrData? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    val fallback = normalizeServerUrl(fallbackUrl).ifBlank { null }

    // JSON payload (opencode pair v2.6+: {"code":"…","urls":["https://…", …]})
    if (text.startsWith("{")) {
        val obj = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val url = listOf("url", "server", "baseUrl", "base_url", "host", "address")
            .firstNotNullOfOrNull { k -> obj.optString(k).takeIf { it.isNotBlank() } }
        val urls = listOf("urls", "servers", "addresses")
            .flatMap { key -> obj.optJSONArray(key)?.let { arr -> (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) } }.orEmpty() }
        val code = listOf("code", "pair", "pairingCode", "pairing_code")
            .firstNotNullOfOrNull { k -> obj.optString(k).takeIf { it.isNotBlank() } }
        val password = listOf("password", "token", "secret")
            .firstNotNullOfOrNull { k -> obj.optString(k).takeIf { it.isNotBlank() } }
        if (code == null && password == null) return null
        // A single explicit url wins; a `urls` list only supplies the address when there is no
        // fallback (typed/scanned local address) and no explicit url.
        val origin = url ?: if (fallback == null) bestPairOrigin(urls) ?: "" else ""
        return resolveTarget(normalizeServerUrl(origin), code, password, fallback)
    }

    // opencode://pair?... or any custom scheme with query
    val lower = text.lowercase()
    if (lower.startsWith("opencode://") || lower.startsWith("opencode:")) {
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        val query = parseQuery(uri.rawQuery)
        val target = query["url"] ?: query["server"] ?: query["base"]
        val code = query["code"] ?: query["pair"]
        val password = query["password"] ?: query["token"]
        if (code == null && password == null) return null
        return resolveTarget(normalizeServerUrl(target ?: ""), code, password, fallback)
    }

    // URL with http(s) scheme (also tolerate missing scheme when it contains /auth/connect/)
    val candidate = when {
        lower.startsWith("http://") || lower.startsWith("https://") -> text
        text.contains("/auth/connect/") || text.contains("/?") -> "http://$text"
        else -> null
    }
    if (candidate != null) {
        val uri = runCatching { URI(candidate) }.getOrNull()
        if (uri != null && !uri.host.isNullOrBlank()) {
            val origin = originOf(uri)
            val segments = (uri.path ?: "").split('/').filter { it.isNotEmpty() }
            val connectIdx = segments.indexOfFirst { it == "connect" }
            if (connectIdx >= 1 && segments[connectIdx - 1] == "auth" && connectIdx + 1 < segments.size) {
                val code = segments[connectIdx + 1]
                return resolveTarget(origin, code, null, fallback)
            }
            val query = parseQuery(uri.rawQuery)
            val fragQuery = parseQuery(uri.rawFragment)
            val code = query["code"] ?: query["pair"] ?: fragQuery["code"] ?: fragQuery["pair"]
            val password = query["password"] ?: query["token"] ?: fragQuery["password"] ?: fragQuery["token"]
            if (code != null || password != null) return resolveTarget(origin, code, password, fallback)
            // A plain server URL in the QR is still useful if we have a code typed elsewhere.
            return null
        }
    }

    // Bare pairing code
    if (codeRegex.matches(text)) {
        return PairQrData(baseUrl = fallback, code = text, loopbackOnly = false)
    }
    return null
}

/**
 * Picks the most likely reachable address from a pairing `urls` list. Prefers non-loopback
 * origins and, among them, an `https://` address (the OpenTunnel remote URL works from any
 * network); falls back to the first candidate otherwise.
 */
private fun bestPairOrigin(urls: List<String>): String? {
    val normalized = urls.map { normalizeServerUrl(it) }.filter { it.isNotBlank() }
    if (normalized.isEmpty()) return null
    val nonLoopback = normalized.filter { url ->
        val host = runCatching { URI(url).host }.getOrNull()
        !isLoopbackHost(host)
    }
    val pool = nonLoopback.ifEmpty { normalized }
    return pool.firstOrNull { it.startsWith("https://", ignoreCase = true) } ?: pool.first()
}

private fun resolveTarget(origin: String, code: String?, password: String?, fallback: String?): PairQrData? {
    if (code == null && password == null) return null
    var base = normalizeServerUrl(origin)
    var loopbackOnly = false
    val host = runCatching { URI(base).host }.getOrNull()
    if (base.isBlank() || isLoopbackHost(host)) {
        if (fallback != null) {
            base = fallback
        } else if (base.isNotBlank()) {
            loopbackOnly = true
        }
    }
    return PairQrData(
        baseUrl = base.ifBlank { null },
        code = code,
        password = password,
        loopbackOnly = loopbackOnly,
    )
}

private fun parseQuery(raw: String?): Map<String, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    val out = LinkedHashMap<String, String>()
    for (part in raw.split('&')) {
        val idx = part.indexOf('=')
        if (idx <= 0) continue
        val k = decode(part.substring(0, idx)).lowercase()
        val v = decode(part.substring(idx + 1))
        if (v.isNotBlank()) out[k] = v
    }
    return out
}

private fun decode(s: String): String = runCatching { java.net.URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
