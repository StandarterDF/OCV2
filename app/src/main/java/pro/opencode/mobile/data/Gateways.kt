package pro.opencode.mobile.data

import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet4Address

/** Normalize a server gateway URL for comparisons. */
fun normalizeGatewayUrl(url: String): String = url.trim().trimEnd('/')

/** Parses an IPv4 host into four octets, or null. */
fun parseIpv4(host: String): IntArray? {
    val parts = host.trim().split('.')
    if (parts.size != 4) return null
    val nums = IntArray(4)
    for (i in 0..3) {
        val n = parts[i].toIntOrNull() ?: return null
        if (n !in 0..255) return null
        nums[i] = n
    }
    return nums
}

/** First three octets ("192.168.0") of an IPv4 address, or null. */
fun subnet24(ipv4: String): String? {
    val p = parseIpv4(ipv4) ?: return null
    return "${p[0]}.${p[1]}.${p[2]}"
}

fun isPrivateIpv4(ip: String): Boolean {
    val p = parseIpv4(ip) ?: return false
    return p[0] == 10 || p[0] == 127 ||
        (p[0] == 192 && p[1] == 168) ||
        (p[0] == 172 && p[1] in 16..31) ||
        (p[0] == 169 && p[1] == 254)
}

fun ipv4HostOfUrl(url: String): String? {
    val host = LocalSites.hostOf(url)
    return host.takeIf { parseIpv4(it) != null }
}

/**
 * Orders server URLs for automatic gateway selection on the phone's current network:
 * 1) local IPv4 addresses in the same /24 subnet as the phone;
 * 2) public/tunnel URLs (work outside home);
 * 3) a mismatched current URL last as a fallback probe (other private subnets are ignored).
 */
fun gatewayCandidates(currentUrl: String, knownUrls: List<String>, deviceIpv4: String?): List<String> {
    val all = (listOf(currentUrl) + knownUrls)
        .map { normalizeGatewayUrl(it) }
        .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
        .distinct()
    val deviceSubnet = deviceIpv4?.let { subnet24(it) }
    val sameSubnet = ArrayList<String>()
    val remote = ArrayList<String>()
    val other = ArrayList<String>()
    for (url in all) {
        val host = LocalSites.hostOf(url)
        val ip = ipv4HostOfUrl(url)
        when {
            ip != null && parseIpv4(ip)?.get(0) == 127 -> Unit // loopback is the phone itself
            ip != null && deviceSubnet != null && subnet24(ip) == deviceSubnet -> sameSubnet.add(url)
            !LocalSites.isLocalHost(host) -> remote.add(url)
            ip != null && isPrivateIpv4(ip) -> other.add(url)
            else -> other.add(url)
        }
    }
    val out = ArrayList<String>()
    out += sameSubnet
    out += remote
    if (deviceIpv4 == null) {
        out += other
    } else {
        val cur = normalizeGatewayUrl(currentUrl)
        if (cur in other) out += cur
    }
    return out.distinct()
}

/**
 * The two gateways actually used on the phone: the local server address in the current
 * /24 subnet (when present) and one public link (prefer the current one, then https tunnel).
 */
fun primaryGateways(currentUrl: String, knownUrls: List<String>, deviceIpv4: String?): List<String> {
    val all = (listOf(currentUrl) + knownUrls)
        .map { normalizeGatewayUrl(it) }
        .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
        .distinct()
    val cur = normalizeGatewayUrl(currentUrl)
    val subnet = deviceIpv4?.let { subnet24(it) }
    val local = all.firstOrNull { url ->
        val ip = ipv4HostOfUrl(url)
        ip != null && subnet != null && subnet24(ip) == subnet
    }
    val remote = all.filter { url ->
        val host = LocalSites.hostOf(url)
        host.isNotBlank() && !LocalSites.isLocalHost(host)
    }
    val global = remote.firstOrNull { it == cur }
        ?: remote.firstOrNull { it.startsWith("https://", true) }
        ?: remote.firstOrNull()
    val out = ArrayList<String>()
    local?.let { out += it }
    global?.let { if (it !in out) out += it }
    if (out.isEmpty() && cur.isNotBlank()) out += cur
    return out
}

/** IPv4 address of the phone on the currently active network (Wi-Fi/cellular), or null. */
fun currentDeviceIpv4(context: Context): String? {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
    val lp = runCatching { cm.getLinkProperties(cm.activeNetwork) }.getOrNull() ?: return null
    val addresses = lp.linkAddresses.mapNotNull { it.address }
        .filterIsInstance<Inet4Address>()
        .filter { !it.isLoopbackAddress }
    return (addresses.firstOrNull { it.isSiteLocalAddress } ?: addresses.firstOrNull())?.hostAddress
}
