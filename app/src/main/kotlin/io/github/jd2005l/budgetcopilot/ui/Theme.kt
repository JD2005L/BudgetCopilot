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
import io.github.jd2005l.budgetcopilot.App
import io.github.jd2005l.budgetcopilot.R
import io.github.jd2005l.budgetcopilot.guide.Block

/** A block of colour and what is readable on it: [on] for main text, [soft] for the quieter line. */
@Immutable
data class Paint(val fill: Color, val on: Color, val soft: Color)

/**
 * Bold blocks. Big flat blocks of colour, one per idea. [main] is always the money that can be
 * spent, [bill] a bill, [income] money coming in, and [press] the one thing to press. The colours
 * themselves come from the chosen [Colours].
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
    val main: Paint,
    val bill: Paint,
    val income: Paint,
    val press: Paint,
    val dark: Paint,
)

private fun paint(fill: Long, on: Long, soft: Long) = Paint(Color(fill), Color(on), Color(soft))

/** One set to choose from. Every pair of text and block is checked for contrast in ColoursTest. */
@Immutable
enum class Colours(val label: String, val day: Palette, val night: Palette, val about: String, val opening: Int) {
    BOLD(
        "Bold", "Cobalt, yellow, mint and coral", R.style.Opening_Bold,
        main = paint(0xFF2B3FD9, 0xFFFFFFFF, 0xFFE3E7FF), mainNight = 0xFF3447E0,
        bill = paint(0xFFFFD84A, 0xFF15151F, 0xFF3D3210),
        income = paint(0xFF9BE8C2, 0xFF15151F, 0xFF123B29),
        press = paint(0xFFFF8A73, 0xFF2A0E09, 0xFF4A1B12),
        light = Ground(0xFFF6F6F9, 0xFF15151F, 0xFF4A4A5C, 0xFFDDDDE6, 0xFFE6E9FF, 0xFF2233B8),
        deep = Ground(0xFF0E0E1A, 0xFFF4F4FA, 0xFFB9B9CC, 0xFF34344A, 0xFF2B3478, 0xFFDCE1FF, 0xFF1C1C2E, 0xFF29293F),
    ),
    PEONY(
        "Peony", "Raspberry, peach, lilac and candy pink", R.style.Opening_Peony,
        main = paint(0xFFB3246B, 0xFFFFFFFF, 0xFFFFE3EF), mainNight = 0xFFB3246B,
        bill = paint(0xFFFFD2BD, 0xFF33121F, 0xFF5A2A2A),
        income = paint(0xFFDCCBFA, 0xFF2A1438, 0xFF46305C),
        press = paint(0xFFFF9FC0, 0xFF3A0A20, 0xFF5A1735),
        light = Ground(0xFFFFF5F8, 0xFF2E1020, 0xFF6B4557, 0xFFF1D9E3, 0xFFFFDFEB, 0xFF9A1B59),
        deep = Ground(0xFF1A0D14, 0xFFFCF1F6, 0xFFD6B5C5, 0xFF4B2F3D, 0xFF6B2347, 0xFFFFDCEA, 0xFF2B1822, 0xFF3D2230),
    ),
    BLOSSOM(
        "Blossom", "Soft pink, cream, sage and rose", R.style.Opening_Blossom,
        main = paint(0xFFFFC2D6, 0xFF3B0A21, 0xFF5E2540), mainNight = 0xFFF5AFC7,
        bill = paint(0xFFFFE9BF, 0xFF33230A, 0xFF574014),
        income = paint(0xFFCFE8D2, 0xFF13291A, 0xFF2B4A34),
        press = paint(0xFFA83A66, 0xFFFFFFFF, 0xFFFFE4EE),
        light = Ground(0xFFFFFAFB, 0xFF3A1626, 0xFF70495A, 0xFFF3DFE6, 0xFFFFE6EE, 0xFF9B2C5A),
        deep = Ground(0xFF1D1217, 0xFFFDF2F6, 0xFFDABAC7, 0xFF4F3641, 0xFF6A3049, 0xFFFFDDE8, 0xFF2E1E26, 0xFF402B35),
    ),
    LAVENDER(
        "Lavender", "Violet, rose, mint and butter", R.style.Opening_Lavender,
        main = paint(0xFF5A3FA6, 0xFFFFFFFF, 0xFFEBE3FF), mainNight = 0xFF6448B3,
        bill = paint(0xFFFFCBDD, 0xFF35101F, 0xFF5B2A3D),
        income = paint(0xFFBDEBD3, 0xFF0F2B1E, 0xFF1F4735),
        press = paint(0xFFFFDC7C, 0xFF2E2205, 0xFF4E3C0C),
        light = Ground(0xFFF9F7FE, 0xFF21173A, 0xFF564C70, 0xFFE2DCF1, 0xFFE9E1FF, 0xFF4B3391),
        deep = Ground(0xFF130F1F, 0xFFF6F2FF, 0xFFC4BADB, 0xFF3D3456, 0xFF43317A, 0xFFE8DFFF, 0xFF211A33, 0xFF312847),
    ),
    SUNSET(
        "Sunset", "Plum, gold, peach and coral", R.style.Opening_Sunset,
        main = paint(0xFF7A2453, 0xFFFFFFFF, 0xFFFFE2EC), mainNight = 0xFF872B5D,
        bill = paint(0xFFFFCE63, 0xFF2B1D05, 0xFF4B360B),
        income = paint(0xFFFFD9C2, 0xFF321709, 0xFF56301C),
        press = paint(0xFFFF8E6E, 0xFF30100A, 0xFF501E13),
        light = Ground(0xFFFFF8F3, 0xFF2D1521, 0xFF664A53, 0xFFF0DFD8, 0xFFFFE3DC, 0xFF7A2453),
        deep = Ground(0xFF1A0E13, 0xFFFDF3EF, 0xFFD6BAB8, 0xFF4A313A, 0xFF602544, 0xFFFFE0E0, 0xFF2A1A21, 0xFF3C2730),
    ),
    LAGOON(
        "Lagoon", "Deep teal, sand, aqua and apricot", R.style.Opening_Lagoon,
        main = paint(0xFF0B6470, 0xFFFFFFFF, 0xFFD5F3F5), mainNight = 0xFF0F6D7A,
        bill = paint(0xFFF6DF9E, 0xFF1D2422, 0xFF4A3D14),
        income = paint(0xFFA6E6E1, 0xFF0C2B2D, 0xFF134145),
        press = paint(0xFFFFAE85, 0xFF33160A, 0xFF52260F),
        light = Ground(0xFFF2F8F8, 0xFF0F2326, 0xFF3F5A5E, 0xFFD3E2E3, 0xFFD3EFF1, 0xFF0A5560),
        deep = Ground(0xFF091719, 0xFFEEF8F8, 0xFFA9C4C7, 0xFF2A4347, 0xFF134E57, 0xFFD2F3F6, 0xFF14272A, 0xFF1F383C),
    ),
    ORCHARD(
        "Orchard", "Leaf green, honey, sage and apple", R.style.Opening_Orchard,
        main = paint(0xFF22633B, 0xFFFFFFFF, 0xFFDDF3E2), mainNight = 0xFF276F43,
        bill = paint(0xFFFFCB5C, 0xFF22200F, 0xFF483708),
        income = paint(0xFFC6E3A9, 0xFF1A2A12, 0xFF2D4620),
        press = paint(0xFFFF9488, 0xFF330D0A, 0xFF531A14),
        light = Ground(0xFFF5F8F2, 0xFF16231A, 0xFF48594C, 0xFFDAE3D7, 0xFFDDF0DF, 0xFF1C5431),
        deep = Ground(0xFF0D1610, 0xFFF1F8F1, 0xFFB2C6B5, 0xFF2F4235, 0xFF1F5233, 0xFFD9F5E0, 0xFF19261D, 0xFF25382B),
    ),
    PEBBLE(
        "Pebble", "Slate, stone and soft blue, the quietest set", R.style.Opening_Pebble,
        main = paint(0xFF44546A, 0xFFFFFFFF, 0xFFE6ECF4), mainNight = 0xFF4B5D75,
        bill = paint(0xFFE4DCCB, 0xFF23211C, 0xFF4B4537),
        income = paint(0xFFCBDCD6, 0xFF1B2623, 0xFF36483F),
        press = paint(0xFFB9CDE8, 0xFF13202F, 0xFF2A3D54),
        light = Ground(0xFFF5F5F4, 0xFF20242A, 0xFF50565F, 0xFFDEDFE0, 0xFFE1E7EF, 0xFF37475C),
        deep = Ground(0xFF121417, 0xFFF1F3F5, 0xFFB7BDC5, 0xFF383D44, 0xFF3A485A, 0xFFE2EAF4, 0xFF1E2126, 0xFF2B3037),
    ),
    ;

    constructor(label: String, about: String, opening: Int, main: Paint, mainNight: Long, bill: Paint, income: Paint, press: Paint, light: Ground, deep: Ground) :
        this(label, light.palette(main, bill, income, press), deep.palette(main.copy(fill = Color(mainNight)), bill, income, press), about, opening)

    companion object {
        fun of(saved: String?) = entries.find { it.name == saved } ?: BOLD
    }
}

/** What the blocks lie on. */
class Ground(
    private val ground: Long, private val ink: Long, private val quiet: Long, private val line: Long, private val chosen: Long, private val onChosen: Long,
    private val card: Long = 0xFFFFFFFF, private val dark: Long = ink,
) {
    internal fun palette(main: Paint, bill: Paint, income: Paint, press: Paint) = Palette(
        Color(ground), Color(ink), Color(quiet), Color(card), Color(line), Color(chosen), Color(onChosen),
        main, bill, income, press, Paint(Color(dark), Color.White, Color(0xFFD3CFD8)),
    )
}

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

private val LocalPalette = staticCompositionLocalOf { Colours.BOLD.day }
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
    Block.MAIN -> Look.colors.main
    Block.BILL -> Look.colors.bill
    Block.IN -> Look.colors.income
    Block.PRESS -> Look.colors.press
}

@Composable
fun BudgetTheme(motion: Boolean, colours: Colours = Colours.of(App.instance.prefs.colours), night: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val palette = if (night) colours.night else colours.day
    val phoneMotion = Settings.Global.getFloat(LocalContext.current.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    val scheme = if (night) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = scheme.copy(
            primary = palette.main.fill,
            onPrimary = palette.main.on,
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
