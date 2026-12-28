package com.example.familytracker.data.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.familytracker.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

data class AppReleaseInfo(
    val versionName: String,
    val title: String,
    val changelog: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val releasePageUrl: String
)

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(val currentVersion: String) : AppUpdateUiState
    data class Available(val release: AppReleaseInfo) : AppUpdateUiState
    data class Downloading(
        val release: AppReleaseInfo,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateUiState
    data class ReadyToInstall(
        val release: AppReleaseInfo,
        val apkFile: File
    ) : AppUpdateUiState
    data class Error(val message: String) : AppUpdateUiState
}

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val _uiState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    private val _isHomePopupDismissed = MutableStateFlow(false)
    val isHomePopupDismissed: StateFlow<Boolean> = _isHomePopupDismissed.asStateFlow()

    private var downloadJob: Job? = null
    private var hasAutoChecked = false

    fun checkForUpdatesIfNeeded() {
        if (hasAutoChecked) return
        hasAutoChecked = true
        checkForUpdates(silentIfUpToDate = true)
    }

    fun checkForUpdates(silentIfUpToDate: Boolean = false) {
        val repo = BuildConfig.GITHUB_REPO.trim()
        if (repo.isBlank() || !repo.contains("/")) {
            if (!silentIfUpToDate) {
                _uiState.value = AppUpdateUiState.Error("Set GITHUB_REPO=owner/repo in local.properties.")
            }
            return
        }

        if (_uiState.value is AppUpdateUiState.Downloading) return

        scope.launch {
            if (!silentIfUpToDate) {
                _uiState.value = AppUpdateUiState.Checking
            }

            val result = runCatching {
                val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "FamShare-Android/${BuildConfig.VERSION_NAME}")
                }
                val code = conn.responseCode
                if (code == 404) {
                    error("No GitHub release published yet for $repo.")
                }
                if (code !in 200..299) {
                    error("GitHub API returned HTTP $code.")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                json.decodeFromString<GitHubReleaseDto>(body)
            }

            result.fold(
                onSuccess = { dto ->
                    val latestVersion = dto.tagName.trim().removePrefix("v").removePrefix("V")
                    val currentVersion = BuildConfig.VERSION_NAME.substringBefore("-")
                    val apkAsset = dto.assets.firstOrNull {
                        it.name.endsWith(".apk", ignoreCase = true)
                    }

                    if (isNewerVersion(latestVersion, currentVersion) && apkAsset != null) {
                        _isHomePopupDismissed.value = false
                        _uiState.value = AppUpdateUiState.Available(
                            AppReleaseInfo(
                                versionName = latestVersion,
                                title = dto.name.ifBlank { "FamShare v$latestVersion" },
                                changelog = dto.body.trim().ifBlank { "Bug fixes, map improvements, and performance polish." },
                                apkDownloadUrl = apkAsset.downloadUrl,
                                apkSizeBytes = apkAsset.size,
                                releasePageUrl = dto.htmlUrl
                            )
                        )
                    } else if (!silentIfUpToDate) {
                        _uiState.value = AppUpdateUiState.UpToDate(currentVersion)
                    }
                },
                onFailure = { err ->
                    if (!silentIfUpToDate) {
                        _uiState.value = AppUpdateUiState.Error(
                            err.message ?: "Could not check GitHub Releases right now."
                        )
                    }
                }
            )
        }
    }

    fun startInAppDownload(release: AppReleaseInfo) {
        downloadJob?.cancel()
        downloadJob = scope.launch {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val targetApk = File(updatesDir, "famshare-${release.versionName}.apk")
            val tempFile = File(updatesDir, "famshare-${release.versionName}.apk.part")

            _uiState.value = AppUpdateUiState.Downloading(
                release = release,
                progress = 0f,
                downloadedBytes = 0L,
                totalBytes = release.apkSizeBytes
            )

            try {
                val conn = (URL(release.apkDownloadUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    setRequestProperty("User-Agent", "FamShare-Android/${BuildConfig.VERSION_NAME}")
                }

                if (conn.responseCode !in 200..299) {
                    conn.disconnect()
                    _uiState.value = AppUpdateUiState.Error("Download failed (HTTP ${conn.responseCode}).")
                    return@launch
                }

                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
                var downloaded = 0L
                var lastEmitMs = 0L

                conn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 100L || downloaded == totalBytes) {
                                lastEmitMs = now
                                val pct = if (totalBytes > 0L) {
                                    (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                _uiState.value = AppUpdateUiState.Downloading(
                                    release = release,
                                    progress = pct,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes
                                )
                            }
                        }
                    }
                }
                conn.disconnect()

                if (targetApk.exists()) targetApk.delete()
                tempFile.renameTo(targetApk)

                _uiState.value = AppUpdateUiState.ReadyToInstall(release = release, apkFile = targetApk)

                withContext(Dispatchers.Main) {
                    launchApkInstaller(targetApk)
                }
            } catch (_: CancellationException) {
                tempFile.delete()
                _uiState.value = AppUpdateUiState.Available(release)
            } catch (e: Exception) {
                tempFile.delete()
                _uiState.value = AppUpdateUiState.Error(e.message ?: "APK download interrupted.")
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    fun dismissHomePopup() {
        _isHomePopupDismissed.value = true
    }

    fun launchApkInstaller(apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    companion object {
        fun isNewerVersion(remote: String, local: String): Boolean {
            val rParts = remote.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val lParts = local.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val maxLen = maxOf(rParts.size, lParts.size)
            for (i in 0 until maxLen) {
                val r = rParts.getOrElse(i) { 0 }
                val l = lParts.getOrElse(i) { 0 }
                if (r != l) return r > l
            }
            return false
        }
    }
}
