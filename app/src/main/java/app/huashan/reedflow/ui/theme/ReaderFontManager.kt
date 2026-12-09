package app.huashan.reedflow.ui.theme

import android.content.Context
import app.huashan.reedflow.BuildConfig
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * A font stored as an asset of a release in the app's own (private) GitHub repository. It is
 * downloaded through the GitHub API with the same read-only token used for app updates, and
 * checked against [sha256].
 */
data class GithubReleaseFontAsset(
    val tag: String,
    val assetName: String,
    val sha256: String
)

enum class ReaderFontChoice(
    val id: String,
    val displayName: String,
    val fileName: String?,
    val downloadUrl: String?,
    val licenseSummary: String,
    val githubAsset: GithubReleaseFontAsset? = null
) {
    LXGW_WENKAI(
        id = "wenkai",
        displayName = "霞鹜文楷",
        fileName = null,
        downloadUrl = null,
        licenseSummary = "Built-in · SIL Open Font License 1.1"
    ),
    RESOURCE_HAN_ROUNDED(
        id = "rounded",
        displayName = "资源圆体",
        fileName = "resource_han_rounded_cn_regular_v0_990.ttf",
        downloadUrl = null,
        licenseSummary = "On-Demand (~14.7 MB) · SIL Open Font License 1.1",
        githubAsset = GithubReleaseFontAsset(
            tag = "fonts-1",
            assetName = "ResourceHanRoundedCN-Regular-0.990.ttf",
            sha256 = "1c5c623f008eabef10c45135a48b01b46311f9369c28857355872cfe05f48dc0"
        )
    ),
    NOTO_SERIF_SC(
        id = "notoserif",
        displayName = "思源宋体",
        fileName = "noto_serif_sc_wght.ttf",
        downloadUrl = "https://raw.githubusercontent.com/google/fonts/main/ofl/notoserifsc/NotoSerifSC%5Bwght%5D.ttf",
        licenseSummary = "On-Demand (~23.9 MB) · SIL Open Font License 1.1"
    ),
    SYSTEM_SANS(
        id = "system",
        displayName = "系统",
        fileName = null,
        downloadUrl = null,
        licenseSummary = "Android System Typeface"
    );

    val isBuiltIn: Boolean get() = fileName == null

    companion object {
        fun fromId(id: String?): ReaderFontChoice =
            entries.firstOrNull { it.id == id } ?: LXGW_WENKAI
    }
}

data class FontDownloadStatus(
    val cachedChoices: Set<ReaderFontChoice> = setOf(
        ReaderFontChoice.LXGW_WENKAI,
        ReaderFontChoice.SYSTEM_SANS
    ),
    val downloadingChoice: ReaderFontChoice? = null,
    val errorMessage: String? = null
)

class ReaderFontManager(
    context: Context,
    private val httpClient: OkHttpClient
) {
    private val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
    private val loadedFamilies = mutableMapOf<ReaderFontChoice, FontFamily>()

    init {
        // Drop files of fonts that are no longer offered (e.g. LXGW Neo XiHei) and stale partial downloads.
        val keep = ReaderFontChoice.entries.mapNotNull { it.fileName }.toSet()
        fontsDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in keep) file.delete()
        }
    }

    private val _status = MutableStateFlow(FontDownloadStatus(cachedChoices = scanCached()))
    val status: StateFlow<FontDownloadStatus> = _status.asStateFlow()

    private fun scanCached(): Set<ReaderFontChoice> {
        val result = mutableSetOf(ReaderFontChoice.LXGW_WENKAI, ReaderFontChoice.SYSTEM_SANS)
        ReaderFontChoice.entries.forEach { choice ->
            val file = fontFile(choice)
            if (file != null && isValidFontFile(file)) {
                result += choice
            }
        }
        return result
    }

    fun fontFile(choice: ReaderFontChoice): File? =
        choice.fileName?.let { File(fontsDir, it) }

    fun isAvailable(choice: ReaderFontChoice): Boolean =
        choice.isBuiltIn || (fontFile(choice)?.let(::isValidFontFile) == true)

    fun resolveFontFamily(choice: ReaderFontChoice): FontFamily {
        return when (choice) {
            ReaderFontChoice.LXGW_WENKAI -> BuiltInWenKaiFontFamily
            ReaderFontChoice.SYSTEM_SANS -> FontFamily.SansSerif
            ReaderFontChoice.RESOURCE_HAN_ROUNDED,
            ReaderFontChoice.NOTO_SERIF_SC -> {
                loadedFamilies[choice]?.let { return it }
                val file = fontFile(choice)
                if (file != null && isValidFontFile(file)) {
                    // Register Normal weight so Compose synthesizes bold for headings & Bionic Reading
                    val family = FontFamily(
                        Font(file = file, weight = FontWeight.Normal)
                    )
                    loadedFamilies[choice] = family
                    family
                } else {
                    BuiltInWenKaiFontFamily
                }
            }
        }
    }

    suspend fun ensureDownloaded(
        choice: ReaderFontChoice,
        githubToken: () -> String? = { null }
    ): Result<FontFamily> = withContext(Dispatchers.IO) {
        if (isAvailable(choice)) {
            _status.update { it.copy(cachedChoices = scanCached(), errorMessage = null) }
            return@withContext Result.success(resolveFontFamily(choice))
        }
        if (choice.downloadUrl == null && choice.githubAsset == null) {
            return@withContext Result.success(resolveFontFamily(choice))
        }
        val targetFile = fontFile(choice) ?: return@withContext Result.success(BuiltInWenKaiFontFamily)
        val tempFile = File(fontsDir, "${targetFile.name}.part")

        _status.update { it.copy(downloadingChoice = choice, errorMessage = null) }
        runCatching {
            val asset = choice.githubAsset
            val token = asset?.let { githubToken()?.trim().orEmpty() }
            if (asset != null && token.isNullOrEmpty()) {
                error("add your GitHub token in Settings first (the same one used for app updates)")
            }
            val request = if (asset != null) {
                Request.Builder()
                    .url(resolveGithubAssetApiUrl(asset, token!!))
                    .header("Accept", "application/octet-stream")
                    .header("Authorization", "Bearer $token")
                    .header("X-GitHub-Api-Version", "2022-11-28")
            } else {
                Request.Builder().url(choice.downloadUrl!!)
            }.header("User-Agent", "ReedFlow/1.0 (Android; OpenSourceFontLoader)").build()
            val digest = MessageDigest.getInstance("SHA-256")
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Font download failed with HTTP ${response.code}")
                }
                val body = response.body ?: error("Empty font response")
                FileOutputStream(tempFile).use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            digest.update(buffer, 0, read)
                            out.write(buffer, 0, read)
                        }
                    }
                }
            }
            if (asset != null) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(asset.sha256, ignoreCase = true)) {
                    tempFile.delete()
                    error("downloaded font does not match its SHA-256 checksum")
                }
            }
            if (!isValidFontFile(tempFile)) {
                tempFile.delete()
                error("Downloaded file is not a valid TrueType/OpenType font")
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            loadedFamilies.remove(choice)
            val resolved = resolveFontFamily(choice)
            _status.update {
                it.copy(
                    cachedChoices = scanCached(),
                    downloadingChoice = null,
                    errorMessage = null
                )
            }
            resolved
        }.onFailure { err ->
            tempFile.delete()
            _status.update {
                it.copy(
                    downloadingChoice = null,
                    errorMessage = err.message ?: "字体下载失败"
                )
            }
        }
    }

    private fun resolveGithubAssetApiUrl(asset: GithubReleaseFontAsset, token: String): String {
        val request = Request.Builder()
            .url("https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/tags/${asset.tag}")
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer $token")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "ReedFlow/1.0 (Android; OpenSourceFontLoader)")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (response.code == 401 || response.code == 403 || response.code == 404) {
                error("GitHub token can't read the font release (HTTP ${response.code})")
            }
            if (!response.isSuccessful) error("Font lookup failed with HTTP ${response.code}")
            val assets = JSONObject(response.body?.string().orEmpty()).optJSONArray("assets")
                ?: error("Font release has no files")
            for (i in 0 until assets.length()) {
                val item = assets.optJSONObject(i) ?: continue
                if (item.optString("name") == asset.assetName) {
                    return item.optString("url").ifBlank { error("Font file has no download URL") }
                }
            }
            error("Font file ${asset.assetName} is missing from the release")
        }
    }

    fun cachedFontsSizeBytes(): Long =
        fontsDir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L

    fun clearDownloadedFonts() {
        loadedFamilies.clear()
        fontsDir.listFiles()?.forEach { it.delete() }
        _status.update {
            FontDownloadStatus(cachedChoices = scanCached())
        }
    }

    private fun isValidFontFile(file: File): Boolean {
        if (!file.isFile || file.length() < 100_000L) return false
        return runCatching {
            val header = ByteArray(4)
            file.inputStream().use { stream ->
                if (stream.read(header) != 4) return false
            }
            // TrueType (00 01 00 00) or OpenType ('OTTO') or 'true'
            val isTtf = header[0] == 0.toByte() && header[1] == 1.toByte() &&
                header[2] == 0.toByte() && header[3] == 0.toByte()
            val tag = String(header, Charsets.US_ASCII)
            isTtf || tag == "OTTO" || tag == "true" || tag == "ttcf"
        }.getOrDefault(false)
    }
}
