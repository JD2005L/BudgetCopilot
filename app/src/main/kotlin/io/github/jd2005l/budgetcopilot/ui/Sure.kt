package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay

/** Something that would be a pity to do by accident, asked about on top of everything else. */
class Ask(val title: String, val text: String, val yes: String, val no: String, val onYes: () -> Unit)

/** The big button is the one that changes nothing. A second tap that was still on its way does nothing either. */
@Composable
fun Sure(ask: Ask?, onClose: () -> Unit) {
    if (ask == null) return
    var ready by remember(ask) { mutableStateOf(false) }
    LaunchedEffect(ask) {
        delay(600)
        ready = true
    }
    Dialog(onClose) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Look.colors.ground).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(ask.title, style = Type.name, modifier = Modifier.semantics { heading() })
            Text(ask.text, style = Type.body, color = Look.colors.quiet)
            BigButton(ask.no, { if (ready) onClose() })
            QuietButton(ask.yes, { if (ready) { onClose(); ask.onYes() } }, Modifier.fillMaxWidth())
        }
    }
}
