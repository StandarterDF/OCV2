package pro.opencode.mobile.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

data class DiscoveredServer(val host: String, val url: String, val latencyMs: Long)

data class LanInterfaceInfo(val ip: String, val prefixLength: Int)

/** Parse dotted IPv4 into an unsigned 32-bit long, or null when malformed. */
fun ipv4ToLong(ip: String): Long? {
    val parts = ip.split('.')
    if (parts.size != 4) return null
    var out = 0L
    for (p in parts) {
        val v = p.toIntOrNull() ?: return null
        if (v !in 0..255) return null
        out = (out shl 8) or v.toLong()
    }
    return out
}

fun longToIpv4(v: Long): String =
    "${(v shr 24) and 0xFF}.${(v shr 16) and 0xFF}.${(v shr 8) and 0xFF}.${v and 0xFF}"

/**
 * Candidate hosts on the local subnet(s) to probe for the server port.
 *
 * A subnet wider than /24 is narrowed to the /24 containing our address so a Wi-Fi scan
 * stays quick (at most 254 hosts per interface). The device itself, network and broadcast
 * addresses are skipped.
 */
fun scanTargets(ip: String, prefixLength: Int, port: Int = 28894): List<String> {
    val own = ipv4ToLong(ip) ?: return emptyList()
    val prefix = prefixLength.coerceIn(24, 30)
    val mask = ((1L shl 32) - 1) xor ((1L shl (32 - prefix)) - 1)
    val network = own and mask
    val broadcast = network or (((1L shl (32 - prefix)) - 1))
    val out = ArrayList<String>()
    var cur = network + 1
    while (cur < broadcast) {
        if (cur != own) out.add(longToIpv4(cur))
        cur++
    }
    return out
}

/** Local non-loopback IPv4 interfaces with their prefix lengths (Wi-Fi, Ethernet, emulator). */
fun localLanInterfaces(): List<LanInterfaceInfo> {
    val out = ArrayList<LanInterfaceInfo>()
    val seen = HashSet<String>()
    runCatching {
        val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
        for (nif in ifaces) {
            if (!nif.isUp || nif.isLoopback) continue
            for (addr in nif.interfaceAddresses) {
                val a = addr.address as? Inet4Address ?: continue
                if (a.isLoopbackAddress || a.isLinkLocalAddress || !a.isSiteLocalAddress) continue
                val ip = a.hostAddress ?: continue
                if (seen.add(ip)) out.add(LanInterfaceInfo(ip, addr.networkPrefixLength.toInt()))
            }
        }
    }
    return out
}

private const val INFO_RESPONSE_LIMIT = 8192

private fun readResponse(input: InputStream, limit: Int): String {
    val buf = ByteArray(limit)
    var total = 0
    while (total < limit) {
        val n = input.read(buf, total, limit - total)
        if (n < 0) break
        total += n
    }
    return String(buf, 0, total, Charsets.UTF_8)
}

/**
 * True when the HTTP response came from an OpenCode server (`/api/info`): either the public
 * server info JSON (when auth is disabled) or OpenCode's own JSON 401 for the Basic-Auth
 * protected endpoint. A VPN/proxy that accepts TCP on behalf of every address answers with
 * something else (or not at all).
 */
private fun isOpenCodeResponse(raw: String): Boolean {
    val separator = raw.indexOf("\r\n\r\n").takeIf { it >= 0 }?.let { it to 4 }
        ?: raw.indexOf("\n\n").takeIf { it >= 0 }?.let { it to 2 }
        ?: return false
    val head = raw.substring(0, separator.first)
    val body = raw.substring(separator.first + separator.second)
    val statusLine = head.lineSequence().firstOrNull()?.trim().orEmpty()
    val code = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: return false
    if (code !in 200..299 && code != 401) return false
    if (body.contains("\"version\"") && body.contains("\"urls\"")) return true
    return code == 401 && body.contains("UnauthorizedError")
}

private fun probeHost(host: String, port: Int, timeoutMs: Int): DiscoveredServer? {
    val started = System.nanoTime()
    return try {
        Socket().use { socket ->
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            socket.soTimeout = timeoutMs
            val request = "GET /api/info HTTP/1.0\r\nHost: $host:$port\r\nAccept: application/json\r\nConnection: close\r\n\r\n"
            val out = socket.getOutputStream()
            out.write(request.toByteArray(Charsets.US_ASCII))
            out.flush()
            if (!isOpenCodeResponse(readResponse(socket.getInputStream(), INFO_RESPONSE_LIMIT))) return null
        }
        val ms = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
        DiscoveredServer(host, "http://$host:$port", ms)
    } catch (_: Exception) {
        null
    }
}

/**
 * Scans every local IPv4 subnet for hosts serving the OpenCode HTTP API on [port] (28894 by
 * default). A plain TCP accept is not enough to count as a hit. Runs fully in the background
 * with a bounded number of concurrent probes.
 */
suspend fun scanLocalServers(port: Int = 28894, timeoutMs: Int = 350): List<DiscoveredServer> = withContext(Dispatchers.IO) {
    val targets = LinkedHashSet<String>()
    for (lan in localLanInterfaces()) {
        targets.addAll(scanTargets(lan.ip, lan.prefixLength, port))
    }
    if (targets.isEmpty()) return@withContext emptyList()
    val sem = Semaphore(48)
    coroutineScope {
        targets.map { host ->
            async {
                sem.withPermit { probeHost(host, port, timeoutMs) }
            }
        }.awaitAll().filterNotNull().sortedWith(compareBy({ it.latencyMs }, { ipv4ToLong(it.host) ?: Long.MAX_VALUE }))
    }
}
