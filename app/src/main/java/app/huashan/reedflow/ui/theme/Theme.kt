package app.huashan.reedflow.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.huashan.reedflow.R

enum class AppearanceMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    MATTE_DARK("Dark"),
    PURE_OLED("Pure OLED")
}

@Immutable
data class ReedFlowPalette(
    val isDark: Boolean,
    val directoryBg: Color,
    val timelineBg: Color,
    val readerBg: Color,
    val elevatedBg: Color,
    val selectedRowBg: Color,
    val inputBg: Color,
    val primaryInk: Color,
    val bodyInk: Color,
    val secondaryInk: Color,
    val mutedInk: Color,
    val hairline: Color,
    val buttonBg: Color,
    val buttonFg: Color
)

/**
 * Sampled directly from iOS Reeder 5 mobile light theme:
 * - Main paper surface (Subscriptions / Timeline / Reader): #F7F6F4
 * - Modal Settings sheet surface: #EDECEA
 * - Capsule pill & sync button fill: #E9E8E6
 * - Selected feed row fill: #DEDDDB
 * - Primary & body charcoal ink: #484847 (soothing low-glare charcoal, never harsh pitch black)
 * - Control / icon graphite ink: #6D6C6B
 * - Secondary / metadata / count ink: #92918F
 */
val LightMonochromePalette = ReedFlowPalette(
    isDark = false,
    directoryBg = Color(0xFFF7F6F4),
    timelineBg = Color(0xFFF7F6F4),
    readerBg = Color(0xFFF7F6F4),
    elevatedBg = Color(0xFFE9E8E6),
    selectedRowBg = Color(0xFFDEDDDB),
    inputBg = Color(0xFFE4E3E0),
    primaryInk = Color(0xFF484847),
    bodyInk = Color(0xFF494948),
    secondaryInk = Color(0xFF6D6C6B),
    mutedInk = Color(0xFF92918F),
    hairline = Color(0xFFE5E4E1),
    buttonBg = Color(0xFF484847),
    buttonFg = Color(0xFFF7F6F4)
)

// Note: directoryBg is #F7F6F4 for main screens; Settings sheet uses sheetBg (#EDECEA in light)
val ReedFlowPalette.sheetBg: Color
    get() = if (isDark) elevatedBg else Color(0xFFEDECEA)

val MatteDarkMonochromePalette = ReedFlowPalette(
    isDark = true,
    directoryBg = Color(0xFF131315),
    timelineBg = Color(0xFF161618),
    readerBg = Color(0xFF121214),
    elevatedBg = Color(0xFF26262A),
    selectedRowBg = Color(0xFF222226),
    inputBg = Color(0xFF202024),
    primaryInk = Color(0xFFECECEF),
    bodyInk = Color(0xFFDCDCE0),
    secondaryInk = Color(0xFF98989F),
    mutedInk = Color(0xFF787880),
    hairline = Color(0xFF26262A),
    buttonBg = Color(0xFFE6E6EA),
    buttonFg = Color(0xFF141416)
)

val PureOledMonochromePalette = ReedFlowPalette(
    isDark = true,
    directoryBg = Color(0xFF000000),
    timelineBg = Color(0xFF000000),
    readerBg = Color(0xFF000000),
    elevatedBg = Color(0xFF1C1C20),
    selectedRowBg = Color(0xFF151518),
    inputBg = Color(0xFF151518),
    primaryInk = Color(0xFFF2F2F7),
    bodyInk = Color(0xFFE2E2E7),
    secondaryInk = Color(0xFF98989F),
    mutedInk = Color(0xFF707078),
    hairline = Color(0xFF1E1E22),
    buttonBg = Color(0xFFECECEF),
    buttonFg = Color(0xFF000000)
)

@OptIn(ExperimentalTextApi::class)
val BuiltInSourceHanSansFontFamily = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Bold).map { weight ->
        Font(
            resId = R.font.source_han_sans_cn,
            weight = weight,
            variationSettings = FontVariation.Settings(weight, FontStyle.Normal)
        )
    }
)

val LocalReedFlowPalette = staticCompositionLocalOf { LightMonochromePalette }

private fun buildUiTypography(uiSansFamily: FontFamily): Typography = Typography(
    // Large iOS Reeder headers ("Reader", "Settings", "AI · 前沿")
    headlineMedium = TextStyle(
        fontFamily = uiSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp
    ),
    // Directory smart views ("Unread"), "Folders" heading & Folder rows ("AI · 前沿")
    titleLarge = TextStyle(
        fontFamily = uiSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    // Timeline article titles (iOS Reeder proportioned 18sp clean reading weight)
    titleMedium = TextStyle(
        fontFamily = uiSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = BuiltInSourceHanSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 20.5.sp,
        lineHeight = 35.sp,
        letterSpacing = 0.2.sp
    ),
    // Feed child titles, settings menu items & single-line timeline summaries
    bodyMedium = TextStyle(
        fontFamily = uiSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 23.sp
    ),
    // Single-line timeline excerpt ("This is a video recording of a post I wrote...")
    bodySmall = TextStyle(
        fontFamily = uiSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 21.sp
    ),
    // Subtitles, feed source ("DWARKESH.COM") & timestamps ("04:36")
    labelMedium = TextStyle(
        fontFamily = uiSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    // Date headers ("TUESDAY, SEPTEMBER 1, 2026") & capsule label ("UNREAD")
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.45.sp
    )
)

@Composable
fun ReedFlowTheme(
    appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    uiFontFamily: FontFamily = FontFamily.SansSerif,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val palette = when (appearanceMode) {
        AppearanceMode.SYSTEM -> if (systemDark) MatteDarkMonochromePalette else LightMonochromePalette
        AppearanceMode.LIGHT -> LightMonochromePalette
        AppearanceMode.MATTE_DARK -> MatteDarkMonochromePalette
        AppearanceMode.PURE_OLED -> PureOledMonochromePalette
    }

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.primaryInk,
            onPrimary = palette.buttonFg,
            primaryContainer = palette.elevatedBg,
            onPrimaryContainer = palette.primaryInk,
            secondary = palette.secondaryInk,
            onSecondary = palette.timelineBg,
            background = palette.timelineBg,
            onBackground = palette.primaryInk,
            surface = palette.directoryBg,
            onSurface = palette.primaryInk,
            surfaceVariant = palette.elevatedBg,
            onSurfaceVariant = palette.secondaryInk,
            outline = palette.hairline
        )
    } else {
        lightColorScheme(
            primary = palette.primaryInk,
            onPrimary = palette.buttonFg,
            primaryContainer = palette.elevatedBg,
            onPrimaryContainer = palette.primaryInk,
            secondary = palette.secondaryInk,
            onSecondary = palette.readerBg,
            background = palette.timelineBg,
            onBackground = palette.primaryInk,
            surface = palette.directoryBg,
            onSurface = palette.primaryInk,
            surfaceVariant = palette.elevatedBg,
            onSurfaceVariant = palette.secondaryInk,
            outline = palette.hairline
        )
    }

    CompositionLocalProvider(LocalReedFlowPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildUiTypography(uiFontFamily),
            content = content
        )
    }
}
