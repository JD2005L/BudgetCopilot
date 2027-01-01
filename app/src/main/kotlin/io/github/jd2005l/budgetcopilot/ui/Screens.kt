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
import io.github.jd2005l.budgetcopilot.Prefs
import io.github.jd2005l.budgetcopilot.backup.Backups
import io.github.jd2005l.budgetcopilot.money.asDollars

@Composable
fun BillsScreen(bank: BankCard, demo: Boolean, onNumber: () -> Unit, real: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenTitle("Bills")
        if (!bank.has && !demo) {
            Text("Your regular bills show up here by themselves, found in your transactions.", style = Type.body, color = Look.colors.quiet)
            BigButton(bank.button, bank.onImport)
        } else {
            real()
            Group { OpenRow("Go through the questions again", "Pay, bills, cards and what stays untouched", onNumber) }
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
    val backupLine: String,
    val onBackup: () -> Unit,
    val onWho: () -> Unit,
    val onPrivacy: () -> Unit,
    val onColours: () -> Unit,
    val onColour: (Colours) -> Unit,
    val onChatGpt: () -> Unit,
    val onReminders: () -> Unit,
    val onWeek: (() -> Unit)?,
    val onWidget: () -> Unit,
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
            OpenRow("Reminders", "Bills, cards, payday and your week", a.onReminders)
            if (a.onWeek != null) OpenRow("Your week", "A look back and ahead, about two minutes", a.onWeek)
            OpenRow("Number on your home screen", "See it without opening the app", a.onWidget)
            SwitchRow("Fingerprint lock", "Ask it's you before showing anything", lock, a.onLock)
            OpenRow("Backup", a.backupLine, a.onBackup)
            OpenRow("Who can see my data", "Everyone, and exactly what they see", a.onWho)
            OpenRow("Privacy report from ChatGPT", "It reads this app's source and tells you what it does with your data", a.onPrivacy)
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

@Composable
fun RemindersScreen(prefs: Prefs, allowed: Boolean, onAllow: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("One a day at most, in the morning. They never show an amount or a name.", style = Type.body, color = Look.colors.quiet)
        if (!allowed) BlockCard(Look.colors.bill, Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Your phone isn't letting this app show notifications yet.", style = Type.strong, color = Look.colors.bill.on)
                BigButton("Allow notifications", onAllow)
            }
        }
        Group {
            SwitchRow("Payday", "On the day, to bring it in and get a new number", prefs.remindPayday) { prefs.remindPayday = it }
            SwitchRow("A bill is coming up", "One or two days before, for bills of $50 or more", prefs.remindBills) { prefs.remindBills = it }
            SwitchRow("A card has to be paid", "A few days before, if no payment has come in", prefs.remindCards) { prefs.remindCards = it }
            SwitchRow("Something you don't use renews", "While there's time to cancel it", prefs.remindUnused) { prefs.remindUnused = it }
            SwitchRow("A day you're saving for", "Two weeks before a birthday or an event", prefs.remindEvents) { prefs.remindEvents = it }
            SwitchRow("New room in your TFSA", "Once, in January", prefs.remindRoom) { prefs.remindRoom = it }
            SwitchRow("Your week", "On Sunday, about two minutes", prefs.remindWeek) { prefs.remindWeek = it }
            SwitchRow("Time for newer transactions", "When the last ones are more than 5 days old", prefs.remindNewer) { prefs.remindNewer = it }
        }
    }
}

private class Viewer(val who: String, val sees: String, val stop: String?)

/** Built from what the app is doing right now, never fixed text about what it might do. */
@Composable
fun WhoScreen(lock: Boolean, looks: Boolean, bank: Boolean, alerts: Boolean, chatGpt: Boolean, second: Boolean, chat: Boolean, widget: Boolean, hidden: Boolean, backup: String?) {
    val rows = listOfNotNull(
        Viewer(
            "Your phone",
            if (bank) "The transactions and alerts you brought in and your goals, scrambled so that only this phone can open them." + if (chat) " Your chat is kept the same way." else ""
            else "Only your settings. No real money is in the app yet.",
            if (lock) "The fingerprint lock is on." else "Turn on the fingerprint lock in Settings to keep others out.",
        ),
        Viewer(
            "Anyone who sees your home screen",
            if (hidden) "Nothing about your money. While the lock is on, the widget keeps your number to itself." else "Your daily number, on the widget.",
            if (hidden) null else "To take the widget away, hold it and drag it to Remove.",
        ).takeIf { widget },
        Viewer(
            if (backup == Backups.PHONE) "Other apps you give your files to" else (backup ?: "The place where you keep the backup"),
            "That there is a backup file, how big it is and when it changed. What's in it is scrambled, and only your recovery code opens it.",
            "Turn it off in Settings, under Backup. That can delete the file too.",
        ).takeIf { backup != null },
        Viewer("Your bank", "That you signed in with Chrome, as always. The app never contacts your bank and never sees your password.", null),
        Viewer(
            "Chrome",
            "Your bank's pages, as always. When you tap this app's bar under them, Chrome also tells this app which page you're on. The app doesn't read it.",
            null,
        ),
        Viewer("The government", "Nothing from this app. A button in the TFSA questions can open the CRA's page in your browser, and the app can't see it.", null),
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
            if (chatGpt) "Each question you send, with your balances, card plans, any overspending, savings goals, TFSA, RESP and the last four months of transactions, but no account numbers. For a privacy report or an update, the app's public source and none of your data." + (if (second) " For the double-check, at most once a day: the dates and amounts of those transactions, with a number in place of each name unless it's a well-known company." else "") + " It also knows which ChatGPT account it is."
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
