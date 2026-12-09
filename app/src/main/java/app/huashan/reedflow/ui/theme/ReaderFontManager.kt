package app.huashan.reedflow.ui.theme

import android.content.Context
import android.os.Build
import app.huashan.reedflow.BuildConfig
import app.huashan.reedflow.R
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.AndroidFont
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

/** Which letters a reader font is chosen for: the main (Chinese) font or the optional English font. */
enum class ReaderFontScript { CHINESE, LATIN }

/**
 * Reader typefaces. CHINESE entries are the main article font; LATIN entries are optional English
 * fonts that take over Latin letters and digits while Chinese text keeps the main font (Android 10+).
 * [variableWeight] fonts have a `wght` axis, so real Regular/Bold instances are used when paired.
 */
enum class ReaderFontChoice(
    val id: String,
    val displayName: String,
    val fileName: String?,
    val downloadUrl: String?,
    val licenseSummary: String,
    val githubAsset: GithubReleaseFontAsset? = null,
    val sha256: String? = null,
    val script: ReaderFontScript = ReaderFontScript.CHINESE,
    val variableWeight: Boolean = false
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
        licenseSummary = "On-Demand (~23.9 MB) · SIL Open Font License 1.1",
        variableWeight = true
    ),
    SMILEY_SANS(
        id = "smiley",
        displayName = "得意黑",
        fileName = "smiley_sans_oblique_v2_0_1.ttf",
        downloadUrl = null,
        licenseSummary = "On-Demand (~2.6 MB) · Display style · SIL Open Font License 1.1",
        githubAsset = GithubReleaseFontAsset(
            tag = "fonts-1",
            assetName = "SmileySans-Oblique-2.0.1.ttf",
            sha256 = "b447d7e781f08bc95c4c9f23ba71ed2b8ebb639aa7184485c71c4ca5afcd25c4"
        )
    ),
    SYSTEM_SANS(
        id = "system",
        displayName = "系统",
        fileName = null,
        downloadUrl = null,
        licenseSummary = "Android System Typeface"
    ),
    LITERATA(
        id = "literata",
        displayName = "Literata",
        fileName = "literata_opsz_wght.ttf",
        downloadUrl = "https://raw.githubusercontent.com/google/fonts/1179807583d55291a13604e30b6affd988d08bb4/ofl/literata/Literata%5Bopsz%2Cwght%5D.ttf",
        licenseSummary = "Serif · On-Demand (~0.9 MB) · SIL Open Font License 1.1",
        sha256 = "b41138c9373112f32abb589cc22e8674b06ed4048b0c513be922bdd26f274440",
        script = ReaderFontScript.LATIN,
        variableWeight = true
    ),
    SOURCE_SERIF_4(
        id = "sourceserif",
        displayName = "Source Serif 4",
        fileName = "source_serif_4_opsz_wght.ttf",
        downloadUrl = "https://raw.githubusercontent.com/google/fonts/1179807583d55291a13604e30b6affd988d08bb4/ofl/sourceserif4/SourceSerif4%5Bopsz%2Cwght%5D.ttf",
        licenseSummary = "Serif · On-Demand (~1.2 MB) · SIL Open Font License 1.1",
        sha256 = "97b2d4da6e3cb494b5a1e66ae176914d852ccabef49e0c02c0df25f3e39aca0b",
        script = ReaderFontScript.LATIN,
        variableWeight = true
    ),
    LORA(
        id = "lora",
        displayName = "Lora",
        fileName = "lora_wght.ttf",
        downloadUrl = "https://raw.githubusercontent.com/google/fonts/1179807583d55291a13604e30b6affd988d08bb4/ofl/lora/Lora%5Bwght%5D.ttf",
        licenseSummary = "Serif · On-Demand (~0.2 MB) · SIL Open Font License 1.1",
        sha256 = "822a6621ccbe8d97d20ac88c1c41f5615c9c2c202eaa75f272cd452aac6475a7",
        script = ReaderFontScript.LATIN,
        variableWeight = true
    ),
    INTER(
        id = "inter",
        displayName = "Inter",
        fileName = "inter_opsz_wght.ttf",
        downloadUrl = "https://raw.githubusercontent.com/google/fonts/1179807583d55291a13604e30b6affd988d08bb4/ofl/inter/Inter%5Bopsz%2Cwght%5D.ttf",
        licenseSummary = "Sans · On-Demand (~0.9 MB) · SIL Open Font License 1.1",
        sha256 = "29160a80ff49ddcab2c97711247e08b1fab27a484a329ce8b813d820dc559031",
        script = ReaderFontScript.LATIN,
        variableWeight = true
    ),
    OPEN_SANS(
        id = "opensans",
        displayName = "Open Sans",
        fileName = "open_sans_wdth_wght.ttf",
        downloadUrl = "https://raw.githubusercontent.com/google/fonts/1179807583d55291a13604e30b6affd988d08bb4/ofl/opensans/OpenSans%5Bwdth%2Cwght%5D.ttf",
        licenseSummary = "Sans · On-Demand (~0.5 MB) · SIL Open Font License 1.1",
        sha256 = "36643644f318a812aab2d2ed3bb98f8cf0872527f835fe9398d95fe6b9adb878",
        script = ReaderFontScript.LATIN,
        variableWeight = true
    ),
    IBM_PLEX_SANS(
        id = "plexsans",
        displayName = "IBM Plex Sans",
        fileName = "ibm_plex_sans_wdth_wght.ttf",
        downloadUrl = "https://raw.githubusercontent.com/google/fonts/1179807583d55291a13604e30b6affd988d08bb4/ofl/ibmplexsans/IBMPlexSans%5Bwdth%2Cwght%5D.ttf",
        licenseSummary = "Sans · On-Demand (~0.5 MB) · SIL Open Font License 1.1",
        sha256 = "3b031aa4216174205bd8471f88a49b91f093169e9e87bd5262242bc5967fe2e3",
        script = ReaderFontScript.LATIN,
        variableWeight = true
    ),
    ATKINSON_HYPERLEGIBLE(
        id = "atkinson",
        displayName = "Atkinson Hyperlegible",
        fileName = "atkinson_hyperlegible_next_wght.ttf",
        downloadUrl = "https://raw.githubusercontent.com/google/fonts/1179807583d55291a13604e30b6affd988d08bb4/ofl/atkinsonhyperlegiblenext/AtkinsonHyperlegibleNext%5Bwght%5D.ttf",
        licenseSummary = "Sans · On-Demand (~0.1 MB) · SIL Open Font License 1.1",
        sha256 = "5a455d1cfa099b601ab70751bb9673e8fe1854dc4500c80e1a220d0d75e31745",
        script = ReaderFontScript.LATIN,
        variableWeight = true
    );

    val isBuiltIn: Boolean get() = fileName == null

    companion object {
        val chineseChoices: List<ReaderFontChoice> = entries.filter { it.script == ReaderFontScript.CHINESE }
        val latinChoices: List<ReaderFontChoice> = entries.filter { it.script == ReaderFontScript.LATIN }

        /** The main (Chinese) reader font; unknown ids fall back to LXGW WenKai. */
        fun fromId(id: String?): ReaderFontChoice =
            chineseChoices.firstOrNull { it.id == id } ?: LXGW_WENKAI

        /** The optional English font; null means English text uses the main font. */
        fun latinFromId(id: String?): ReaderFontChoice? =
            latinChoices.firstOrNull { it.id == id }

        /** Pairing an English font with a Chinese one needs Typeface.CustomFallbackBuilder (Android 10). */
        val supportsLatinPairing: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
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
    private val appContext = context.applicationContext
    private val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
    private val loadedFamilies = mutableMapOf<ReaderFontChoice, FontFamily>()
    private val pairedFamilies = mutableMapOf<Pair<ReaderFontChoice, ReaderFontChoice>, FontFamily>()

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

    /**
     * The article font family: [choice] for Chinese text and, when [latin] is set and downloaded,
     * that English font for Latin letters and digits (Android 10+; older versions use [choice] only).
     */
    fun resolveFontFamily(choice: ReaderFontChoice, latin: ReaderFontChoice? = null): FontFamily {
        val main = resolveSingleFamily(choice)
        if (latin == null || latin.script != ReaderFontScript.LATIN || !ReaderFontChoice.supportsLatinPairing) return main
        val latinFile = fontFile(latin)?.takeIf(::isValidFontFile) ?: return main
        val cjk = if (isAvailable(choice)) choice else ReaderFontChoice.LXGW_WENKAI
        val cjkSource = when {
            cjk == ReaderFontChoice.SYSTEM_SANS -> PairedCjkSource.System
            cjk == ReaderFontChoice.LXGW_WENKAI -> PairedCjkSource.Resource(R.font.lxgw_wenkai_screen)
            else -> PairedCjkSource.FontFile(fontFile(cjk)!!, cjk.variableWeight)
        }
        return pairedFamilies.getOrPut(cjk to latin) {
            pairedLatinCjkFamily(appContext, latinFile, latin.variableWeight, cjkSource)
        }
    }

    private fun resolveSingleFamily(choice: ReaderFontChoice): FontFamily {
        return when (choice) {
            ReaderFontChoice.LXGW_WENKAI -> BuiltInWenKaiFontFamily
            ReaderFontChoice.SYSTEM_SANS -> FontFamily.SansSerif
            else -> {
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
            val expectedSha = asset?.sha256 ?: choice.sha256
            if (expectedSha != null) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(expectedSha, ignoreCase = true)) {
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
            pairedFamilies.keys.removeAll { it.first == choice || it.second == choice }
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
        pairedFamilies.clear()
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

/** Where the Chinese half of an English + Chinese font pair comes from. */
private sealed interface PairedCjkSource {
    data object System : PairedCjkSource
    data class Resource(val resId: Int) : PairedCjkSource
    data class FontFile(val file: File, val variableWeight: Boolean) : PairedCjkSource
}

/**
 * English font first, then the Chinese font, then the system fonts, built as one Android typeface
 * per weight. Compose's `FontFamily(Typeface)` would ignore font weight (no bold for headings or
 * Bionic Reading), so Regular and Bold are separate [AndroidFont]s; the Bold typeface uses the
 * real `wght` 700 instance of variable fonts and fake bold for static Chinese fonts.
 */
private fun pairedLatinCjkFamily(
    context: Context,
    latinFile: File,
    latinVariable: Boolean,
    cjk: PairedCjkSource
): FontFamily = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Bold).map { weight ->
        PairedTypefaceFont(weight) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                buildPairedTypeface(context, latinFile, latinVariable, cjk, weight.weight)
            } else {
                null
            }
        }
    }
)

@androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
private fun buildPairedTypeface(
    context: Context,
    latinFile: File,
    latinVariable: Boolean,
    cjk: PairedCjkSource,
    weight: Int
): android.graphics.Typeface {
    fun single(font: android.graphics.fonts.Font) = android.graphics.fonts.FontFamily.Builder(font).build()
    val latin = android.graphics.fonts.Font.Builder(latinFile).setWeight(weight).apply {
        if (latinVariable) setFontVariationSettings("'wght' $weight")
    }.build()
    val builder = android.graphics.Typeface.CustomFallbackBuilder(single(latin))
    when (cjk) {
        PairedCjkSource.System -> Unit
        is PairedCjkSource.Resource -> builder.addCustomFallback(
            single(android.graphics.fonts.Font.Builder(context.resources, cjk.resId).setWeight(400).build())
        )
        is PairedCjkSource.FontFile -> builder.addCustomFallback(
            single(
                android.graphics.fonts.Font.Builder(cjk.file).apply {
                    if (cjk.variableWeight) {
                        setWeight(weight)
                        setFontVariationSettings("'wght' $weight")
                    } else {
                        setWeight(400)
                    }
                }.build()
            )
        )
    }
    return builder
        .setSystemFallback("sans-serif")
        .setStyle(android.graphics.fonts.FontStyle(weight, android.graphics.fonts.FontStyle.FONT_SLANT_UPRIGHT))
        .build()
}

private class PairedTypefaceFont(
    override val weight: FontWeight,
    build: () -> android.graphics.Typeface?
) : AndroidFont(FontLoadingStrategy.Blocking, PairedTypefaceLoader, FontVariation.Settings()) {
    override val style: FontStyle = FontStyle.Normal
    val typeface: android.graphics.Typeface? by lazy { runCatching(build).getOrNull() }
}

private object PairedTypefaceLoader : AndroidFont.TypefaceLoader {
    override fun loadBlocking(context: Context, font: AndroidFont): android.graphics.Typeface? =
        (font as? PairedTypefaceFont)?.typeface

    override suspend fun awaitLoad(context: Context, font: AndroidFont): android.graphics.Typeface? =
        loadBlocking(context, font)
}
