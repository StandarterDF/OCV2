package pro.opencode.mobile.data

import java.net.URI

/**
 * Pure helpers for the built-in browser: address normalisation and deciding which hosts are
 * "local" (reachable only from the computer that runs the OpenCode server, not from the phone).
 */
object LocalSites {

    private val portOnlyRegex = Regex("^:?(\\d{2,5})(/.*)?$")

    /** Turn whatever the user typed into a URL: local hosts go over http, public hosts over https. */
    fun normalizeAddress(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        if (t.startsWith("http://", true) || t.startsWith("https://", true)) return t
        if (t.startsWith("file://", true) || t.startsWith("about:", true) || t.startsWith("data:", true)) return t
        if (t.contains(' ') || t.contains('\n')) return searchUrl(t)

        // A bare port ("3000" or ":3000") means a dev server on the computer's localhost.
        val portOnly = portOnlyRegex.matchEntire(t)
        if (portOnly != null) {
            return "http://127.0.0.1:" + portOnly.groupValues[1] + portOnly.groupValues[2]
        }

        val authority = t.substringBefore('/').substringBefore('?').substringBefore('#')
        val host = hostFromAuthority(authority)
        val hasPort = authority.startsWith("[") && authority.contains("]:") || !authority.startsWith("[") && authority.contains(':')
        if (isLocalHost(host) || hasPort) return "http://$t"
        if (host.contains('.')) return "https://$t"
        return searchUrl(t)
    }

    fun searchUrl(query: String): String =
        "https://yandex.ru/search/?text=" + java.net.URLEncoder.encode(query.trim(), "UTF-8")

    private fun hostFromAuthority(authority: String): String {
        val a = authority.trim()
        if (a.startsWith("[")) {
            val end = a.indexOf(']')
            return if (end > 0) a.substring(1, end) else a
        }
        return a.substringBefore(':')
    }

    /** Host name of a URL (lowercase, without port or IPv6 brackets); empty when not parseable. */
    fun hostOf(url: String): String {
        val u = url.trim()
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) return ""
        return try {
            val uri = URI(u)
            (uri.host ?: "").lowercase().trimEnd('.')
        } catch (_: Exception) {
            val afterScheme = u.substringAfter("://")
            val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
            hostFromAuthority(authority).lowercase().trimEnd('.')
        }
    }

    /**
     * True for hosts that usually live on the computer's own network: localhost, *.local,
     * single-label names (dev containers, "mydev:3000") and private/loopback IP ranges.
     */
    fun isLocalHost(hostRaw: String): Boolean {
        val host = hostRaw.trim().lowercase().trimEnd('.').removeSurrounding("[", "]")
        if (host.isEmpty()) return false
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") ||
            host.endsWith(".lan") || host.endsWith(".internal") || host.endsWith(".home.arpa")
        ) return true
        if (host == "::1" || host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd")) return true
        if (!host.contains('.')) return true // single-label hostname
        if (host.contains(':')) return false // other IPv6
        val parts = host.split('.')
        if (parts.size != 4) return false
        val nums = parts.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        val a = nums[0]
        val b = nums[1]
        return a == 0 || a == 10 || a == 127 ||
            (a == 192 && b == 168) ||
            (a == 172 && b in 16..31) ||
            (a == 169 && b == 254)
    }

    /** True when the server URL points to a public host (tunnel / internet) rather than a local one. */
    fun isRemoteServer(serverUrl: String): Boolean {
        val host = hostOf(serverUrl)
        return host.isNotEmpty() && !isLocalHost(host)
    }

    /** Whether a request to [url] should be relayed through the OpenCode server's shell. */
    fun shouldRelay(url: String): Boolean {
        val u = url.trim()
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) return false
        return isLocalHost(hostOf(u))
    }

    /** Short "host[:port]" label for the browser's bottom bar. */
    fun hostLabel(url: String): String {
        val u = url.trim()
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) return ""
        return try {
            val uri = URI(u)
            val host = uri.host ?: return ""
            val port = uri.port
            val scheme = uri.scheme?.lowercase()
            if (port > 0 && !(scheme == "http" && port == 80) && !(scheme == "https" && port == 443)) "$host:$port" else host
        } catch (_: Exception) {
            ""
        }
    }
}
