package pro.opencode.mobile.net

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import pro.opencode.mobile.data.AppRelease
import pro.opencode.mobile.data.latestStableRelease
import pro.opencode.mobile.data.parseAppReleases
import pro.opencode.mobile.data.parseSha256Sums
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class UpdateException(message: String) : Exception(message)

/** GitHub Releases client for the app's own updates: check latest APK and download it. */
class AppUpdateClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun fetchLatestRelease(): AppRelease? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(RELEASES_URL)
            .header("User-Agent", "OCV2-Android")
            .header("Accept", "application/vnd.github+json")
            .get()
            .build()
        val body = try {
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw checkHttpError(resp.code)
                text
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UpdateException) {
            throw e
        } catch (e: IOException) {
            throw UpdateException(
                "Нет связи с GitHub: " + (e.message?.takeIf { it.isNotBlank() } ?: "проверьте интернет")
            )
        }
        val release = try {
            latestStableRelease(parseAppReleases(body))
        } catch (e: JSONException) {
            throw UpdateException("GitHub вернул неожиданный ответ при проверке релизов")
        } catch (e: Exception) {
            throw UpdateException("Не удалось разобрать список релизов GitHub")
        } ?: return@withContext null
        val sumsUrl = release.sumsUrl ?: return@withContext release
        val sums = try {
            client.newCall(
                Request.Builder()
                    .url(sumsUrl)
                    .header("User-Agent", "OCV2-Android")
                    .header("Accept", "text/plain")
                    .get()
                    .build()
            ).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw UpdateException("GitHub вернул ошибку ${resp.code} при загрузке SHA256SUMS.txt")
                text
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UpdateException) {
            throw e
        } catch (e: IOException) {
            throw UpdateException("Не удалось загрузить SHA256SUMS.txt: " + (e.message?.takeIf { it.isNotBlank() } ?: "проверьте интернет"))
        }
        val hash = parseSha256Sums(sums, release.apkName)
            ?: throw UpdateException("В SHA256SUMS.txt нет суммы для ${release.apkName}")
        release.copy(sha256 = hash)
    }

    /**
     * Streams the APK into [target] via a `.part` temp file. [onProgress] is called from the IO
     * thread after each chunk with (downloaded bytes, total bytes or 0 when unknown).
     */
    suspend fun downloadApk(
        url: String,
        target: File,
        onProgress: (Long, Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) throw UpdateException("Ссылка на APK должна быть HTTPS")
        val parent = target.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw UpdateException("Не удалось создать папку для загрузки обновления")
        }
        val tmp = File(parent, target.name + "." + System.nanoTime() + ".part")
        var success = false
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "OCV2-Android")
                .header("Accept", "application/vnd.android.package-archive, application/octet-stream;q=0.9, */*;q=0.1")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw downloadHttpError(resp.code)
                val body = resp.body ?: throw UpdateException("GitHub не прислал файл обновления")
                val total = body.contentLength().takeIf { it > 0L } ?: 0L
                var done = 0L
                val buf = ByteArray(64 * 1024)
                body.byteStream().use { input ->
                    tmp.outputStream().use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            if (n == 0) continue
                            output.write(buf, 0, n)
                            done += n
                            onProgress(done, total)
                        }
                    }
                }
                if (done < 1024L) throw UpdateException("GitHub прислал пустой файл обновления")
                if (total > 0L && done != total) {
                    throw UpdateException("Загрузка прервалась — скачайте обновление ещё раз")
                }
                if (!hasZipHeader(tmp)) {
                    throw UpdateException("Файл обновления повреждён — это не APK")
                }
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }
            success = true
            target
        } catch (e: CancellationException) {
            throw e
        } catch (e: UpdateException) {
            throw e
        } catch (e: IOException) {
            throw UpdateException(
                "Не удалось скачать обновление: " + (e.message?.takeIf { it.isNotBlank() } ?: "проверьте интернет")
            )
        } finally {
            if (!success) runCatching { tmp.delete() }
        }
    }

    private fun hasZipHeader(file: File): Boolean = try {
        file.inputStream().use { input ->
            val h = ByteArray(4)
            var n = 0
            while (n < h.size) {
                val r = input.read(h, n, h.size - n)
                if (r < 0) break
                n += r
            }
            n == 4 &&
                h[0] == 'P'.code.toByte() &&
                h[1] == 'K'.code.toByte() &&
                h[2] == 3.toByte() &&
                h[3] == 4.toByte()
        }
    } catch (_: IOException) {
        false
    }

    private fun checkHttpError(code: Int): UpdateException = when (code) {
        403, 429 -> UpdateException("GitHub ограничил число проверок — попробуйте позже")
        404 -> UpdateException("Релизы OC V2 не найдены на GitHub")
        else -> UpdateException("GitHub вернул ошибку $code при проверке обновлений")
    }

    private fun downloadHttpError(code: Int): UpdateException = when (code) {
        403, 429 -> UpdateException("GitHub временно ограничил загрузку — попробуйте позже")
        404 -> UpdateException("Файл обновления не найден в релизе GitHub")
        else -> UpdateException("GitHub вернул ошибку $code при загрузке APK")
    }

    companion object {
        private const val RELEASES_URL = "https://api.github.com/repos/StandarterDF/OCV2/releases?per_page=30"
    }
}
