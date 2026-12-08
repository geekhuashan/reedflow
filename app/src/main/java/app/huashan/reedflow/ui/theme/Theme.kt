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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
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

val LightMonochromePalette = ReedFlowPalette(
    isDark = false,
    directoryBg = Color(0xFFEBEBEB),
    timelineBg = Color(0xFFF6F6F6),
    readerBg = Color(0xFFFAFAFA),
    elevatedBg = Color(0xFFE4E4E7),
    selectedRowBg = Color(0xFFE6E6E9),
    inputBg = Color(0xFFE8E8EB),
    primaryInk = Color(0xFF1C1C1E),
    bodyInk = Color(0xFF28282B),
    secondaryInk = Color(0xFF6E6E73),
    mutedInk = Color(0xFF8E8E93),
    hairline = Color(0xFFDFDFE3),
    buttonBg = Color(0xFF1F1F21),
    buttonFg = Color(0xFFFAFAFA)
)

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

val BuiltInWenKaiFontFamily = FontFamily(
    Font(resId = R.font.lxgw_wenkai_screen, weight = FontWeight.Normal),
    Font(resId = R.font.lxgw_wenkai_screen, weight = FontWeight.Medium),
    Font(resId = R.font.lxgw_wenkai_screen, weight = FontWeight.SemiBold),
    Font(resId = R.font.lxgw_wenkai_screen, weight = FontWeight.Bold)
)

val LocalReedFlowPalette = staticCompositionLocalOf { LightMonochromePalette }

private fun buildUiTypography(uiSansFamily: FontFamily): Typography = Typography(
    // Page headers ("ReedFlow", "中文资讯"): SemiBold 600 — never heavy 700 on CJK sans
    headlineMedium = TextStyle(
        fontFamily = uiSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 23.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp
    ),
    // Unread timeline article titles: slender Medium 500 with airy line-height
    titleMedium = TextStyle(
        fontFamily = uiSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.2.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = BuiltInWenKaiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 17.5.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.3.sp
    ),
    // Timeline excerpts & feed list labels
    bodyMedium = TextStyle(
        fontFamily = uiSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = uiSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    // Uppercase tracked date headers ("SATURDAY, SEPTEMBER 19, 2026")
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.7.sp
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
