package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** The one main thing to press on a screen. */
@Composable
fun BigButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, paint: Paint = Look.colors.coral) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (enabled) paint.fill else Look.colors.line)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Type.button, color = if (enabled) paint.on else Look.colors.quiet, textAlign = TextAlign.Center)
    }
}

@Composable
fun SmallButton(label: String, onClick: () -> Unit, paint: Paint = Look.colors.coral) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(paint.fill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Type.strong, color = paint.on)
    }
}

@Composable
fun QuietButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Type.strong, color = Look.colors.onChosen, textAlign = TextAlign.Center)
    }
}

@Composable
fun IconButton(icon: ImageVector, label: String, onClick: () -> Unit, paint: Paint = Look.colors.dark) {
    Box(
        Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(paint.fill)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = paint.on, modifier = Modifier.size(21.dp))
    }
}

/** A flat block of colour. */
@Composable
fun BlockCard(paint: Paint, modifier: Modifier = Modifier, corner: Int = 26, padding: PaddingValues = PaddingValues(18.dp), content: @Composable () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(corner.dp)).background(paint.fill).padding(padding)) { content() }
}

/** The ink-coloured card at the foot of home: one thing that needs her, one button. */
@Composable
fun ActionCard(title: String, text: String, button: String, onClick: () -> Unit) {
    BlockCard(Look.colors.dark, Modifier.fillMaxWidth(), padding = PaddingValues(start = 20.dp, top = 16.dp, end = 16.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.strong, color = Look.colors.dark.on)
                Text(text, style = Type.small, color = Look.colors.dark.soft)
            }
            SmallButton(button, onClick)
        }
    }
}

@Composable
fun ScreenTitle(text: String) = Text(text, style = Type.title, modifier = Modifier.semantics { heading() })

@Composable
private fun RowScope.Words(title: String, text: String?) {
    Column(Modifier.weight(1f)) {
        Text(title, style = Type.strong, color = Look.colors.ink)
        if (text != null) Text(text, style = Type.small, color = Look.colors.quiet)
    }
}

/** A setting that is on or off; the whole row can be pressed. */
@Composable
fun SwitchRow(title: String, text: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Words(title, text)
        Switch(
            on,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Look.colors.cobalt.fill,
                checkedThumbColor = Color.White,
                uncheckedTrackColor = Look.colors.ground,
                uncheckedThumbColor = Look.colors.quiet,
                uncheckedBorderColor = Look.colors.quiet,
            ),
        )
    }
}

@Composable
fun OpenRow(title: String, text: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Words(title, text)
        Icon(Icons.next, contentDescription = null, tint = Look.colors.quiet, modifier = Modifier.size(20.dp))
    }
}

/** A white block holding rows that belong together. */
@Composable
fun Group(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Look.colors.card).padding(vertical = 6.dp),
    ) { content() }
}
