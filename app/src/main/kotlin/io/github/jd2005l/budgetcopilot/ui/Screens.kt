package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import io.github.jd2005l.budgetcopilot.BuildConfig
import io.github.jd2005l.budgetcopilot.ai.SignIn
import io.github.jd2005l.budgetcopilot.demo.Demo
import io.github.jd2005l.budgetcopilot.money.asDollars

private val dayAndMonth = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)

@Composable
fun BillsScreen(demo: Boolean, today: LocalDate, bank: BankCard, onNumber: () -> Unit, real: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenTitle("Bills")
        if (!demo) {
            if (!bank.has) {
                Text("Your regular bills show up here by themselves, found in your transactions.", style = Type.body, color = Look.colors.quiet)
                BigButton(bank.button, bank.onImport)
            } else {
                real()
                Group { OpenRow("Go through the questions again", "Pay, bills, cards and what stays untouched", onNumber) }
            }
            return
        }
        val bills = Demo.bills(today)
        val payday = Demo.position(today).nextPayday
        val (soon, later) = bills.partition { it.due < payday }
        soon.forEach {
            BlockCard(Look.colors.bill, Modifier.fillMaxWidth(), padding = PaddingValues(20.dp)) {
                BillLine(it.name, "${it.due.format(dayAndMonth)}. Set aside.", it.amount.asDollars(), Look.colors.bill)
            }
        }
        Text("After payday", style = Type.name, modifier = Modifier.padding(top = 4.dp))
        Group {
            later.forEach {
                BillLine(it.name, it.due.format(dayAndMonth), it.amount.asDollars(), Paint(Look.colors.card, Look.colors.ink, Look.colors.quiet), Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            }
        }
    }
}

@Composable
private fun BillLine(name: String, day: String, amount: String, paint: Paint, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = Type.strong, color = paint.on)
            Text(day, style = Type.small, color = paint.soft)
        }
        Text(amount, style = Type.total, color = paint.on)
    }
}

@Composable
fun LaterScreen(title: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle(title)
        BlockCard(Look.colors.income, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
            Text(text, style = Type.lead, color = Look.colors.income.on)
        }
    }
}

class SettingsActions(
    val onLock: (Boolean) -> Unit,
    val onDemo: (Boolean) -> Unit,
    val onMotion: (Boolean) -> Unit,
    val onLookForUpdates: (Boolean) -> Unit,
    val onLookNow: () -> Unit,
    val onUpdate: () -> Unit,
    val onBank: () -> Unit,
    val onWho: () -> Unit,
    val onColours: () -> Unit,
    val onColour: (Colours) -> Unit,
    val onChatGpt: () -> Unit,
    val onWelcome: () -> Unit,
    val onSource: () -> Unit,
)

@Composable
fun SettingsScreen(lock: Boolean, demo: Boolean, motion: Boolean, looks: Boolean, hasBank: Boolean, colours: Colours, chatGpt: SignIn, updateLine: String, updateReady: Boolean, a: SettingsActions) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Swatches(colours, a.onColour, a.onColours)
        Group { OpenRow(if (hasBank) "Your Scotiabank transactions" else "Import from Scotiabank", if (hasBank) "See them, or get newer ones" else "Bring in your transactions, step by step", a.onBank)
            OpenRow("ChatGPT", if (chatGpt.refresh != null) "Connected" + (chatGpt.email?.let { ": $it" } ?: "") else "Ask about your money, with your own plan", a.onChatGpt)
        }
        Group {
            SwitchRow("Fingerprint lock", "Ask it's you before showing anything", lock, a.onLock)
            OpenRow("Who can see my data", "Everyone, and exactly what they see", a.onWho)
        }
        Group {
            SwitchRow("Made-up numbers", "Look around without real money showing", demo, a.onDemo)
            SwitchRow("Movement", "Screens slide when they change", motion, a.onMotion)
            OpenRow("Welcome guide", "Go through it again", a.onWelcome)
        }
        Group {
            OpenRow("Version ${BuildConfig.VERSION_NAME}", updateLine, if (updateReady) a.onUpdate else a.onLookNow)
            SwitchRow("Look for updates", "Daily, and when you open the app. You decide about each one.", looks, a.onLookForUpdates)
            OpenRow("See how this app is made", "Every line of it is public", a.onSource)
        }
    }
}

private class Viewer(val who: String, val sees: String, val stop: String?)

/** Built from what the app is doing right now, never fixed text about what it might do. */
@Composable
fun WhoScreen(lock: Boolean, looks: Boolean, bank: Boolean, alerts: Boolean, chatGpt: Boolean, chat: Boolean) {
    val rows = listOf(
        Viewer(
            "Your phone",
            if (bank) "The transactions and alerts you brought in, scrambled so that only this phone can open them." + if (chat) " Your chat is kept the same way." else ""
            else "Only your settings. No real money is in the app yet.",
            if (lock) "The fingerprint lock is on." else "Turn on the fingerprint lock in Settings to keep others out.",
        ),
        Viewer("Your bank", "That you signed in with Chrome, as always. The app never contacts your bank and never sees your password.", null),
        Viewer(
            "Chrome",
            "Your bank's pages, as always. When you tap this app's bar under them, Chrome also tells this app which page you're on. The app doesn't read it.",
            null,
        ),
        Viewer(
            "This app, reading alerts",
            if (alerts) "Alerts from the Scotiabank app. Every other notification is dropped unread." else "No notifications. Reading alerts is off.",
            if (alerts) "Turn it off in your phone's settings, under Notification access." else null,
        ),
        Viewer(
            "GitHub, where updates come from",
            if (looks) "That some phone checked for an update, and its internet address." else "Nothing. Looking for updates is off.",
            if (looks) "Turn off Look for updates in Settings." else null,
        ),
        Viewer(
            "OpenAI, which runs ChatGPT",
            if (chatGpt) "Each question you send, with your balances and the last four months of transactions, but no account numbers. Before an update, the app's public source. It also knows which ChatGPT account it is."
            else "Nothing. ChatGPT isn't connected.",
            if (chatGpt) "Sign out in Settings, under ChatGPT." else null,
        ),
        Viewer("The person who made this app", "Nothing.", null),
        Viewer("Anyone else", "Nothing. There are no ads, no tracking and no company in between.", null),
    )
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Group {
            rows.forEach {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 13.dp).semantics(mergeDescendants = true) { }) {
                    Text(it.who, style = Type.strong)
                    Text(it.sees, style = Type.body)
                    if (it.stop != null) Text(it.stop, style = Type.small, color = Look.colors.quiet)
                }
            }
        }
    }
}
