package pro.opencode.mobile.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import pro.opencode.mobile.BuildConfig
import pro.opencode.mobile.data.AppRelease
import pro.opencode.mobile.data.compareVersions
import pro.opencode.mobile.net.AppUpdateClient
import pro.opencode.mobile.net.UpdateException
import java.io.File
import java.security.MessageDigest

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val checkedAt: Long) : UpdateCheckState
    data object NoReleases : UpdateCheckState
    data class Available(val release: AppRelease) : UpdateCheckState
    data class Failed(val message: String) : UpdateCheckState
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val downloaded: Long, val total: Long) : UpdateDownloadState
    data class Ready(val version: String, val file: File) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}

/**
 * App-wide update flow: check GitHub Releases, download the release APK into cache, then hand it
 * to Android's package installer. Compose state survives Settings navigation while downloading.
 */
class AppUpdater(context: Context, private val client: AppUpdateClient = AppUpdateClient()) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val updatesDir: File get() = File(appContext.cacheDir, "updates")

    var checkState by mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle)
        private set
    var downloadState by mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle)
        private set
    var lastCheckedAt by mutableStateOf(0L)
        private set

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var downloadToken = 0

    /** Runs a check when Settings opens, no more often than [maxAgeMs] (unless idle). */
    fun checkIfNeeded(maxAgeMs: Long = 10 * 60_000L) {
        if (checkJob?.isActive == true || downloadJob?.isCompleted == false) return
        val now = System.currentTimeMillis()
        if (checkState is UpdateCheckState.Idle || now - lastCheckedAt >= maxAgeMs) check()
    }

    fun check() {
        if (checkJob?.isActive == true || downloadJob?.isCompleted == false) return
        checkJob = scope.launch {
            val previous = checkState
            checkState = UpdateCheckState.Checking
            try {
                val release = client.fetchLatestRelease()
                val checkedAt = System.currentTimeMillis()
                lastCheckedAt = checkedAt
                when {
                    release == null -> {
                        discardReadyDownload()
                        checkState = UpdateCheckState.NoReleases
                    }
                    compareVersions(release.version, BuildConfig.VERSION_NAME) > 0 -> {
                        val ready = downloadState as? UpdateDownloadState.Ready
                        if (ready != null && ready.version != release.version) {
                            discardReadyDownload()
                        } else if (downloadState is UpdateDownloadState.Failed) {
                            downloadState = UpdateDownloadState.Idle
                        }
                        checkState = UpdateCheckState.Available(release)
                    }
                    else -> {
                        discardReadyDownload()
                        checkState = UpdateCheckState.UpToDate(checkedAt)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastCheckedAt = System.currentTimeMillis()
                checkState = if (previous is UpdateCheckState.Available &&
                    downloadState is UpdateDownloadState.Ready
                ) {
                    previous
                } else {
                    UpdateCheckState.Failed(errorMessage(e, "проверить обновления"))
                }
            }
        }
    }

    fun download() {
        val release = (checkState as? UpdateCheckState.Available)?.release ?: return
        if (downloadJob?.isCompleted == false) return
        val ready = downloadState as? UpdateDownloadState.Ready
        if (ready != null && ready.version == release.version && ready.file.exists() && ready.file.length() > 0L) return
        val token = ++downloadToken
        val initialTotal = release.apkSize.coerceAtLeast(0L)
        downloadState = UpdateDownloadState.Downloading(0L, initialTotal)
        downloadJob = scope.launch {
            try {
                val dir = updatesDir
                if (!dir.exists() && !dir.mkdirs()) {
                    throw UpdateException("Не удалось создать папку для загрузки обновления")
                }
                val file = File(dir, apkFileName(release.version))
                var lastProgressAt = 0L
                val downloaded = client.downloadApk(release.apkUrl, file) { done, total ->
                    val now = SystemClock.elapsedRealtime()
                    if (done == total || now - lastProgressAt >= 80L) {
                        lastProgressAt = now
                        val shownTotal = if (total > 0L) total else initialTotal
                        scope.launch {
                            if (token == downloadToken) {
                                downloadState = UpdateDownloadState.Downloading(done, shownTotal)
                            }
                        }
                    }
                }
                val expected = release.sha256
                if (expected.isNullOrBlank()) {
                    downloaded.delete()
                    throw UpdateException("В релизе нет SHA256SUMS.txt — обновление отклонено")
                }
                if (!sha256Hex(downloaded).equals(expected, ignoreCase = true)) {
                    downloaded.delete()
                    throw UpdateException("Контрольная сумма APK не совпала — обновление отклонено")
                }
                if (!isSignedByCurrentApp(appContext, downloaded)) {
                    downloaded.delete()
                    throw UpdateException("Подпись APK не совпадает с установленным приложением — обновление отклонено")
                }
                if (token == downloadToken) {
                    downloadState = UpdateDownloadState.Ready(release.version, downloaded)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token == downloadToken) {
                    downloadState = UpdateDownloadState.Failed(errorMessage(e, "скачать обновление"))
                }
            } finally {
                if (downloadJob === coroutineContext[Job]) downloadJob = null
            }
        }
    }

    fun cancelDownload() {
        downloadToken++
        val job = downloadJob
        if (job == null || job.isCompleted) downloadJob = null
        job?.cancel()
        downloadState = UpdateDownloadState.Idle
    }

    /** Clears a downloaded APK that disappeared from cache (e.g. system cleaned it). */
    fun resetDownloadIfMissing(): Boolean {
        val ready = downloadState as? UpdateDownloadState.Ready ?: return false
        if (ready.file.exists() && ready.file.length() > 0L) return false
        ready.file.delete()
        downloadState = UpdateDownloadState.Idle
        return true
    }

    private fun discardReadyDownload() {
        if (downloadState is UpdateDownloadState.Failed) {
            downloadState = UpdateDownloadState.Idle
            return
        }
        val ready = downloadState as? UpdateDownloadState.Ready ?: return
        ready.file.delete()
        downloadState = UpdateDownloadState.Idle
    }

    private fun apkFileName(version: String): String {
        val safe = version.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "update" }
        return "OCV2-$safe-release.apk"
    }

    private fun errorMessage(e: Exception, action: String): String = when (e) {
        is UpdateException -> e.message ?: "Не удалось $action"
        else -> "Не удалось $action: " + (e.message?.takeIf { it.isNotBlank() } ?: "неизвестная ошибка")
    }
}

private fun sha256Hex(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (n > 0) md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

private fun signatureDigest(sig: Signature): String {
    val md = MessageDigest.getInstance("SHA-256")
    return md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
}

@Suppress("DEPRECATION")
private fun signatureDigests(pm: PackageManager, packageName: String, archiveFile: File?): Set<String> {
    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        PackageManager.GET_SIGNATURES
    }
    val info = if (archiveFile == null) {
        pm.getPackageInfo(packageName, flags)
    } else {
        pm.getPackageArchiveInfo(archiveFile.absolutePath, flags) ?: return emptySet()
    }
    val sigs: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.signingInfo?.apkContentsSigners
    } else {
        info.signatures
    }
    return sigs.orEmpty().map { signatureDigest(it) }.toSet()
}

/** True when [apk] is a valid package for this app and signed with the same certificate(s). */
internal fun isSignedByCurrentApp(context: Context, apk: File): Boolean = runCatching {
    val pm = context.packageManager
    val archive = pm.getPackageArchiveInfo(apk.absolutePath, 0) ?: return false
    if (archive.packageName != context.packageName) return false
    val own = signatureDigests(pm, context.packageName, null)
    val candidate = signatureDigests(pm, context.packageName, apk)
    own.isNotEmpty() && candidate.isNotEmpty() && own == candidate
}.getOrDefault(false)

fun canInstallPackages(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

/** Opens the system package installer for the downloaded APK via the app FileProvider. */
fun installApk(context: Context, file: File): Result<Unit> = runCatching {
    require(file.exists() && file.length() > 0L) { "Файл обновления не найден" }
    if (!canInstallPackages(context)) {
        error("Разрешите установку неизвестных приложений для OC V2")
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        clipData = ClipData.newRawUri("update", uri)
    }
    context.startActivity(intent)
}
