package sk.riviatech.tuner.ui

import android.app.UiModeManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.max
import sk.riviatech.tuner.core.TuneState

/** Same values as `Palette` in Theme.swift. */
@Immutable
internal class Palette(
    val isDark: Boolean,
    val body: Color,
    val panel: Color,
    val ink: Color,
    val grey: Color,
    val border: Color,
    val hairline: Color,
    val secondaryText: Color,
    val mutedText: Color,
    val idleLetter: Color,
    val switchOff: Color,
    val flatMark: Color,
    val sharpMark: Color,
    val inTuneMark: Color,
    val flatText: Color,
    val sharpText: Color,
    val inTuneText: Color,
    private val flatTint: Color,
    private val sharpTint: Color,
    private val inTuneTint: Color
) {
    fun screenTint(state: TuneState) = when (state) {
        TuneState.IDLE -> body
        TuneState.FLAT -> flatTint
        TuneState.SHARP -> sharpTint
        TuneState.IN_TUNE -> inTuneTint
    }

    fun mark(state: TuneState) = when (state) {
        TuneState.IDLE -> grey
        TuneState.FLAT -> flatMark
        TuneState.SHARP -> sharpMark
        TuneState.IN_TUNE -> inTuneMark
    }

    fun text(state: TuneState) = when (state) {
        TuneState.IDLE -> mutedText
        TuneState.FLAT -> flatText
        TuneState.SHARP -> sharpText
        TuneState.IN_TUNE -> inTuneText
    }

    companion object {
        val light = Palette(
            isDark = false,
            body = Color(0xFFE8E8E3),
            panel = Color(0xFFF4F4F0),
            ink = Color(0xFF1D1D1B),
            grey = Color(0xFF9A9A94),
            border = Color(0xFFC9C9C2),
            hairline = Color(0xFFE2E2DC),
            secondaryText = Color(0xFF4A4A45),
            mutedText = Color(0xFF5E5E58),
            idleLetter = Color(0xFFB4B4AD),
            switchOff = Color(0xFFD6D6CF),
            flatMark = Color(0xFF2F6FED),
            sharpMark = Color(0xFFFF5A00),
            inTuneMark = Color(0xFF2E9E4F),
            flatText = Color(0xFF1F55C4),
            sharpText = Color(0xFFA93A00),
            inTuneText = Color(0xFF1E7A3A),
            flatTint = Color(0xFFE4E9F2),
            sharpTint = Color(0xFFF3E7DF),
            inTuneTint = Color(0xFFE2EEE4)
        )
        val dark = Palette(
            isDark = true,
            body = Color(0xFF151514),
            panel = Color(0xFF222220),
            ink = Color(0xFFECECE6),
            grey = Color(0xFF76766F),
            border = Color(0xFF3C3C38),
            hairline = Color(0xFF2C2C29),
            secondaryText = Color(0xFFBEBEB7),
            mutedText = Color(0xFF9E9E97),
            idleLetter = Color(0xFF4C4C47),
            switchOff = Color(0xFF3C3C38),
            flatMark = Color(0xFF5B8EF6),
            sharpMark = Color(0xFFFF7A33),
            inTuneMark = Color(0xFF3FBF66),
            flatText = Color(0xFF93B3F9),
            sharpText = Color(0xFFFF9E66),
            inTuneText = Color(0xFF72D692),
            flatTint = Color(0xFF131A27),
            sharpTint = Color(0xFF251912),
            inTuneTint = Color(0xFF122019)
        )
    }
}

internal object Typeface {
    private val interTight = FontFamily(
        Font(R.font.inter_tight_medium, FontWeight.Medium),
        Font(R.font.inter_tight_semibold, FontWeight.SemiBold),
        Font(R.font.inter_tight_bold, FontWeight.Bold)
    )
    private val plexMono = FontFamily(
        Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
        Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
        Font(R.font.ibm_plex_mono_semibold, FontWeight.SemiBold)
    )

    fun ui(size: Int, weight: FontWeight = FontWeight.Medium) =
        TextStyle(fontFamily = interTight, fontSize = size.sp, fontWeight = weight)

    fun mono(size: Int, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = plexMono, fontSize = size.sp, fontWeight = weight)
}

private val LocalPalette = staticCompositionLocalOf { Palette.light }

internal val palette: Palette
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current

@Composable
internal fun TunerTheme(appearance: Appearance = Appearance.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (appearance) {
        Appearance.SYSTEM -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
    val palette = if (dark) Palette.dark else Palette.light
    // Only what Material components draw by themselves: ripples, menus, cursors.
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = palette.sharpMark,
        onSurface = palette.ink,
        onSurfaceVariant = palette.mutedText,
        surface = palette.panel,
        surfaceContainer = palette.panel,
        surfaceContainerLow = palette.panel
    )
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colors, content = content)
    }
}

/** For controls of a fixed height: the text still grows, but only as far as it fits. */
@Composable
internal fun LimitedFontScale(max: Float = 1.15f, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val limited = if (density.fontScale <= max) density else Density(density.density, max)
    CompositionLocalProvider(LocalDensity provides limited, content = content)
}

/** The system "Contrast" setting (Android 14+) at medium or high. */
@Composable
internal fun prefersHighContrast(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
    val context = LocalContext.current
    return remember(context) { context.getSystemService(UiModeManager::class.java).contrast >= 0.5f }
}

/** Safe area with equal sides: a camera cutout on one side must not push the dial off centre. */
@Composable
internal fun Modifier.centredSafeArea(): Modifier {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing
    val side = with(density) { max(insets.getLeft(this, direction), insets.getRight(this, direction)).toDp() }
    return windowInsetsPadding(insets.only(WindowInsetsSides.Vertical)).padding(horizontal = side)
}

/** Mono caps label for section headers and footers ("PRESETS", "NO ADS · …"). */
@Composable
internal fun CapsLabel(text: String, modifier: Modifier = Modifier, size: Int = 10) {
    Text(
        text,
        modifier,
        color = palette.mutedText,
        style = Typeface.mono(size, FontWeight.Medium).copy(letterSpacing = 0.14.em, textAlign = TextAlign.Center)
    )
}

/** "Remove animations" is on. Compose skips its own animations then; endless ones have to ask. */
@Composable
internal fun prefersReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
