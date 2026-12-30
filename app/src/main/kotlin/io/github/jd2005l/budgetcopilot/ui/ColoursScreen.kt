package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Every set shown in its own colours. A tap puts it on straight away. */
@Composable
fun ColoursScreen(now: Colours, onPick: (Colours) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Tap one to put it on. You can change it whenever you like.", style = Type.body, color = Look.colors.quiet)
        ColourChoices(now, onPick)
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
                    .border(if (on) 4.dp else 1.dp, if (on) p.main.fill else p.quiet.copy(alpha = 0.4f), shape)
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
                Row(Modifier.height(44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((paint, share) in listOf(p.main to 2f, p.bill to 1f, p.income to 1f, p.press to 1f)) {
                        Box(Modifier.weight(share).height(44.dp).clip(RoundedCornerShape(14.dp)).background(paint.fill))
                    }
                }
            }
        }
    }
}
