package app.huashan.reedflow.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.huashan.reedflow.model.ReaderPreferences
import app.huashan.reedflow.ui.components.MonochromeChevronDownGlyph
import app.huashan.reedflow.ui.theme.FontDownloadStatus
import app.huashan.reedflow.ui.theme.ImportedReaderFont
import app.huashan.reedflow.ui.theme.LocalReedFlowPalette
import app.huashan.reedflow.ui.theme.ReaderFontChoice
import app.huashan.reedflow.ui.theme.ReaderFontScript

/** Looks up a font's own typeface (null when it is not on the device) so the picker can draw names in it. */
class ReaderFontPreviews(
    val catalog: (ReaderFontChoice) -> FontFamily?,
    val imported: (String) -> FontFamily?
)

val LocalReaderFontPreviews = staticCompositionLocalOf { ReaderFontPreviews({ null }, { null }) }

private val SIZE_IN_SUMMARY = Regex("""~[\d.]+ ?MB""")

private class FontMenuEntry(
    val key: String,
    val name: String,
    val detail: String?,
    val family: FontFamily?,
    val selected: Boolean,
    val removable: ImportedReaderFont? = null,
    val onPick: () -> Unit
)

/**
 * "Font   得到今楷 ⌄": a row that opens a menu of fonts. Every name is drawn in its own typeface
 * (once the font is on the device), the one in use is highlighted and ticked, and fonts that still
 * need downloading say so with their size.
 */
@Composable
internal fun ReaderFontPicker(
    script: ReaderFontScript,
    label: String,
    preferences: ReaderPreferences,
    fontStatus: FontDownloadStatus,
    onSelectFont: (ReaderFontChoice) -> Unit,
    onSelectImportedFont: (ReaderFontScript, String?) -> Unit,
    onImportFont: () -> Unit,
    menuColor: Color,
    onRemoveImportedFont: ((String) -> Unit)? = null
) {
    val palette = LocalReedFlowPalette.current
    val previews = LocalReaderFontPreviews.current
    var expanded by remember { mutableStateOf(false) }
    var fontToRemove by remember { mutableStateOf<ImportedReaderFont?>(null) }

    val importedId = if (script == ReaderFontScript.CHINESE) {
        preferences.readerImportedCjkFontId
    } else {
        preferences.readerImportedLatinFontId
    }
    val catalogChoice = if (script == ReaderFontScript.CHINESE) preferences.readerFontChoice else preferences.readerLatinFontChoice

    val entries = remember(script, fontStatus, importedId, catalogChoice, onRemoveImportedFont != null) {
        buildList {
            if (script == ReaderFontScript.LATIN) {
                add(
                    FontMenuEntry(
                        key = "same",
                        name = "Same as Font",
                        detail = "English uses the main font",
                        family = null,
                        selected = importedId == null && catalogChoice == null,
                        onPick = { onSelectImportedFont(ReaderFontScript.LATIN, null) }
                    )
                )
            }
            val choices = if (script == ReaderFontScript.CHINESE) ReaderFontChoice.chineseChoices else ReaderFontChoice.latinChoices
            choices.forEach { choice ->
                val cached = choice in fontStatus.cachedChoices
                val detail = when {
                    fontStatus.downloadingChoice == choice -> "Downloading…"
                    choice == ReaderFontChoice.default -> "Default"
                    choice == ReaderFontChoice.SYSTEM_SANS -> "Android system font"
                    choice.officialDownloadPage != null -> "Get it from the official site ↗"
                    !cached -> "Download" + (SIZE_IN_SUMMARY.find(choice.licenseSummary)?.value?.let { " · $it" } ?: "")
                    else -> null
                }
                add(
                    FontMenuEntry(
                        key = choice.id,
                        name = choice.displayName,
                        detail = detail,
                        family = if (cached) previews.catalog(choice) else null,
                        selected = importedId == null && catalogChoice == choice,
                        onPick = { onSelectFont(choice) }
                    )
                )
            }
            fontStatus.importedFonts.forEach { font ->
                add(
                    FontMenuEntry(
                        key = "imported-${font.id}",
                        name = font.displayName,
                        detail = "Imported on this device",
                        family = previews.imported(font.id),
                        selected = importedId == font.id,
                        removable = font.takeIf { onRemoveImportedFont != null },
                        onPick = { onSelectImportedFont(script, font.id) }
                    )
                )
            }
        }
    }
    val current = entries.firstOrNull { it.selected } ?: entries.first()
    val downloading = fontStatus.downloadingChoice?.script == script

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 16.sp, color = palette.primaryInk)
            Spacer(modifier = Modifier.width(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (downloading) "${current.name} …" else current.name,
                    fontSize = 16.sp,
                    fontFamily = current.family,
                    color = palette.mutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 210.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                MonochromeChevronDownGlyph(tint = palette.mutedInk, size = 13.dp)
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = menuColor,
            modifier = Modifier.widthIn(min = 260.dp)
        ) {
            entries.forEach { entry ->
                DropdownMenuItem(
                    modifier = Modifier.background(if (entry.selected) palette.selectedRowBg else Color.Transparent),
                    text = {
                        Column {
                            Text(
                                text = entry.name,
                                fontSize = 18.sp,
                                fontFamily = entry.family,
                                color = palette.primaryInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            entry.detail?.let { Text(it, fontSize = 12.5.sp, color = palette.mutedInk) }
                        }
                    },
                    trailingIcon = when {
                        entry.selected -> {
                            { Text("✓", fontSize = 16.sp, color = palette.secondaryInk) }
                        }
                        entry.removable != null -> {
                            {
                                Text(
                                    text = "Remove",
                                    fontSize = 13.sp,
                                    color = palette.mutedInk,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            expanded = false
                                            fontToRemove = entry.removable
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                        else -> null
                    },
                    onClick = {
                        expanded = false
                        entry.onPick()
                    }
                )
            }
            if (script == ReaderFontScript.CHINESE) {
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = if (fontStatus.isImporting) "Importing…" else "Import font file…",
                                fontSize = 16.sp,
                                color = palette.primaryInk
                            )
                            Text("TTF, OTF or TTC · stays on this device", fontSize = 12.5.sp, color = palette.mutedInk)
                        }
                    },
                    enabled = !fontStatus.isImporting,
                    onClick = {
                        expanded = false
                        onImportFont()
                    }
                )
            }
        }
    }

    fontToRemove?.let { font ->
        AlertDialog(
            onDismissRequest = { fontToRemove = null },
            title = { Text("Remove ${font.displayName}?") },
            text = { Text("This removes the copy imported into ReedFlow.") },
            confirmButton = {
                TextButton(onClick = {
                    fontToRemove = null
                    onRemoveImportedFont?.invoke(font.id)
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { fontToRemove = null }) { Text("Cancel") }
            }
        )
    }
}

/** Body text style as a row of toggle buttons: filled means on, outlined means off. */
@Composable
internal fun ReaderBodyStyleControls(
    preferences: ReaderPreferences,
    onUpdatePreference: ((ReaderPreferences) -> ReaderPreferences) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Body style", fontSize = 16.sp, color = LocalReedFlowPalette.current.primaryInk)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StyleToggle(
                letter = "B",
                description = "Bold",
                on = preferences.readerBodyBold,
                fontWeight = FontWeight.Bold
            ) { bold -> onUpdatePreference { it.copy(readerBodyBold = bold) } }
            StyleToggle(
                letter = "I",
                description = "Italic",
                on = preferences.readerBodyItalic,
                fontStyle = FontStyle.Italic
            ) { italic -> onUpdatePreference { it.copy(readerBodyItalic = italic) } }
        }
    }
}

@Composable
private fun StyleToggle(
    letter: String,
    description: String,
    on: Boolean,
    fontWeight: FontWeight = FontWeight.Normal,
    fontStyle: FontStyle = FontStyle.Normal,
    onChange: (Boolean) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = Modifier
            .size(width = 46.dp, height = 36.dp)
            .clip(shape)
            .background(if (on) palette.buttonBg else Color.Transparent)
            .border(1.dp, if (on) palette.buttonBg else palette.hairline, shape)
            .toggleable(value = on, role = Role.Checkbox, onValueChange = onChange)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter,
            fontSize = 18.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            color = if (on) palette.buttonFg else palette.primaryInk
        )
    }
}

/** Bold for article titles (shared with the in-article panel) and for titles in the article list. */
@Composable
internal fun ReaderTitleStyleControls(
    preferences: ReaderPreferences,
    onUpdatePreference: ((ReaderPreferences) -> ReaderPreferences) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    listOf(
        Triple("Article title", preferences.readerTitleBold) { on: Boolean ->
            onUpdatePreference { it.copy(readerTitleBold = on) }
        },
        Triple("List titles", preferences.listTitleBold) { on: Boolean ->
            onUpdatePreference { it.copy(listTitleBold = on) }
        }
    ).forEach { (label, on, onChange) ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 16.sp, color = palette.primaryInk)
            StyleToggle(letter = "B", description = "$label bold", on = on, fontWeight = FontWeight.Bold, onChange = onChange)
        }
    }
}

/** Sample title and text in the current font, size and styles, so a change is visible right away. */
@Composable
internal fun ReaderFontSample(fontFamily: FontFamily, preferences: ReaderPreferences, background: Color) {
    val palette = LocalReedFlowPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = "兰亭集序 · The Orchard Letters",
            style = TextStyle(
                fontFamily = if (preferences.useSystemFontForTitle) FontFamily.SansSerif else fontFamily,
                fontWeight = if (preferences.readerTitleBold) FontWeight.Bold else FontWeight.Normal,
                fontSynthesis = FontSynthesis.All,
                fontSize = (preferences.readerFontSizeSp * 1.25f).sp,
                lineHeight = (preferences.readerFontSizeSp * 1.6f).sp,
                color = palette.primaryInk
            )
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "永和九年，岁在癸丑。The quick brown fox jumps over 1,234 lazy dogs.",
            style = TextStyle(
                fontFamily = fontFamily,
                fontWeight = if (preferences.readerBodyBold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (preferences.readerBodyItalic) FontStyle.Italic else FontStyle.Normal,
                fontSynthesis = FontSynthesis.All,
                fontSize = preferences.readerFontSizeSp.sp,
                lineHeight = (preferences.readerFontSizeSp * preferences.readerLineSpacing).sp,
                color = palette.primaryInk
            )
        )
    }
}
