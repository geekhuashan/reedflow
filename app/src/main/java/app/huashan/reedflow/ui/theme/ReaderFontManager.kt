package app.huashan.reedflow.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.huashan.reedflow.BuildConfig
import app.huashan.reedflow.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

/**
 * A font stored as an asset of a release in the app's own GitHub repository (`fonts-1`). It is
 * downloaded from the public release URL, or through the GitHub API when a read-only token is set
 * (needed only while the repository is private), and checked against [sha256].
 */
data class GithubReleaseFontAsset(
    val tag: String,
    val assetName: String,
    val sha256: String
)

/** Which letters a reader font is chosen for: the main (Chinese) font or the optional English font. */
enum class ReaderFontScript { CHINESE, LATIN }

private fun googleFont(path: String): String =
    "https://raw.githubusercontent.com/google/fonts/1179807583d55291a13604e30b6affd988d08bb4/ofl/$path"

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
    val variableWeight: Boolean = false,
    val archiveEntry: String? = null,
    val officialDownloadPage: String? = null
) {
    SOURCE_HAN_SANS(
        id = "sourcehansans",
        displayName = "思源黑体",
        fileName = null,
        downloadUrl = null,
        licenseSummary = "Default · SIL Open Font License 1.1",
        variableWeight = true
    ),
    LXGW_WENKAI(
        id = "wenkai",
        displayName = "霞鹜文楷",
        fileName = "lxgw_wenkai_screen_v1_530.ttf",
        downloadUrl = "https://github.com/lxgw/LxgwWenKai-Screen/releases/download/v1.530/LXGWWenKaiScreen.ttf",
        licenseSummary = "Screen edition · On demand · SIL OFL 1.1",
        sha256 = "abd13364163e3cd84372b333f2fdcee9efb848634668f1c0ce5788dcd059ee61"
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
        fileName = "source_han_serif_cn_2_003.ttf",
        downloadUrl = "https://raw.githubusercontent.com/adobe-fonts/source-han-serif/2.003R/Variable/TTF/Subset/SourceHanSerifCN-VF.ttf",
        licenseSummary = "On demand (~25 MB) · SIL OFL 1.1",
        sha256 = "8e052cbcdbd0f03496c9ad05da7d57901549286d5efd30f3caf66a393f6c389b",
        variableWeight = true
    ),
    ZHUQUE_FANGSONG(
        id = "zhuque",
        displayName = "朱雀仿宋",
        fileName = "zhuque_fangsong_v0_212.ttf",
        downloadUrl = "https://github.com/TrionesType/zhuque/releases/download/v0.212/ZhuqueFangsong-v0.212.zip",
        licenseSummary = "On demand (~9 MB) · SIL OFL 1.1",
        sha256 = "558c62730844fe54ba220146ed62f859d4e2880188d92d985f8921c6e3743bc4",
        archiveEntry = "ZhuqueFangsong-Regular.ttf"
    ),
    MISANS(
        id = "misans",
        displayName = "MiSans",
        fileName = null,
        downloadUrl = null,
        licenseSummary = "Download from Xiaomi, then import the font file",
        officialDownloadPage = "https://hyperos.mi.com/font/zh/"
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
    ROBOTO(
        id = "roboto",
        displayName = "Roboto",
        fileName = "roboto_wdth_wght.ttf",
        downloadUrl = googleFont("roboto/Roboto%5Bwdth%2Cwght%5D.ttf"),
        licenseSummary = "Sans · On demand · SIL OFL 1.1",
        sha256 = "d7598e12c5dbef095ff8272cfc55da0250bd07fbdecbac8a530b9b277872a134",
        script = ReaderFontScript.LATIN,
        variableWeight = true
    ),
    POPPINS(
        id = "poppins",
        displayName = "Poppins",
        fileName = "poppins_regular.ttf",
        downloadUrl = googleFont("poppins/Poppins-Regular.ttf"),
        licenseSummary = "Sans · On demand · SIL OFL 1.1",
        sha256 = "7e65201e9b79159e2300267cc885e16c8dcef2424cdfa09a29bfb0980a94a7ba",
        script = ReaderFontScript.LATIN
    ),
    LATO(
        id = "lato",
        displayName = "Lato",
        fileName = "lato_regular.ttf",
        downloadUrl = googleFont("lato/Lato-Regular.ttf"),
        licenseSummary = "Sans · On demand · SIL OFL 1.1",
        sha256 = "d636e4683231f931eda222d588e944d082bfd3bdba02f928bee461c0f185b251",
        script = ReaderFontScript.LATIN
    ),
    MONTSERRAT(
        id = "montserrat",
        displayName = "Montserrat",
        fileName = "montserrat_wght.ttf",
        downloadUrl = googleFont("montserrat/Montserrat%5Bwght%5D.ttf"),
        licenseSummary = "Sans · On demand · SIL OFL 1.1",
        sha256 = "0f7b311b2f3279e4eef9b2f968bcdbab6e28f4daeb1f049f4f278a902bcd82f7",
        script = ReaderFontScript.LATIN,
        variableWeight = true
    ),
    PLAYFAIR_DISPLAY(
        id = "playfair",
        displayName = "Playfair Display",
        fileName = "playfair_display_wght.ttf",
        downloadUrl = googleFont("playfairdisplay/PlayfairDisplay%5Bwght%5D.ttf"),
        licenseSummary = "Serif · On demand · SIL OFL 1.1",
        sha256 = "c40f2293766a503bc70cce9e512ef844a4ccb7cbcde792fe2ea31d191917d8d6",
        script = ReaderFontScript.LATIN,
        variableWeight = true
    ),
    JETBRAINS_MONO(
        id = "jetbrainsmono",
        displayName = "JetBrains Mono",
        fileName = "jetbrains_mono_wght.ttf",
        downloadUrl = googleFont("jetbrainsmono/JetBrainsMono%5Bwght%5D.ttf"),
        licenseSummary = "Monospace · On demand · SIL OFL 1.1",
        sha256 = "48715a42ec242c21e9f02692891e147d022299a52e48d5e413e1a942193ffeda",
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

    val isBuiltIn: Boolean get() = fileName == null && officialDownloadPage == null

    companion object {
        val default: ReaderFontChoice = SOURCE_HAN_SANS
        val chineseChoices: List<ReaderFontChoice> = entries.filter { it.script == ReaderFontScript.CHINESE }
        val latinChoices: List<ReaderFontChoice> = entries.filter { it.script == ReaderFontScript.LATIN }

        fun fromId(id: String?): ReaderFontChoice =
            chineseChoices.firstOrNull { it.id == id && it.officialDownloadPage == null } ?: default

        /** The optional English font; null means English text uses the main font. */
        fun latinFromId(id: String?): ReaderFontChoice? =
            latinChoices.firstOrNull { it.id == id }

        /** Pairing an English font with a Chinese one needs Typeface.CustomFallbackBuilder (Android 10). */
        val supportsLatinPairing: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    }
}

data class FontDownloadStatus(
    val cachedChoices: Set<ReaderFontChoice> = setOf(
        ReaderFontChoice.default,
        ReaderFontChoice.SYSTEM_SANS
    ),
    val importedFonts: List<ImportedReaderFont> = emptyList(),
    val downloadingChoice: ReaderFontChoice? = null,
    val isImporting: Boolean = false,
    val errorMessage: String? = null
)

data class ImportedReaderFont(val id: String, val displayName: String)

class ReaderFontManager(
    context: Context,
    private val httpClient: OkHttpClient
) {
    private val appContext = context.applicationContext
    private val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
    private val importsDir = File(context.noBackupFilesDir, "reader-fonts").apply { mkdirs() }
    private val changes = Mutex()
    private val loadedFamilies = ConcurrentHashMap<PairedCjkSource.FontFile, FontFamily>()
    private val pairedFamilies = ConcurrentHashMap<Pair<PairedCjkSource, PairedCjkSource.FontFile>, FontFamily>()

    init {
        fontsDir.listFiles { file -> file.isFile && file.name.endsWith(".part") }?.forEach(File::delete)
        importsDir.listFiles { file -> file.name.startsWith(".import-") }?.forEach(File::deleteRecursively)
    }

    private val _status = MutableStateFlow(FontDownloadStatus(cachedChoices = scanCached(), importedFonts = scanImports()))
    val status: StateFlow<FontDownloadStatus> = _status.asStateFlow()

    private fun scanCached(): Set<ReaderFontChoice> =
        ReaderFontChoice.entries.filterTo(mutableSetOf(), ::isAvailable)

    private fun fontFile(choice: ReaderFontChoice): File? =
        choice.fileName?.let { File(fontsDir, it) }

    private fun cachedFontFile(choice: ReaderFontChoice): File? =
        fontFile(choice)?.takeIf(::isValidFontFile)
            ?: if (choice == ReaderFontChoice.NOTO_SERIF_SC) {
                File(fontsDir, "noto_serif_sc_wght.ttf").takeIf(::isValidFontFile)
            } else null

    fun isAvailable(choice: ReaderFontChoice): Boolean =
        choice.isBuiltIn || cachedFontFile(choice) != null

    fun resolveFontFamily(
        choice: ReaderFontChoice,
        latin: ReaderFontChoice?,
        importedCjkId: String?,
        importedLatinId: String?
    ): FontFamily {
        val cjk = importedSource(importedCjkId) ?: when (choice) {
            ReaderFontChoice.SYSTEM_SANS -> PairedCjkSource.System
            else -> catalogSource(choice) ?: PairedCjkSource.Resource(R.font.source_han_sans_cn)
        }
        val english = importedSource(importedLatinId) ?: latin?.let(::catalogSource)
        if (english != null && ReaderFontChoice.supportsLatinPairing) {
            return pairedFamilies.getOrPut(cjk to english) { pairedLatinCjkFamily(appContext, english, cjk) }
        }
        return when (cjk) {
            PairedCjkSource.System -> FontFamily.SansSerif
            is PairedCjkSource.Resource -> BuiltInSourceHanSansFontFamily
            is PairedCjkSource.FontFile -> singleFontFamily(cjk)
        }
    }

    /** The font on its own (no pairing), to draw its name in the font picker; null when not on the device. */
    fun previewFontFamily(choice: ReaderFontChoice): FontFamily? = when (choice) {
        ReaderFontChoice.SYSTEM_SANS -> FontFamily.SansSerif
        ReaderFontChoice.SOURCE_HAN_SANS -> BuiltInSourceHanSansFontFamily
        else -> catalogSource(choice)?.let(::singleFontFamily)
    }

    fun previewImportedFontFamily(id: String): FontFamily? = importedSource(id)?.let(::singleFontFamily)

    private fun singleFontFamily(source: PairedCjkSource.FontFile): FontFamily = loadedFamilies.getOrPut(source) {
        val weights = if (source.variableWeight) listOf(FontWeight.Normal, FontWeight.Bold) else listOf(FontWeight.Normal)
        FontFamily(weights.map { Font(file = source.file, weight = it) })
    }

    private fun catalogSource(choice: ReaderFontChoice): PairedCjkSource.FontFile? =
        cachedFontFile(choice)?.let { PairedCjkSource.FontFile(it, choice.variableWeight) }

    private fun importDirectory(id: String?): File? =
        id?.takeIf { SHA256.matches(it) }?.let { File(importsDir, it) }

    private fun importedSource(id: String?): PairedCjkSource.FontFile? =
        importDirectory(id)?.let { File(it, "font") }?.takeIf(::isValidFontFile)
            ?.let { PairedCjkSource.FontFile(it, false) }

    private fun scanImports(): List<ImportedReaderFont> = importsDir.listFiles().orEmpty().mapNotNull { directory ->
        if (importedSource(directory.name) == null) return@mapNotNull null
        val name = runCatching { File(directory, "name").readText().take(120) }.getOrNull()
            ?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        ImportedReaderFont(directory.name, name)
    }.sortedBy { it.displayName.lowercase() }

    suspend fun importFont(uri: Uri): Result<ImportedReaderFont> = withContext(Dispatchers.IO) {
        changes.withLock {
            _status.update { it.copy(isImporting = true, errorMessage = null) }
            runCatching {
                val resolver = appContext.contentResolver
                val fileName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
                val name = fileName?.substringBeforeLast('.')?.trim()?.take(120)?.takeIf(String::isNotBlank)
                    ?: "Imported font"
                val staging = Files.createTempDirectory(importsDir.toPath(), ".import-").toFile()
                try {
                    val file = File(staging, "font")
                    val digest = resolver.openInputStream(uri)?.use { copyFont(it, file) }
                        ?: error("Could not open the font file")
                    require(canLoadFont(file)) {
                        "Choose a valid TTF, OTF, or TTC font file"
                    }
                    val target = requireNotNull(importDirectory(digest))
                    if (!target.isDirectory) {
                        File(staging, "name").writeText(name)
                        check(staging.renameTo(target)) { "Could not save the font" }
                    }
                    scanImports().first { it.id == digest }
                } finally {
                    staging.deleteRecursively()
                }
            }.also { result ->
                _status.update {
                    it.copy(
                        importedFonts = scanImports(),
                        isImporting = false,
                        errorMessage = result.exceptionOrNull()?.message
                    )
                }
            }
        }
    }

    suspend fun removeImportedFont(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        changes.withLock {
            runCatching {
                val directory = requireNotNull(importDirectory(id))
                check(directory.deleteRecursively()) { "Could not remove the font" }
                val source = PairedCjkSource.FontFile(File(directory, "font"), false)
                loadedFamilies.remove(source)
                pairedFamilies.keys.removeAll { it.first == source || it.second == source }
                _status.update { it.copy(importedFonts = scanImports(), errorMessage = null) }
            }
        }
    }

    suspend fun ensureDownloaded(
        choice: ReaderFontChoice,
        githubToken: () -> String? = { null }
    ): Result<Unit> = withContext(Dispatchers.IO) {
        changes.withLock { downloadLocked(choice, githubToken) }
    }

    private fun downloadLocked(choice: ReaderFontChoice, githubToken: () -> String?): Result<Unit> {
        if (isAvailable(choice)) {
            _status.update { it.copy(cachedChoices = scanCached(), errorMessage = null) }
            return Result.success(Unit)
        }
        val targetFile = fontFile(choice) ?: return Result.failure(IllegalArgumentException("No downloadable font"))
        val tempFile = File(fontsDir, "${targetFile.name}.part")

        _status.update { it.copy(downloadingChoice = choice, errorMessage = null) }
        return runCatching {
            val asset = choice.githubAsset
            val token = asset?.let { githubToken()?.trim().orEmpty() }
            val request = when {
                // A token (optional) reads the release through the API, which also works while the repo is private.
                asset != null && !token.isNullOrEmpty() -> Request.Builder()
                    .url(resolveGithubAssetApiUrl(asset, token))
                    .header("Accept", "application/octet-stream")
                    .header("Authorization", "Bearer $token")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                // Public repo: plain release download, no account needed.
                asset != null -> Request.Builder().url(publicGithubAssetUrl(asset))
                else -> Request.Builder().url(choice.downloadUrl!!)
            }.header("User-Agent", "ReedFlow/1.0 (Android; OpenSourceFontLoader)").build()
            val actual = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    if (asset != null && token.isNullOrEmpty() && response.code == 404) {
                        error("font release not reachable; add a GitHub read-only token in Settings if the repository is private")
                    }
                    error("Font download failed with HTTP ${response.code}")
                }
                val body = response.body ?: error("Empty font response")
                body.byteStream().use { input ->
                    val entry = choice.archiveEntry
                    if (entry == null) copyFont(input, tempFile) else copyFontFromArchive(input, entry, tempFile)
                }
            }
            val expectedSha = requireNotNull(asset?.sha256 ?: choice.sha256)
            check(actual.equals(expectedSha, ignoreCase = true)) {
                "Downloaded font does not match its SHA-256 checksum"
            }
            check(canLoadFont(tempFile)) {
                "Downloaded file is not a valid TrueType/OpenType font"
            }
            check(tempFile.renameTo(targetFile)) { "Could not save the font" }
            _status.update {
                it.copy(
                    cachedChoices = scanCached(),
                    downloadingChoice = null,
                    errorMessage = null
                )
            }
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

    private fun copyFontFromArchive(input: InputStream, entryName: String, destination: File): String =
        ZipInputStream(input).use { zip ->
            val entry = zip.nextEntry
            check(entry != null && !entry.isDirectory && entry.name == entryName) { "Font archive has an unexpected layout" }
            copyFont(zip, destination)
        }

    private fun copyFont(input: InputStream, destination: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileOutputStream(destination).use { out ->
            val buffer = ByteArray(32 * 1024)
            var remaining = MAX_FONT_BYTES
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                remaining -= read
                check(remaining >= 0) { "Font exceeds the 64 MiB limit" }
                digest.update(buffer, 0, read)
                out.write(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun publicGithubAssetUrl(asset: GithubReleaseFontAsset): String =
        "https://github.com/${BuildConfig.GITHUB_REPO}/releases/download/${asset.tag}/${asset.assetName}"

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

    suspend fun clearDownloadedFonts() {
        changes.withLock {
            loadedFamilies.clear()
            pairedFamilies.clear()
            fontsDir.listFiles()?.forEach { it.delete() }
            _status.update {
                it.copy(cachedChoices = scanCached(), downloadingChoice = null, errorMessage = null)
            }
        }
    }

    private fun isValidFontFile(file: File): Boolean {
        if (!file.isFile || file.length() !in 12L..MAX_FONT_BYTES.toLong()) return false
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

    private fun canLoadFont(file: File): Boolean =
        isValidFontFile(file) && runCatching { Typeface.Builder(file).build() != null }.getOrDefault(false)

    private companion object {
        const val MAX_FONT_BYTES = 64 * 1024 * 1024
        val SHA256 = Regex("[0-9a-f]{64}")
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
 * per weight. Real bold is registered when both fonts provide it. Otherwise Compose synthesizes
 * bold for the combined family, preserving headings and Bionic Reading.
 */
private fun pairedLatinCjkFamily(
    context: Context,
    latin: PairedCjkSource.FontFile,
    cjk: PairedCjkSource
): FontFamily {
    val cjkCanUseRealBold = cjk !is PairedCjkSource.FontFile || cjk.variableWeight
    val weights = if (latin.variableWeight && cjkCanUseRealBold) {
        listOf(FontWeight.Normal, FontWeight.Bold)
    } else {
        listOf(FontWeight.Normal)
    }
    return FontFamily(weights.map { weight ->
        PairedTypefaceFont(weight) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                buildPairedTypeface(context, latin, cjk, weight.weight)
            } else {
                null
            }
        }
    })
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
private fun buildPairedTypeface(
    context: Context,
    latin: PairedCjkSource.FontFile,
    cjk: PairedCjkSource,
    weight: Int
): android.graphics.Typeface {
    fun single(font: android.graphics.fonts.Font) = android.graphics.fonts.FontFamily.Builder(font).build()
    val latinFont = android.graphics.fonts.Font.Builder(latin.file).setWeight(weight).apply {
        if (latin.variableWeight) setFontVariationSettings("'wght' $weight")
    }.build()
    val builder = android.graphics.Typeface.CustomFallbackBuilder(single(latinFont))
    when (cjk) {
        PairedCjkSource.System -> Unit
        is PairedCjkSource.Resource -> builder.addCustomFallback(
            single(android.graphics.fonts.Font.Builder(context.resources, cjk.resId)
                .setWeight(weight)
                .setFontVariationSettings("'wght' $weight")
                .build())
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
