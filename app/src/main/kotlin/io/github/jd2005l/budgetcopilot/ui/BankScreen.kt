package io.github.jd2005l.budgetcopilot.ui

import io.github.jd2005l.budgetcopilot.bank.Money
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Alert
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Told
import io.github.jd2005l.budgetcopilot.bank.told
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

class BankActions(val onFetch: () -> Unit, val onAlerts: () -> Unit, val onResults: () -> Unit, val onAccounts: () -> Unit, val onForget: () -> Unit, val onBringBack: () -> Unit, val onForgetRemoved: () -> Unit, val onFind: () -> Unit, val onMonths: () -> Unit, val onRead: () -> Unit, val onRepeat: () -> Unit)

/** What came from the bank, next to the ways of getting more. */
@Composable
fun BankScreen(data: MoneyData, alertsOn: Boolean, repeats: Boolean, removed: LocalDate?, a: BankActions) {
    var ask by remember { mutableStateOf<Ask?>(null) }
    Sure(ask) { ask = null }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        data.accounts.filter { it.linked }.forEach { AccountCard(it, if (it.kind.owed) Look.colors.bill else Look.colors.income) }
        Group {
            OpenRow(if (!data.hasEntries) "Import from Scotiabank" else "Get newer transactions", "Step by step, on the bank's own page", a.onFetch)
            OpenRow("Repeat my download", if (repeats) "On. Experimental." else "Experimental. The app taps what you showed it once.", a.onRepeat)
            if (data.hasEntries) OpenRow("Find a transaction", "By name, amount or month", a.onFind)
            if (data.hasEntries) OpenRow("Where it went", "Each month, and what it went to", a.onMonths)
            OpenRow("Add or change accounts", if (data.accounts.isEmpty()) "Make a place for each one" else data.accounts.joinToString { it.called }, a.onAccounts)
            OpenRow("Bank alerts", if (alertsOn) "On. Purchases come off your number right away." else "Let purchases come off your number right away", a.onAlerts)
            if (data.alerts.isNotEmpty()) OpenRow("Alerts read", "What they said, and what counts", a.onRead)
        }
        if (!data.isEmpty) Group {
            OpenRow("Results of the bank check", "To share by hand. Names, shops and amounts are hidden.", a.onResults)
            OpenRow("Remove everything from my bank", "Your goals too. Your bank keeps its own records, and a backup stays until you delete it.") {
                ask = Ask("Remove everything?", "Your transactions, bills, pay and goals leave the app. Changed your mind? You can bring them back for ${Money.UNDO_DAYS} days.", "Remove it all", "Keep it", a.onForget)
            }
        }
        if (removed != null) {
            Text("You removed everything on ${removed.format(shortDay)}. It's kept on this phone until ${removed.plusDays(Money.UNDO_DAYS).format(shortDay)}, in case that was a mistake.", style = Type.body, color = Look.colors.quiet)
            Group {
                OpenRow("Bring it back", if (data.isEmpty) "As it was" else "In the place of what's in the app now") {
                    if (data.isEmpty) a.onBringBack() else ask = Ask("Bring it back?", "It takes the place of what's in the app now.", "Bring it back", "Leave it", a.onBringBack)
                }
                OpenRow("Delete it for good", "It can't be brought back after that") {
                    ask = Ask("Delete it for good?", "It can't be brought back after that, unless you have a backup.", "Delete it", "Keep it", a.onForgetRemoved)
                }
            }
        }
    }
}

/** What someone should know before saying yes, in the import itself and on its own page. */
@Composable
fun RepeatWords() {
    val c = Look.colors.main
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((good, line) in listOf(
            true to "You sign in yourself, every time.",
            true to "Show it once how to get each file. After that, it does the tapping.",
            true to "It never taps anything that could move money.",
            false to "Scotiabank hasn't approved this. It could stop working, or the bank could object.",
            false to "The bank's page opens inside this app, not in Chrome. The app is made to stay out of the sign-in page, but your phone no longer makes sure of it.",
        )) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(if (good) Icons.check else Icons.bell, if (good) null else "Good to know", Modifier.padding(top = 2.dp).size(22.dp), tint = c.on)
            Text(line, style = Type.lead, color = c.on)
        }
    }
}

@Composable
fun RepeatScreen(data: MoneyData, on: Boolean, onSwitch: (Boolean) -> Unit, onFetch: () -> Unit, onAgain: () -> Unit, onResults: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BlockCard(Look.colors.main, Modifier.fillMaxWidth(), corner = 32) { RepeatWords() }
        Group { SwitchRow("Repeat my download", "Experimental. Turning it off forgets what you showed it.", on, onSwitch) }
        if (on) {
            val known = data.routes.mapNotNull { data.account(it.account)?.called }
            BigButton(if (known.isEmpty()) "Show it now" else "Get newer transactions", onFetch)
            Group {
                if (known.isNotEmpty()) OpenRow("Show it again from the start", "It knows the way to ${known.joinToString()}", onAgain)
                OpenRow("How it went", "To share by hand. Names, shops and amounts are hidden.", onResults)
            }
        }
    }
}

@Composable
private fun Line(name: String, day: String, amount: String?, paint: Paint) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(name.ifBlank { "No description" }, style = Type.strong, color = paint.on, maxLines = 4, overflow = TextOverflow.Ellipsis)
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
                    Text((if (a.credit) "The bank owes you this" else if (a.kind.owed) "Owed" else "Balance") + (a.balanceDay?.let { d -> " on ${LocalDate.ofEpochDay(d).format(shortDay)}" } ?: ""), style = Type.small, color = paint.soft)
                }
            }
            a.entries.take(5).forEach { Line(it.name, LocalDate.ofEpochDay(it.day).format(shortDay) + if (it.pending) ", pending" else "", Cents(it.cents).asExact(), paint) }
            Text(if (a.entries.isEmpty()) "No transactions so far" else "${a.entries.size} in all" + (a.entries.lastOrNull()?.let { ", back to ${LocalDate.ofEpochDay(it.day).format(shortDay)}" } ?: ""), style = Type.small, color = paint.soft)
        }
    }
}

/** Every alert with an amount, what became of it, and the way to say it's wrong. */
@Composable
fun AlertsScreen(data: MoneyData, today: LocalDate, onCounts: (Alert, Boolean) -> Unit) {
    val told = remember(data, today) { data.told(today) }
    val shown = data.alerts.filter { readAlert("${it.title}. ${it.text}").amount != null }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            if (shown.isEmpty()) "No purchases so far. They show up here as the Scotiabank app tells about them."
            else "Purchases the Scotiabank app told you about. Each one counts until your next download shows the real thing, so nothing is counted twice. If one isn't a purchase, turn it off.",
            style = Type.body, color = Look.colors.quiet,
        )
        val (open, settled) = shown.partition { told[it.at] != Told.SETTLED }
        if (open.isNotEmpty()) Group {
            open.forEach { a ->
                SwitchRow(a.heading(), a.time() + ". " + when (told[a.at]) {
                    Told.COUNTS -> "Counted as spent. Not confirmed yet."
                    Told.BILL -> "A bill. Money for it was set aside already."
                    else -> "Not counted. Turn it on if you paid this."
                }, told[a.at] != Told.NOT) { onCounts(a, it) }
            }
        }
        if (settled.isNotEmpty()) BlockCard(Paint(Look.colors.card, Look.colors.ink, Look.colors.quiet), Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Your downloads took over", style = Type.name, modifier = Modifier.semantics { heading() })
                settled.take(20).forEach { a -> Line(a.heading(), a.time(), null, Paint(Look.colors.card, Look.colors.ink, Look.colors.quiet)) }
            }
        }
    }
}

private fun Alert.heading() = readAlert(text.ifBlank { title }).where.let { where -> readAlert("$title. $text").amount!!.asExact() + if (where == null) "" else ", $where" }
private fun Alert.time(): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.ENGLISH))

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
