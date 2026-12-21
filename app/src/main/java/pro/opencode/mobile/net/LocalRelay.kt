package pro.opencode.mobile.net

import android.util.Base64
import org.json.JSONObject

data class RelayHttpResponse(
    val status: Int,
    val statusText: String,
    val headers: Map<String, String>,
    val body: ByteArray,
) {
    fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

/**
 * Relays requests from the built-in browser to sites reachable only from the computer that runs
 * the OpenCode server (localhost, LAN, *.local). Uses the server's non-interactive shell API:
 * one short Node.js process performs the request and prints a JSON envelope with a base64 body.
 *
 * The script is passed to `node -e` inside a PowerShell double-quoted string, so it must not
 * contain double quotes, `$` or backticks. The request is passed as a base64 argument.
 */
class LocalRelay(private val api: ApiClient) {

    private val script =
        "const a=process.argv[1];(async()=>{let r;try{const q=JSON.parse(Buffer.from(a,'base64').toString('utf8'));" +
            "if(q.op==='file'){const fs=require('fs');const b=fs.readFileSync(String(q.path||'').replace(/^file:\\/\\/\\//i,''));" +
            "r={ok:true,body:b.toString('base64'),size:b.length}}else{" +
            "const h={};for(const k in (q.headers||{})){const lk=k.toLowerCase();" +
            "if(lk==='host'||lk==='content-length'||lk==='accept-encoding'||lk==='connection')continue;h[k]=q.headers[k]}" +
            "const init={method:q.method||'GET',headers:h,redirect:'manual'};" +
            "if(q.body&&init.method!=='GET'&&init.method!=='HEAD')init.body=Buffer.from(q.body,'base64');" +
            "const resp=await fetch(q.url,init);const buf=Buffer.from(await resp.arrayBuffer());const hs={};" +
            "resp.headers.forEach((v,k)=>{if(k!=='content-encoding'&&k!=='content-length'&&k!=='transfer-encoding'&&k!=='connection')hs[k]=v});" +
            "r={ok:true,status:resp.status,statusText:resp.statusText,headers:hs,body:buf.toString('base64'),size:buf.length}" +
            "}}catch(e){r={ok:false,error:String((e&&e.message)||e)}}process.stdout.write(JSON.stringify(r))})()"

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)

    private suspend fun exec(request: JSONObject, timeoutMs: Long): JSONObject {
        val arg = b64(request.toString().toByteArray(Charsets.UTF_8))
        val command = "node -e \"$script\" \"$arg\""
        val out = api.shellExec(command, timeoutMs = timeoutMs, waitMs = timeoutMs + 4000)
        val trimmed = out.trim()
        if (trimmed.isEmpty()) throw ApiException(0, "Пустой ответ прокси на компьютере")
        val start = trimmed.indexOf('{')
        if (start < 0) throw ApiException(0, trimmed.take(240))
        val o = JSONObject(trimmed.substring(start))
        if (!o.optBoolean("ok", false)) {
            val err = o.optString("error").ifBlank { "Ошибка прокси на компьютере" }
            throw ApiException(0, err.take(240))
        }
        return o
    }

    /** Perform one HTTP request from the server's machine. Redirects are returned as-is (manual). */
    suspend fun fetch(url: String, method: String, headers: Map<String, String>, body: ByteArray? = null): RelayHttpResponse {
        val req = JSONObject().put("op", "http").put("url", url).put("method", method.uppercase())
        val h = JSONObject()
        headers.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) h.put(k, v) }
        req.put("headers", h)
        if (body != null && body.isNotEmpty()) req.put("body", b64(body))
        val o = exec(req, 25000)
        val respHeaders = LinkedHashMap<String, String>()
        o.optJSONObject("headers")?.let { hh ->
            val keys = hh.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                respHeaders[k] = hh.optString(k)
            }
        }
        return RelayHttpResponse(
            status = o.optInt("status", 200),
            statusText = o.optString("statusText"),
            headers = respHeaders,
            body = unb64(o.optString("body")),
        )
    }

    /** Read a file from the server's machine (for local images in chat / file:// URLs). */
    suspend fun readFile(path: String): ByteArray {
        val o = exec(JSONObject().put("op", "file").put("path", path), 20000)
        return unb64(o.optString("body"))
    }

    // ---- image resizing on the PC (traffic saving when the phone is remote) ----

    private val psImageScript = """
${'$'}ErrorActionPreference = 'Stop'
${'$'}ProgressPreference = 'SilentlyContinue'
try {
  Add-Type -AssemblyName System.Drawing
  ${'$'}q = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('__REQ__')) | ConvertFrom-Json
  ${'$'}ms = New-Object System.IO.MemoryStream
  if (${'$'}q.path) { ${'$'}bytes = [System.IO.File]::ReadAllBytes([string]${'$'}q.path); ${'$'}ms.Write(${'$'}bytes, 0, ${'$'}bytes.Length) }
  else {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    ${'$'}wc = New-Object System.Net.WebClient
    ${'$'}wc.Headers.Add('User-Agent', 'Mozilla/5.0 OCV2/2.0')
    ${'$'}bytes = ${'$'}wc.DownloadData([string]${'$'}q.url)
    ${'$'}ms.Write(${'$'}bytes, 0, ${'$'}bytes.Length)
  }
  ${'$'}ms.Position = 0
  ${'$'}img = [System.Drawing.Image]::FromStream(${'$'}ms)
  ${'$'}max = [int]${'$'}q.max
  if (${'$'}max -le 0) { ${'$'}max = 1280 }
  ${'$'}w = ${'$'}img.Width; ${'$'}h = ${'$'}img.Height
  ${'$'}k = [Math]::Min(1.0, ${'$'}max / [double][Math]::Max(${'$'}w, ${'$'}h))
  ${'$'}nw = [int][Math]::Max(1, [Math]::Round(${'$'}w * ${'$'}k)); ${'$'}nh = [int][Math]::Max(1, [Math]::Round(${'$'}h * ${'$'}k))
  ${'$'}bmp = New-Object System.Drawing.Bitmap(${'$'}nw, ${'$'}nh)
  ${'$'}g = [System.Drawing.Graphics]::FromImage(${'$'}bmp)
  ${'$'}g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
  ${'$'}g.DrawImage(${'$'}img, 0, 0, ${'$'}nw, ${'$'}nh)
  ${'$'}g.Dispose()
  ${'$'}enc = [System.Drawing.Imaging.ImageCodecInfo]::GetImageEncoders() | Where-Object { ${'$'}_.MimeType -eq 'image/jpeg' }
  ${'$'}qty = [int]${'$'}q.quality
  if (${'$'}qty -lt 30) { ${'$'}qty = 30 }
  if (${'$'}qty -gt 95) { ${'$'}qty = 95 }
  ${'$'}ep = New-Object System.Drawing.Imaging.EncoderParameters(1)
  ${'$'}ep.Param[0] = New-Object System.Drawing.Imaging.EncoderParameter([System.Drawing.Imaging.Encoder]::Quality, [long]${'$'}qty)
  ${'$'}out = New-Object System.IO.MemoryStream
  ${'$'}bmp.Save(${'$'}out, ${'$'}enc, ${'$'}ep)
  ${'$'}res = @{ ok = ${'$'}true; body = [Convert]::ToBase64String(${'$'}out.ToArray()); size = ${'$'}out.Length; width = ${'$'}nw; height = ${'$'}nh }
} catch { ${'$'}res = @{ ok = ${'$'}false; error = [string]${'$'}_.Exception.Message } }
[Console]::Out.Write((${'$'}res | ConvertTo-Json -Compress))
""".trimIndent()

    /**
     * Ask the PC (PowerShell + System.Drawing on Windows) to download/read an image, scale it down
     * to [maxSide] px and re-encode as JPEG [quality]. Returns null when resizing is unavailable.
     */
    private suspend fun resizeOnPc(request: JSONObject, timeoutMs: Long = 30000): ByteArray? {
        val reqB64 = b64(request.toString().toByteArray(Charsets.UTF_8))
        val script = psImageScript.replace("__REQ__", reqB64)
        val encoded = b64(script.toByteArray(Charsets.UTF_16LE))
        val out = runCatching {
            api.shellExec("powershell -NoProfile -NonInteractive -EncodedCommand $encoded", timeoutMs = timeoutMs, waitMs = timeoutMs + 4000)
        }.getOrNull() ?: return null
        val start = out.indexOf('{')
        val end = out.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val o = runCatching { JSONObject(out.substring(start, end + 1)) }.getOrNull() ?: return null
        if (!o.optBoolean("ok", false)) return null
        val body = o.optString("body")
        return if (body.isBlank()) null else runCatching { unb64(body) }.getOrNull()
    }

    /** Download an image on the PC and return a compressed JPEG (traffic saving for remote phones). */
    suspend fun fetchImageCompressed(url: String, maxSide: Int = 1280, quality: Int = 75): ByteArray? =
        resizeOnPc(JSONObject().put("url", url).put("max", maxSide).put("quality", quality))

    /** Read a local image file on the PC and return a compressed JPEG. */
    suspend fun readImageFileCompressed(path: String, maxSide: Int = 1280, quality: Int = 75): ByteArray? =
        resizeOnPc(JSONObject().put("path", path).put("max", maxSide).put("quality", quality))
}
