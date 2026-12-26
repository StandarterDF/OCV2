package pro.opencode.mobile.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.BuildConfig
import pro.opencode.mobile.util.UpdateCheckState
import pro.opencode.mobile.util.UpdateDownloadState
import pro.opencode.mobile.util.canInstallPackages
import pro.opencode.mobile.util.installApk
import java.io.File

@Composable
fun AppUpdateSection(vm: AppViewModel) {
    val context = LocalContext.current
    val updater = vm.updater
    var pendingInstall by remember { mutableStateOf<File?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val file = pendingInstall
        pendingInstall = null
        if (file == null) return@rememberLauncherForActivityResult
        if (!canInstallPackages(context)) {
            vm.notice = "Без разрешения «Установка неизвестных приложений» обновление не установить"
            return@rememberLauncherForActivityResult
        }
        installApk(context, file).onFailure {
            vm.notice = "Не удалось открыть установщик: ${it.message ?: "ошибка"}"
        }
    }

    fun installReady() {
        val ready = updater.downloadState as? UpdateDownloadState.Ready ?: return
        if (updater.resetDownloadIfMissing()) {
            vm.notice = "Файл обновления не найден — скачайте заново"
            return
        }
        if (!canInstallPackages(context)) {
            pendingInstall = ready.file
            val opened = runCatching {
                permissionLauncher.launch(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    )
                )
            }.isSuccess
            if (!opened) {
                pendingInstall = null
                vm.notice = "Откройте «Установка неизвестных приложений» для OC V2 в настройках Android"
            }
            return
        }
        installApk(context, ready.file).onFailure {
            vm.notice = "Не удалось открыть установщик: ${it.message ?: "ошибка"}"
        }
    }

    val check = updater.checkState
    val release = (check as? UpdateCheckState.Available)?.release
    val checking = check is UpdateCheckState.Checking
    val downloading = updater.downloadState is UpdateDownloadState.Downloading
    val subtitle = when (check) {
        UpdateCheckState.Idle -> "Сверяем версию с релизами GitHub"
        UpdateCheckState.Checking -> "Проверяем GitHub Releases…"
        UpdateCheckState.NoReleases -> "На GitHub пока нет релизов с APK"
        is UpdateCheckState.UpToDate -> "Установлена последняя версия · проверено в ${formatClock(check.checkedAt)}"
        is UpdateCheckState.Available -> "Доступна версия ${check.release.version}"
        is UpdateCheckState.Failed -> "Не удалось проверить обновления"
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Обновления")
        SectionCard {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = if (release != null) AccentGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Версия ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                    } else {
                        TextButton(
                            onClick = { updater.check() },
                            enabled = !downloading,
                        ) {
                            Text(
                                when (check) {
                                    is UpdateCheckState.Failed -> "Повторить"
                                    is UpdateCheckState.Available -> "Проверить снова"
                                    else -> "Проверить"
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }

                when (check) {
                    is UpdateCheckState.UpToDate -> {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Обновление не требуется",
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentGreen,
                            )
                        }
                    }
                    is UpdateCheckState.Failed -> {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AccentRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                check.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentRed,
                            )
                        }
                    }
                    is UpdateCheckState.Available -> {
                        val rel = check.release
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "OC V2 ${rel.version}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val meta = buildList {
                                        if (rel.publishedAt.isNotBlank()) add(formatReleaseDate(rel.publishedAt))
                                        if (rel.apkSize > 0L) add(formatBytes(rel.apkSize))
                                    }.joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            meta,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Pill("ДОСТУПНО", color = AccentGreen)
                            }
                            if (rel.notes.isNotBlank()) {
                                MonoEyebrow("Что нового")
                                val notes = rel.notes.let { if (it.length > 1800) it.take(1800).trimEnd() + "\n\n…" else it }
                                MarkdownText(
                                    text = notes,
                                    onLink = { url -> vm.browserUrl = url },
                                    selectable = false,
                                    cacheScope = "app_update_${rel.version}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (rel.pageUrl.isNotBlank()) {
                                    TextButton(
                                        onClick = { vm.browserUrl = rel.pageUrl },
                                        contentPadding = PaddingValues(0.dp),
                                    ) {
                                        Text("Открыть релиз на GitHub", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }

                            when (val dl = updater.downloadState) {
                                is UpdateDownloadState.Downloading -> {
                                    val fraction = if (dl.total > 0L) {
                                        (dl.downloaded.toFloat() / dl.total.toFloat()).coerceIn(0f, 1f)
                                    } else null
                                    if (fraction != null) {
                                        LinearProgressIndicator(
                                            progress = { fraction ?: 0f },
                                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            drawStopIndicator = {},
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        val progressText = if (dl.total > 0L) {
                                            "Скачиваем… ${formatBytes(dl.downloaded)} из ${formatBytes(dl.total)} · ${((fraction ?: 0f) * 100).toInt()}%"
                                        } else {
                                            "Скачиваем… ${formatBytes(dl.downloaded)}"
                                        }
                                        Text(
                                            progressText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        TextButton(onClick = { updater.cancelDownload() }) { Text("Отмена") }
                                    }
                                }
                                is UpdateDownloadState.Ready -> if (dl.version == rel.version) {
                                    Text(
                                        "APK скачан · ${formatBytes(dl.file.length())}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                                        color = AccentGreen,
                                    )
                                    Button(
                                        onClick = { installReady() },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(6.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Установить обновление", fontWeight = FontWeight.SemiBold)
                                    }
                                    Text(
                                        "Android попросит подтвердить установку. Если появится запрос, разрешите OC V2 установку неизвестных приложений.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    DownloadButton(updater)
                                }
                                is UpdateDownloadState.Failed -> {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AccentRed, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(dl.message, style = MaterialTheme.typography.bodySmall, color = AccentRed)
                                    }
                                    Button(
                                        onClick = { updater.download() },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(6.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Повторить загрузку", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                else -> DownloadButton(updater)
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun DownloadButton(updater: pro.opencode.mobile.util.AppUpdater) {
    val size = (updater.checkState as? UpdateCheckState.Available)?.release?.apkSize ?: 0L
    Button(
        onClick = { updater.download() },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            if (size > 0L) "Скачать обновление · ${formatBytes(size)}" else "Скачать обновление",
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun formatReleaseDate(iso: String): String {
    val date = iso.trim().take(10)
    val parts = date.split('-')
    return if (parts.size == 3 && parts[0].length == 4 && parts[1].length == 2 && parts[2].length == 2 &&
        parts.all { p -> p.all { it.isDigit() } }
    ) {
        "${parts[2]}.${parts[1]}.${parts[0]}"
    } else {
        iso.trim()
    }
}
