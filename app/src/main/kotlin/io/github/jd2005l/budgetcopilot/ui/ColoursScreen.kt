package io.github.jd2005l.budgetcopilot.ui

import android.app.UiModeManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Light, dark, or whatever the phone is doing. */
enum class Shade(val label: String, val mode: Int) {
    PHONE("Same as phone", UiModeManager.MODE_NIGHT_AUTO),
    LIGHT("Light", UiModeManager.MODE_NIGHT_NO),
    DARK("Dark", UiModeManager.MODE_NIGHT_YES),
    ;

    companion object {
        fun of(saved: String?) = entries.find { it.name == saved } ?: PHONE
    }
}

/** Every set shown in its own colours. A tap puts it on straight away. */
@Composable
fun ColoursScreen(now: Colours, onPick: (Colours) -> Unit, shade: Shade, onShade: (Shade) -> Unit, motion: Boolean, onMotion: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LookChoices(shade, onShade, motion, onMotion)
        Text("Tap one to put it on. You can change it whenever you like.", style = Type.body, color = Look.colors.quiet)
        ColourChoices(now, onPick)
    }
}

/** Light or dark, and whether screens move. */
@Composable
fun LookChoices(shade: Shade, onShade: (Shade) -> Unit, motion: Boolean, onMotion: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Look.colors.card).padding(5.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Shade.entries.forEach { s ->
                val on = s == shade
                Box(
                    Modifier.weight(if (s == Shade.PHONE) 1.6f else 1f).heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (on) Look.colors.chosen else Look.colors.card)
                        .selectable(on, role = Role.RadioButton) { onShade(s) }.padding(horizontal = 6.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(s.label, style = Type.strong, color = if (on) Look.colors.onChosen else Look.colors.quiet, textAlign = TextAlign.Center) }
            }
        }
        Group { SwitchRow("Movement", "Screens slide when they change", motion, onMotion) }
    }
}

/** At the top of settings: a tap on a circle is all it takes. */
@Composable
fun Swatches(now: Colours, onPick: (Colours) -> Unit, onMore: () -> Unit) {
    val night = isSystemInDarkTheme()
    Group {
        OpenRow("Colours", "${now.label}. ${now.about}.", onMore)
        Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Colours.entries.chunked(4).forEach { line ->
                Row(Modifier.fillMaxWidth()) {
                    line.forEach { set ->
                        val p = if (night) set.night else set.day
                        val on = set == now
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).selectable(on, role = Role.RadioButton) { onPick(set) }.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                Modifier.size(52.dp).border(3.dp, if (on) Look.colors.ink else Look.colors.card, CircleShape).padding(6.dp).clip(CircleShape).drawBehind {
                                    drawRect(p.main.fill)
                                    // A slice of each of the others, so sets can be told apart by more than one colour.
                                    val w = size.width / 3
                                    listOf(p.bill, p.income, p.press).forEachIndexed { i, b -> drawRect(b.fill, Offset(w * i, size.height * 0.62f), Size(w + 1, size.height)) }
                                },
                            )
                            Text(set.label, style = Type.small, color = if (on) Look.colors.ink else Look.colors.quiet)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ColourChoices(now: Colours, onPick: (Colours) -> Unit) {
    val night = isSystemInDarkTheme()
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Colours.entries.forEach { set ->
            val p = if (night) set.night else set.day
            val on = set == now
            val shape = RoundedCornerShape(26.dp)
            Column(
                Modifier.fillMaxWidth().clip(shape).background(p.ground)
                    .border(if (on) 4.dp else 1.dp, if (on) p.onChosen else p.quiet.copy(alpha = 0.4f), shape)
                    .selectable(on, role = Role.RadioButton) { onPick(set) }
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(set.label, style = Type.name, color = p.ink)
                        Text(set.about, style = Type.small, color = p.quiet)
                    }
                    if (on) Icon(Icons.check, null, Modifier.size(28.dp), tint = p.onChosen)
                }
                // A small home screen: the number, a bill, pay and a button.
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1.7f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(p.main.fill).padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                        Text("$53", style = Type.figure, color = p.main.on)
                    }
                    for ((paint, icon) in listOf(p.bill to Icons.bills, p.income to Icons.up, p.press to Icons.next)) {
                        Box(Modifier.weight(1f).heightIn(min = 58.dp).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(paint.fill), contentAlignment = Alignment.Center) {
                            Icon(icon, null, Modifier.size(22.dp), tint = paint.on)
                        }
                    }
                }
            }
        }
    }
}
