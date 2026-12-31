package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.isTfsa
import io.github.jd2005l.budgetcopilot.bank.withSpace
import io.github.jd2005l.budgetcopilot.money.Kind

@Composable
fun AccountsScreen(money: Money) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Each one has its own place, and the import visits them in turn. Tap a name to change it.", style = Type.body, color = Look.colors.quiet)
        AccountPlaces(money)
    }
}

/** A place for every account: rename one by typing over its name, add one with a tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountPlaces(money: Money) {
    var sure by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        money.data.accounts.forEach { a ->
            key(a.id) {
                var name by remember { mutableStateOf(TextFieldValue(a.name)) }
                var chosen by remember { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Look.colors.card).padding(start = 18.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        BasicTextField(
                            name,
                            { typed ->
                                // The tap that opens the keyboard also places the cursor, which would undo the selection.
                                name = if (chosen && typed.text == name.text) name else if (typed.text.length > 30) name else typed
                                chosen = false
                                money.change { d -> d.copy(accounts = d.accounts.map { if (it.id == a.id) it.copy(name = name.text.trim().ifEmpty { a.kind.label }) else it }) }
                            },
                            Modifier.fillMaxWidth().padding(vertical = 4.dp).onFocusChanged {
                                if (it.isFocused) {
                                    name = name.copy(selection = TextRange(0, name.text.length))
                                    chosen = true
                                }
                            }.semantics { contentDescription = "Name of this account" },
                            singleLine = true,
                            textStyle = Type.strong.copy(color = Look.colors.ink),
                            cursorBrush = SolidColor(Look.colors.onChosen),
                        )
                        Text(
                            when {
                                sure == a.id -> "Tap the X again to remove it and its ${a.entries.size} transactions"
                                a.entries.isEmpty() -> "${a.kind.label}. Nothing in it yet."
                                else -> "${a.kind.label}. ${a.entries.size} transactions."
                            },
                            style = Type.small, color = Look.colors.quiet,
                        )
                    }
                    IconButton(Icons.close, "Remove ${a.name}", {
                        if (a.entries.isEmpty() || sure == a.id) {
                            money.change { d -> d.copy(accounts = d.accounts.filter { it.id != a.id }) }
                            sure = null
                        } else sure = a.id
                    }, Paint(Look.colors.card, Look.colors.quiet, Look.colors.quiet))
                }
            }
        }
        @Composable
        fun add(what: String, how: (MoneyData) -> MoneyData) = Row(
            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp)).background(Look.colors.dark.fill)
                .clickable(role = Role.Button, onClickLabel = "Add") { money.change(how) }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { Text("+ $what", style = Type.strong, color = Look.colors.dark.on) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kind.entries.forEach { kind ->
                add(kind.label) { it.withSpace(kind) }
                if (kind == Kind.SAVINGS && money.data.accounts.none { it.isTfsa }) add("TFSA") { it.withSpace(kind, "TFSA") }
            }
        }
    }
}
