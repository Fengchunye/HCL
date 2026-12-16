package top.haicube.hcl.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import top.haicube.hcl.R

data class AccentSpec(
    val id: String,
    val name: String,
    val color: Color,
    val glow: Color,
)

val HCL_ACCENTS = listOf(
    AccentSpec("sea", "社徽蓝", Color(0xFF1557A5), Color(0xFF59C2FF)),
    AccentSpec("grass", "草绿", Color(0xFF3D7A2F), Color(0xFF86D65F)),
    AccentSpec("diamond", "钻石", Color(0xFF1F6FB2), Color(0xFF58C1F6)),
    AccentSpec("amethyst", "紫晶", Color(0xFF6A4BB5), Color(0xFFAD8FF4)),
    AccentSpec("lava", "熔岩", Color(0xFFB44A1F), Color(0xFFF59A58)),
    AccentSpec("sakura", "樱花", Color(0xFFB43A6B), Color(0xFFF18FB7)),
)

fun accentSpec(accentId: String): AccentSpec {
    return HCL_ACCENTS.firstOrNull { it.id == accentId } ?: HCL_ACCENTS.first()
}

val PixelFontFamily = FontFamily(Font(R.font.fusion_pixel, FontWeight.Normal))

data class HclExtraColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
)

val HclTypography = Typography()

private val LocalHclExtraColors = staticCompositionLocalOf {
    extrasFor(accentSpec("sea"), dark = true)
}

private fun mix(a: Color, b: Color, amount: Float): Color = lerp(a, b, amount)

private fun lightSurface(accent: AccentSpec, amount: Float): Color =
    mix(accent.color, Color.White, amount)

private fun darkSurface(accent: AccentSpec, amount: Float): Color =
    mix(accent.color, Color(0xFF0B0D10), amount)

private fun extrasFor(accent: AccentSpec, dark: Boolean): HclExtraColors {
    return if (dark) {
        HclExtraColors(
            success = Color(0xFF8EDB91),
            successContainer = Color(0xFF1B4D1D),
            onSuccessContainer = Color(0xFFBDF6B8),
            warning = Color(0xFFFFD37A),
            warningContainer = Color(0xFF5A3C00),
            onWarningContainer = Color(0xFFFFE5B0),
        )
    } else {
        HclExtraColors(
            success = Color(0xFF2E7D32),
            successContainer = Color(0xFFD7F2D3),
            onSuccessContainer = Color(0xFF0C3B0F),
            warning = Color(0xFF8A5A00),
            warningContainer = Color(0xFFFFE08A),
            onWarningContainer = Color(0xFF3A2600),
        )
    }
}

private fun lightScheme(accent: AccentSpec) = lightColorScheme(
    primary = accent.color,
    onPrimary = if (accent.color.luminance() > 0.56f) Color(0xFF00201F) else Color.White,
    primaryContainer = mix(accent.color, Color.White, 0.80f),
    onPrimaryContainer = mix(accent.color, Color.Black, 0.52f),
    inversePrimary = mix(accent.color, Color.White, 0.54f),
    secondary = Color(0xFF4C5F7A),
    onSecondary = Color.White,
    secondaryContainer = mix(accent.color, Color.White, 0.84f),
    onSecondaryContainer = mix(accent.color, Color.Black, 0.46f),
    tertiary = Color(0xFF5B5D86),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE1E1FF),
    onTertiaryContainer = Color(0xFF191A42),
    background = lightSurface(accent, 0.92f),
    onBackground = Color(0xFF101A26),
    surface = lightSurface(accent, 0.96f),
    onSurface = Color(0xFF101A26),
    surfaceVariant = lightSurface(accent, 0.84f),
    onSurfaceVariant = Color(0xFF414D5D),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF6E7989),
    outlineVariant = Color(0xFFC0CAD8),
    scrim = Color(0x6B06101E),
    inverseSurface = Color(0xFF28313E),
    inverseOnSurface = Color(0xFFECF1F9),
).copy(
    surfaceContainerLowest = lightSurface(accent, 1f),
    surfaceContainerLow = lightSurface(accent, 0.94f),
    surfaceContainer = lightSurface(accent, 0.91f),
    surfaceContainerHigh = lightSurface(accent, 0.88f),
    surfaceContainerHighest = lightSurface(accent, 0.85f),
    surfaceBright = lightSurface(accent, 0.98f),
    surfaceDim = lightSurface(accent, 0.86f),
)

private fun darkScheme(accent: AccentSpec, pureBlack: Boolean = false) = darkColorScheme(
    primary = mix(accent.color, Color.White, 0.51f),
    onPrimary = mix(accent.color, Color.Black, 0.78f),
    primaryContainer = mix(accent.color, Color.Black, 0.48f),
    onPrimaryContainer = mix(accent.color, Color.White, 0.84f),
    inversePrimary = accent.color,
    secondary = Color(0xFFB4C8E2),
    onSecondary = Color(0xFF1D2C3D),
    secondaryContainer = mix(accent.color, Color.Black, 0.34f),
    onSecondaryContainer = mix(accent.color, Color.White, 0.86f),
    tertiary = Color(0xFFC0C5F0),
    onTertiary = Color(0xFF292D4D),
    tertiaryContainer = Color(0xFF40446A),
    onTertiaryContainer = Color(0xFFDFE0FF),
    background = darkSurface(accent, 0.93f),
    onBackground = Color(0xFFDDE5F0),
    surface = darkSurface(accent, 0.91f),
    onSurface = Color(0xFFDDE5F0),
    surfaceVariant = darkSurface(accent, 0.82f),
    onSurfaceVariant = Color(0xFFB9C5D6),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF8795A8),
    outlineVariant = Color(0xFF3C4A5E),
    scrim = Color(0x99000000),
    inverseSurface = Color(0xFFDDE5F0),
    inverseOnSurface = Color(0xFF28313E),
).copy(
    surfaceContainerLowest = darkSurface(accent, 0.96f),
    surfaceContainerLow = darkSurface(accent, 0.88f),
    surfaceContainer = darkSurface(accent, 0.85f),
    surfaceContainerHigh = darkSurface(accent, 0.81f),
    surfaceContainerHighest = darkSurface(accent, 0.76f),
    surfaceBright = darkSurface(accent, 0.69f),
    surfaceDim = darkSurface(accent, 0.95f),
).let { scheme ->
    // OLED users often want the page and every card to stop emitting light.
    if (pureBlack) {
        scheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceBright = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color.Black,
            surfaceContainer = Color.Black,
            surfaceContainerHigh = Color.Black,
            surfaceContainerHighest = Color.Black,
        )
    } else {
        scheme
    }
}

@Composable
fun HclTheme(
    darkTheme: Boolean,
    accentId: String,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val accent = accentSpec(accentId)
    val scheme = if (darkTheme) darkScheme(accent, pureBlack) else lightScheme(accent)
    val extra = extrasFor(accent, darkTheme)
    CompositionLocalProvider(LocalHclExtraColors provides extra) {
        MaterialTheme(
            colorScheme = scheme,
            typography = HclTypography,
            content = content,
        )
    }
}

@Composable
fun hclExtraColors(): HclExtraColors = LocalHclExtraColors.current
