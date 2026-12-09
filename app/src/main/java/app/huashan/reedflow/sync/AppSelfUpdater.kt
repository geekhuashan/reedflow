package app.huashan.reedflow.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import app.huashan.reedflow.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class GithubReleaseUpdate(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkFileName: String,
    val apkApiAssetUrl: String,
    val apkBrowserUrl: String,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
    val sha256ApiAssetUrl: String?,
    val isNewer: Boolean
)

sealed interface SelfUpdateStatus {
    data object Idle : SelfUpdateStatus
    data object Checking : SelfUpdateStatus
    data class UpToDate(val currentVersion: String) : SelfUpdateStatus
    data class UpdateAvailable(val release: GithubReleaseUpdate) : SelfUpdateStatus
    data class Downloading(val release: GithubReleaseUpdate, val progressPercent: Int) : SelfUpdateStatus
    data class ReadyToInstall(val release: GithubReleaseUpdate, val apkFile: File) : SelfUpdateStatus
    data class Error(val message: String) : SelfUpdateStatus
}

class AppSelfUpdater(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    private val otaDir = File(context.cacheDir, "ota").apply { mkdirs() }

    suspend fun checkLatestRelease(
        githubReadToken: String?,
        repoFullName: String = BuildConfig.GITHUB_REPO,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): Result<GithubReleaseUpdate> = withContext(Dispatchers.IO) {
        runCatching {
            val reqBuilder = Request.Builder()
                .url("https://api.github.com/repos/$repoFullName/releases?per_page=30")
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "ReedFlow/${BuildConfig.VERSION_NAME} (Android; SelfUpdater)")

            val cleanToken = githubReadToken?.trim().orEmpty()
            if (cleanToken.isNotEmpty()) {
                reqBuilder.header("Authorization", "Bearer " + cleanToken)
            }

            httpClient.newCall(reqBuilder.get().build()).execute().use { resp ->
                if (resp.code == 404 && cleanToken.isEmpty()) {
                    error("私有仓库需先配置 GitHub 只读 Token（Contents: Read-only）")
                }
                if (resp.code == 401 || resp.code == 403) {
                    error("GitHub Token 无效或无该仓库 Contents: Read 权限 (HTTP ${resp.code})")
                }
                if (!resp.isSuccessful) {
                    error("检查更新失败 (HTTP ${resp.code})")
                }
                val bodyText = resp.body?.string().orEmpty().trim()
                val latestObj = if (bodyText.startsWith("[")) {
                    selectNewestRelease(JSONArray(bodyText))
                        ?: error("仓库尚无已发布的 GitHub Release")
                } else {
                    JSONObject(bodyText)
                }
                parseReleaseJson(latestObj, currentVersionName)
            }
        }
    }

    suspend fun downloadAndVerifyApk(
        release: GithubReleaseUpdate,
        githubReadToken: String?,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            otaDir.mkdirs()
            val cleanToken = githubReadToken?.trim().orEmpty()

            // 1. Resolve expected SHA-256 (from GitHub asset digest or .sha256 sidecar asset)
            val expectedHash = release.expectedSha256?.lowercase()
                ?: release.sha256ApiAssetUrl?.let { shaUrl ->
                    fetchAssetString(shaUrl, cleanToken)
                        ?.trim()
                        ?.split(Regex("\\s+"))
                        ?.firstOrNull()
                        ?.lowercase()
                        ?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
                }

            // 2. Stream arm64-v8a APK via GitHub REST API asset URL (Accept: application/octet-stream works for private repos!)
            val downloadUrl = release.apkApiAssetUrl.ifBlank { release.apkBrowserUrl }
            val reqBuilder = Request.Builder()
                .url(downloadUrl)
                .header("Accept", "application/octet-stream")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "ReedFlow/${BuildConfig.VERSION_NAME} (Android; SelfUpdater)")

            if (cleanToken.isNotEmpty()) {
                reqBuilder.header("Authorization", "Bearer " + cleanToken)
            }

            val partFile = File(otaDir, "reedflow-update-arm64-v8a.apk.part")
            val finalFile = File(otaDir, "ReedFlow-${release.versionName}-arm64-v8a.apk")
            val digest = MessageDigest.getInstance("SHA-256")

            httpClient.newCall(reqBuilder.get().build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("APK 下载失败 (HTTP ${resp.code})")
                }
                val body = resp.body ?: error("空的 APK 响应体")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes

                FileOutputStream(partFile).use { out ->
                    val buf = ByteArray(32 * 1024)
                    var downloaded = 0L
                    var lastEmitted = -1
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastEmitted) {
                                    lastEmitted = pct
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                }
            }

            // Verify APK ZIP magic header ('PK\x03\x04')
            val magic = ByteArray(4)
            partFile.inputStream().use { it.read(magic) }
            val isZip = magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte() &&
                magic[2] == 0x03.toByte() && magic[3] == 0x04.toByte()
            if (!isZip || partFile.length() < 1_000_000L) {
                partFile.delete()
                error("下载的文件不是有效的 Android APK 安装包")
            }

            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!expectedHash.isNullOrBlank() && actualHash != expectedHash) {
                partFile.delete()
                error("APK SHA-256 校验不匹配（期望 ${expectedHash.take(10)}…，实际 ${actualHash.take(10)}…）")
            }

            otaDir.listFiles()?.filter { it != partFile }?.forEach { it.delete() }
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            onProgress(100)
            finalFile
        }
    }

    /**
     * Launches Android Package Installer for seamless in-place cover update.
     * Returns false if Android first needs the user to grant "Install unknown apps" for ReedFlow.
     */
    fun triggerInstallApk(apkFile: File): Boolean {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return false
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.apkprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }

    private fun fetchAssetString(assetApiUrl: String, cleanToken: String): String? {
        return runCatching {
            val b = Request.Builder()
                .url(assetApiUrl)
                .header("Accept", "application/octet-stream")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "ReedFlow/${BuildConfig.VERSION_NAME}")
            if (cleanToken.isNotEmpty()) {
                b.header("Authorization", "Bearer " + cleanToken)
            }
            httpClient.newCall(b.get().build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()
    }

    companion object {
        const val GITHUB_TOKEN_VAULT_SLOT = "github_release_read_token"

        /**
         * The published release with the highest version that carries an APK. GitHub does not list
         * releases newest-first (the "latest" one comes first, the rest by tag name, so "beta.9"
         * sorts above "beta.14"); taking the first entry missed newer releases.
         */
        fun selectNewestRelease(releases: JSONArray): JSONObject? {
            var best: JSONObject? = null
            var bestVersion = ""
            for (i in 0 until releases.length()) {
                val candidate = releases.optJSONObject(i) ?: continue
                if (candidate.optBoolean("draft", false)) continue
                val tag = candidate.optString("tag_name").trim()
                if (tag.isBlank()) continue
                val assets = candidate.optJSONArray("assets") ?: continue
                val hasApk = (0 until assets.length()).any { idx ->
                    assets.optJSONObject(idx)?.optString("name")?.lowercase()?.endsWith(".apk") == true
                }
                if (!hasApk) continue
                val version = normalizeVersion(tag)
                if (best == null || compareVersions(version, bestVersion) > 0) {
                    best = candidate
                    bestVersion = version
                }
            }
            return best
        }

        fun parseReleaseJson(json: JSONObject, currentVersionName: String): GithubReleaseUpdate {
            val tagName = json.optString("tag_name").trim()
            if (tagName.isBlank()) error("Release 缺少 tag_name")
            val cleanRemoteVersion = normalizeVersion(tagName)
            val htmlUrl = json.optString("html_url")
            val body = json.optString("body")

            val assets = json.optJSONArray("assets")
                ?: error("该 Release 下尚未上传 APK 安装包")

            var chosenApkObj: JSONObject? = null
            var fallbackApkObj: JSONObject? = null
            val shaAssetsByName = mutableMapOf<String, String>()

            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val lower = name.lowercase()
                if (lower.endsWith(".sha256")) {
                    shaAssetsByName[name] = asset.optString("url")
                } else if (lower.endsWith(".apk")) {
                    if (lower.contains("arm64-v8a") || lower.contains("arm64")) {
                        chosenApkObj = asset
                    } else if (fallbackApkObj == null) {
                        fallbackApkObj = asset
                    }
                }
            }

            val apkAsset = chosenApkObj ?: fallbackApkObj
                ?: error("该 Release 未包含 arm64-v8a APK 文件")

            val apkName = apkAsset.optString("name")
            val rawDigest = apkAsset.optString("digest")
                .removePrefix("sha256:")
                .lowercase()
                .takeIf { it.matches(Regex("[0-9a-f]{64}")) }

            val matchingShaUrl = shaAssetsByName["$apkName.sha256"]
                ?: shaAssetsByName.entries.firstOrNull { it.key.contains("arm64") }?.value

            return GithubReleaseUpdate(
                tagName = tagName,
                versionName = cleanRemoteVersion,
                releaseNotes = body,
                htmlUrl = htmlUrl,
                apkFileName = apkName,
                apkApiAssetUrl = apkAsset.optString("url"),
                apkBrowserUrl = apkAsset.optString("browser_download_url"),
                apkSizeBytes = apkAsset.optLong("size", 0L),
                expectedSha256 = rawDigest,
                sha256ApiAssetUrl = matchingShaUrl,
                isNewer = isRemoteVersionNewer(currentVersionName, cleanRemoteVersion)
            )
        }

        fun normalizeVersion(raw: String): String =
            raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .removeSuffix("-debug")

        fun isRemoteVersionNewer(currentRaw: String, remoteRaw: String): Boolean {
            return compareVersions(normalizeVersion(currentRaw), normalizeVersion(remoteRaw)) < 0
        }

        private fun compareVersions(a: String, b: String): Int {
            val aCoreStr = a.substringBefore('-')
            val bCoreStr = b.substringBefore('-')
            val aPre = a.substringAfter('-', missingDelimiterValue = "")
            val bPre = b.substringAfter('-', missingDelimiterValue = "")

            val aParts = aCoreStr.split('.').map { it.toIntOrNull() ?: 0 }
            val bParts = bCoreStr.split('.').map { it.toIntOrNull() ?: 0 }
            val maxCore = maxOf(aParts.size, bParts.size, 3)
            for (i in 0 until maxCore) {
                val av = aParts.getOrElse(i) { 0 }
                val bv = bParts.getOrElse(i) { 0 }
                if (av != bv) return av.compareTo(bv)
            }

            // Same numeric core (e.g. 0.1 == 0.1.0): stable ("") is newer than pre-release ("beta")
            if (aPre.isEmpty() && bPre.isEmpty()) return 0
            if (aPre.isEmpty()) return 1
            if (bPre.isEmpty()) return -1

            val aTokens = aPre.split('.', '-')
            val bTokens = bPre.split('.', '-')
            val maxPre = maxOf(aTokens.size, bTokens.size)
            for (i in 0 until maxPre) {
                if (i >= aTokens.size) return -1
                if (i >= bTokens.size) return 1
                val at = aTokens[i]
                val bt = bTokens[i]
                val an = at.toIntOrNull()
                val bn = bt.toIntOrNull()
                val cmp = if (an != null && bn != null) {
                    an.compareTo(bn)
                } else {
                    at.lowercase().compareTo(bt.lowercase())
                }
                if (cmp != 0) return cmp
            }
            return 0
        }
    }
}
