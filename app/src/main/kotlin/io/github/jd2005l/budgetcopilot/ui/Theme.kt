package io.github.jd2005l.budgetcopilot.ui

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.jd2005l.budgetcopilot.R
import io.github.jd2005l.budgetcopilot.guide.Block

/** A block of colour and what is readable on it: [on] for main text, [soft] for the quieter line. */
@Immutable
data class Paint(val fill: Color, val on: Color, val soft: Color)

/**
 * Bold blocks. Big flat blocks of colour, one per idea. Cobalt is always the money that can be
 * spent, yellow a bill, mint money coming in, and coral the one thing to press.
 */
@Immutable
data class Palette(
    val ground: Color,
    val ink: Color,
    val quiet: Color,
    val card: Color,
    val line: Color,
    val chosen: Color,
    val onChosen: Color,
    val cobalt: Paint,
    val yellow: Paint,
    val mint: Paint,
    val coral: Paint,
    val dark: Paint,
)

private val Yellow = Paint(Color(0xFFFFD84A), Color(0xFF15151F), Color(0xFF3D3210))
private val Mint = Paint(Color(0xFF9BE8C2), Color(0xFF15151F), Color(0xFF123B29))
private val Coral = Paint(Color(0xFFFF8A73), Color(0xFF2A0E09), Color(0xFF4A1B12))

val Day = Palette(
    ground = Color(0xFFF6F6F9),
    ink = Color(0xFF15151F),
    quiet = Color(0xFF4A4A5C),
    card = Color.White,
    line = Color(0xFFDDDDE6),
    chosen = Color(0xFFE6E9FF),
    onChosen = Color(0xFF2233B8),
    cobalt = Paint(Color(0xFF2B3FD9), Color.White, Color(0xFFE3E7FF)),
    yellow = Yellow,
    mint = Mint,
    coral = Coral,
    dark = Paint(Color(0xFF15151F), Color.White, Color(0xFFC9C9D6)),
)

val Night = Palette(
    ground = Color(0xFF0E0E1A),
    ink = Color(0xFFF4F4FA),
    quiet = Color(0xFFB9B9CC),
    card = Color(0xFF1C1C2E),
    line = Color(0xFF34344A),
    chosen = Color(0xFF2B3478),
    onChosen = Color(0xFFDCE1FF),
    cobalt = Paint(Color(0xFF3447E0), Color.White, Color(0xFFE3E7FF)),
    yellow = Yellow,
    mint = Mint,
    coral = Coral,
    dark = Paint(Color(0xFF29293F), Color.White, Color(0xFFC9C9D6)),
)

@OptIn(ExperimentalTextApi::class)
val Outfit = FontFamily(
    listOf(400, 500, 600, 700, 800).map {
        Font(R.font.outfit, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

object Type {
    private fun of(size: Int, line: Int, weight: Int, figures: Boolean = false) = TextStyle(
        fontFamily = Outfit,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = FontWeight(weight),
        fontFeatureSettings = if (figures) "tnum" else null,
    )

    val say = of(32, 37, 800).copy(letterSpacing = (-0.5).sp)
    val title = of(26, 31, 800).copy(letterSpacing = (-0.3).sp)
    val name = of(20, 25, 800).copy(letterSpacing = (-0.3).sp)
    val lead = of(20, 25, 600)
    val strong = of(17, 22, 700)
    val body = of(17, 24, 400)
    val button = of(18, 22, 800)
    val small = of(14, 19, 500)
    val figure = of(30, 34, 800, figures = true)
    val total = of(26, 30, 800, figures = true)
}

private val LocalPalette = staticCompositionLocalOf { Day }
private val LocalMotion = staticCompositionLocalOf { true }

object Look {
    val colors: Palette
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current

    /** False when motion is off in the app or in the phone's own settings. */
    val motion: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalMotion.current
}

@Composable
@ReadOnlyComposable
fun Block.paint(): Paint = when (this) {
    Block.COBALT -> Look.colors.cobalt
    Block.YELLOW -> Look.colors.yellow
    Block.MINT -> Look.colors.mint
    Block.CORAL -> Look.colors.coral
}

@Composable
fun BudgetTheme(motion: Boolean, night: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val palette = if (night) Night else Day
    val phoneMotion = Settings.Global.getFloat(LocalContext.current.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    val scheme = if (night) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = scheme.copy(
            primary = palette.cobalt.fill,
            onPrimary = palette.cobalt.on,
            background = palette.ground,
            onBackground = palette.ink,
            surface = palette.ground,
            onSurface = palette.ink,
            surfaceContainerLow = palette.card,
            outline = palette.quiet,
        ),
    ) {
        CompositionLocalProvider(
            LocalPalette provides palette,
            LocalMotion provides (motion && phoneMotion),
            LocalContentColor provides palette.ink,
            LocalTextStyle provides Type.body,
            content = content,
        )
    }
}
