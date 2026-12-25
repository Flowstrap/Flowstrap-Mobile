package com.flowstrap.mobile.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.flowstrap.mobile.domain.model.ContrastPreference
import com.flowstrap.mobile.domain.model.DarkModePreference
import com.flowstrap.mobile.domain.model.MonetPaletteStyle
import com.flowstrap.mobile.domain.model.ThemeConfig
import com.flowstrap.mobile.domain.model.ThemeSeedMode
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme

/**
 * Returns true when Android 12+ (API 31) system Monet dynamic color extraction is available.
 */
fun isWallpaperDynamicColorSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@RequiresApi(Build.VERSION_CODES.S)
private fun readSystemMonetSeed(context: Context): Color? = runCatching {
    Color(ContextCompat.getColor(context, android.R.color.system_accent1_500))
}.getOrNull()

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}

private fun MonetPaletteStyle.toMaterialKolorStyle(): PaletteStyle = when (this) {
    MonetPaletteStyle.EXPRESSIVE -> PaletteStyle.Expressive
    MonetPaletteStyle.TONAL_SPOT -> PaletteStyle.TonalSpot
    MonetPaletteStyle.VIBRANT -> PaletteStyle.Vibrant
    MonetPaletteStyle.MONOCHROME -> PaletteStyle.Monochrome
}

/**
 * Gently infuses dark surface containers with primary/secondary chroma (4–8%)
 * for a cohesive, low-glare Monet look inspired by Flowstrap Desktop.
 */
private fun ColorScheme.withFlowstrapDarkSurfaceTint(): ColorScheme {
    val accentMid = lerp(primary, secondary, 0.35f)
    val accentHigh = lerp(primary, secondary, 0.48f)
    return copy(
        background = lerp(background, primary, 0.025f),
        surface = lerp(surface, primary, 0.025f),
        surfaceContainerLowest = lerp(surfaceContainerLowest, primary, 0.03f),
        surfaceContainerLow = lerp(surfaceContainerLow, primary, 0.045f),
        surfaceContainer = lerp(surfaceContainer, accentMid, 0.06f),
        surfaceContainerHigh = lerp(surfaceContainerHigh, accentHigh, 0.072f),
        surfaceContainerHighest = lerp(surfaceContainerHighest, secondary, 0.08f)
    )
}

private val FlowstrapTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.25).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.15).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.05.sp
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.15.sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.2.sp
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.25.sp
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.35.sp
    )
)

val LocalFlowstrapExpressiveMotion = staticCompositionLocalOf { true }

private val FlowstrapExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun FlowstrapTheme(
    themeConfig: ThemeConfig,
    timeSeedHex: String,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    // Observe Configuration so system wallpaper / ColorOS Monet theme updates recompose immediately.
    val configuration = LocalConfiguration.current
    val isDark = when (themeConfig.darkMode) {
        DarkModePreference.DARK -> true
        DarkModePreference.LIGHT -> false
        DarkModePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val activity = remember(context) { context.findComponentActivity() }
    DisposableEffect(activity, isDark) {
        activity?.enableEdgeToEdge(
            statusBarStyle = if (isDark) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            },
            navigationBarStyle = if (isDark) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            }
        )
        onDispose {}
    }

    val useSystemMonet =
        themeConfig.seedMode == ThemeSeedMode.WALLPAPER && isWallpaperDynamicColorSupported()

    val systemMonetSeed = remember(context, configuration, useSystemMonet) {
        if (useSystemMonet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            readSystemMonetSeed(context)
        } else {
            null
        }
    }

    val fallbackSeedHex = when (themeConfig.seedMode) {
        ThemeSeedMode.FIXED -> themeConfig.fixedSeedHex
        ThemeSeedMode.TIME, ThemeSeedMode.WALLPAPER -> timeSeedHex
    }
    val seedColor = remember(systemMonetSeed, fallbackSeedHex) {
        systemMonetSeed ?: parseHexColor(fallbackSeedHex)
    }

    val kolorScheme = rememberDynamicColorScheme(
        seedColor = seedColor,
        isDark = isDark,
        style = themeConfig.paletteStyle.toMaterialKolorStyle(),
        contrastLevel = themeConfig.contrast.contrastLevel,
        specVersion = ColorSpec.SpecVersion.SPEC_2025
    )

    // In Tonal Spot + Standard contrast, honor the OS Monet tonal tables directly;
    // for Expressive / Vibrant / Monochrome or elevated contrast, derive from the
    // live OS Monet seed (system_accent1_500) so system color and M3E style stay unified.
    val useVerbatimSystemScheme = useSystemMonet &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        themeConfig.paletteStyle == MonetPaletteStyle.TONAL_SPOT &&
        themeConfig.contrast == ContrastPreference.STANDARD

    val baseScheme = if (useVerbatimSystemScheme && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        remember(context, configuration, isDark) {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
    } else {
        kolorScheme
    }

    val finalColorScheme = remember(baseScheme, isDark) {
        if (isDark) baseScheme.withFlowstrapDarkSurfaceTint() else baseScheme
    }

    CompositionLocalProvider(LocalFlowstrapExpressiveMotion provides themeConfig.expressiveMotion) {
        MaterialTheme(
            colorScheme = finalColorScheme,
            shapes = FlowstrapExpressiveShapes,
            typography = FlowstrapTypography,
            content = content
        )
    }
}
