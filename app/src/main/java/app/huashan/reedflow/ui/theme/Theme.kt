package app.huashan.reedflow.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val PaperLightColors = lightColorScheme(
    primary = Color(0xFFC85A32),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF2E6D8),
    onPrimaryContainer = Color(0xFF2B2118),
    secondary = Color(0xFF6D655B),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFFAF6EE),
    onBackground = Color(0xFF1E1C19),
    surface = Color(0xFFF4EFE4),
    onSurface = Color(0xFF1E1C19),
    surfaceVariant = Color(0xFFEBE4D6),
    onSurfaceVariant = Color(0xFF665E54),
    outline = Color(0xFFD9D0C1)
)

private val InkDarkColors = darkColorScheme(
    primary = Color(0xFFE27D57),
    onPrimary = Color(0xFF24130C),
    primaryContainer = Color(0xFF382921),
    onPrimaryContainer = Color(0xFFF6E7DC),
    secondary = Color(0xFFA9A094),
    onSecondary = Color(0xFF1C1A17),
    background = Color(0xFF141311),
    onBackground = Color(0xFFECE6DC),
    surface = Color(0xFF1D1B18),
    onSurface = Color(0xFFECE6DC),
    surfaceVariant = Color(0xFF292622),
    onSurfaceVariant = Color(0xFFA79E92),
    outline = Color(0xFF3A352F)
)

private val EditorialTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 28.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    )
)

@Composable
fun ReedFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) InkDarkColors else PaperLightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = EditorialTypography,
        content = content
    )
}
