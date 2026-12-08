package app.huashan.reedflow.ui.theme

import android.content.Context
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
import java.io.File
import java.io.FileOutputStream

enum class ReaderFontChoice(
    val id: String,
    val displayName: String,
    val fileName: String?,
    val downloadUrl: String?,
    val licenseSummary: String
) {
    LXGW_WENKAI(
        id = "wenkai",
        displayName = "霞鹜文楷",
        fileName = null,
        downloadUrl = null,
        licenseSummary = "Built-in · SIL Open Font License 1.1"
    ),
    LXGW_NEO_XIHEI(
        id = "xihei",
        displayName = "新晰黑",
        fileName = "lxgw_neo_xihei_v1_309.ttf",
        downloadUrl = "https://github.com/lxgw/LxgwNeoXiHei/releases/download/v1.309/LXGWNeoXiHei.ttf",
        licenseSummary = "On-Demand (~7.1 MB) · SIL Open Font License 1.1"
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

    val isBuiltIn: Boolean get() = downloadUrl == null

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
            ReaderFontChoice.LXGW_NEO_XIHEI,
            ReaderFontChoice.NOTO_SERIF_SC -> {
                loadedFamilies[choice]?.let { return it }
                val file = fontFile(choice)
                if (file != null && isValidFontFile(file)) {
                    val family = FontFamily(
                        Font(file = file, weight = FontWeight.Normal),
                        Font(file = file, weight = FontWeight.Medium),
                        Font(file = file, weight = FontWeight.SemiBold),
                        Font(file = file, weight = FontWeight.Bold)
                    )
                    loadedFamilies[choice] = family
                    family
                } else {
                    BuiltInWenKaiFontFamily
                }
            }
        }
    }

    suspend fun ensureDownloaded(choice: ReaderFontChoice): Result<FontFamily> = withContext(Dispatchers.IO) {
        if (isAvailable(choice)) {
            _status.update { it.copy(cachedChoices = scanCached(), errorMessage = null) }
            return@withContext Result.success(resolveFontFamily(choice))
        }
        val url = choice.downloadUrl ?: return@withContext Result.success(resolveFontFamily(choice))
        val targetFile = fontFile(choice) ?: return@withContext Result.success(BuiltInWenKaiFontFamily)
        val tempFile = File(fontsDir, "${targetFile.name}.part")

        _status.update { it.copy(downloadingChoice = choice, errorMessage = null) }
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ReedFlow/1.0 (Android; OpenSourceFontLoader)")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Font download failed with HTTP ${response.code}")
                }
                val body = response.body ?: error("Empty font response")
                FileOutputStream(tempFile).use { out ->
                    body.byteStream().copyTo(out, bufferSize = 32 * 1024)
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
