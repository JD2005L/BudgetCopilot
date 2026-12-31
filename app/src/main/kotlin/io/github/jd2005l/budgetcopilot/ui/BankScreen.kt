package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Alert
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.results
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.asExact
import io.github.jd2005l.budgetcopilot.money.readAlert
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shortDay = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

class BankActions(val onFetch: () -> Unit, val onAlerts: () -> Unit, val onResults: () -> Unit, val onAccounts: () -> Unit, val onForget: () -> Unit)

/** What came from the bank, next to the ways of getting more. */
@Composable
fun BankScreen(data: MoneyData, alertsOn: Boolean, a: BankActions) {
    var sure by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        data.accounts.filter { it.linked }.forEach { AccountCard(it, if (it.kind.owed) Look.colors.bill else Look.colors.income) }
        if (data.alerts.isNotEmpty()) AlertsCard(data.alerts)
        Group {
            OpenRow(if (!data.hasEntries) "Import from Scotiabank" else "Get newer transactions", "Step by step, on the bank's own page", a.onFetch)
            OpenRow("Add or change accounts", if (data.accounts.isEmpty()) "Make a place for each one" else data.accounts.joinToString { it.called }, a.onAccounts)
            OpenRow("Bank alerts", if (alertsOn) "On. Purchases show up here on their own." else "See purchases the moment they happen", a.onAlerts)
        }
        if (!data.isEmpty) Group {
            OpenRow("Results of the bank check", "To share by hand. Names, shops and amounts are hidden.", a.onResults)
            OpenRow(
                if (sure) "Tap again to remove it all" else "Remove everything from my bank",
                "Off this phone, your goals too. Your bank keeps its own records, and a backup stays until you delete it.",
            ) { if (sure) a.onForget() else sure = true }
        }
    }
}

@Composable
private fun Line(name: String, day: String, amount: String?, paint: Paint) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(name.ifBlank { "No description" }, style = Type.strong, color = paint.on, maxLines = 2)
            Text(day, style = Type.small, color = paint.soft)
        }
        if (amount != null) Text(amount, style = Type.strong, color = paint.on)
    }
}

@Composable
private fun AccountCard(a: Account, paint: Paint) {
    BlockCard(paint, Modifier.fillMaxWidth(), corner = 32) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(a.called + (a.ending?.let { ", ending $it" } ?: ""), style = Type.name, color = paint.on, modifier = Modifier.semantics { heading() })
            a.balance?.let {
                Column {
                    Text((if (a.kind.owed) Cents(Math.abs(it)) else Cents(it)).asExact(), style = Type.total, color = paint.on)
                    Text((if (a.kind.owed) "Owed" else "Balance") + (a.balanceDay?.let { d -> " on ${LocalDate.ofEpochDay(d).format(shortDay)}" } ?: ""), style = Type.small, color = paint.soft)
                }
            }
            a.entries.take(5).forEach { Line(it.name, LocalDate.ofEpochDay(it.day).format(shortDay) + if (it.pending) ", pending" else "", Cents(it.cents).asExact(), paint) }
            Text(if (a.entries.isEmpty()) "No transactions so far" else "${a.entries.size} in all" + (a.entries.lastOrNull()?.let { ", back to ${LocalDate.ofEpochDay(it.day).format(shortDay)}" } ?: ""), style = Type.small, color = paint.soft)
        }
    }
}

@Composable
private fun AlertsCard(alerts: List<Alert>) {
    val paint = Look.colors.press
    BlockCard(paint, Modifier.fillMaxWidth(), corner = 32) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Alerts read", style = Type.name, color = paint.on, modifier = Modifier.semantics { heading() })
            alerts.take(5).forEach {
                val facts = readAlert(it.text.ifBlank { it.title })
                val at = Instant.ofEpochMilli(it.at).atZone(ZoneId.systemDefault())
                Line(if (facts.amount == null) "Not a purchase" else facts.where ?: it.title, at.format(DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.ENGLISH)), facts.amount?.asExact(), paint)
            }
        }
    }
}

/** The whole text is on screen before anything can be shared. */
@Composable
fun ResultsScreen(data: MoneyData, onShare: (String) -> Unit) {
    val text = results(data)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("This is everything that would be shared. Read it first. Nothing is sent until you pick where it goes.", style = Type.body, color = Look.colors.quiet)
        BigButton("Share it", { onShare(text) })
        BlockCard(Paint(Look.colors.card, Look.colors.ink, Look.colors.quiet), Modifier.fillMaxWidth()) {
            SelectionContainer { Text(text, style = Type.small, color = Look.colors.ink, modifier = Modifier.padding(2.dp)) }
        }
    }
}
