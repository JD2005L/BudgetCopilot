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
import java.time.LocalTime
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextAlign
import java.time.format.DateTimeFormatter
import java.util.Locale
import io.github.jd2005l.budgetcopilot.BuildConfig
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.github.jd2005l.budgetcopilot.ai.Checked
import io.github.jd2005l.budgetcopilot.ai.Ask
import io.github.jd2005l.budgetcopilot.ai.Found
import io.github.jd2005l.budgetcopilot.ai.Reviews
import io.github.jd2005l.budgetcopilot.ai.answers
import io.github.jd2005l.budgetcopilot.ai.anythingElse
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
            Group { OpenRow("Go through the questions again", "Pay, bills, cards and your safety floor", onNumber) }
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
    val onData: () -> Unit,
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
            OpenRow("Who can see my data", "Exactly who sees what, checked by your own ChatGPT", a.onWho)
            OpenRow("Your data", "Find something, keep a copy, or delete it all", a.onData)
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
fun RemindersScreen(prefs: Prefs, allowed: Boolean, onAllow: () -> Unit, onTime: () -> Unit, onExample: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("One new one a day at most. They never show an amount or a name.", style = Type.body, color = Look.colors.quiet)
        if (!allowed) BlockCard(Look.colors.bill, Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Your phone isn't letting this app show notifications yet.", style = Type.strong, color = Look.colors.bill.on)
                BigButton("Allow notifications", onAllow)
            }
        }
        Label("When")
        HourChoice(prefs, onTime)
        Label("These stay until they're done")
        Group {
            SwitchRow("A card has to be paid", "A few days before, if no payment has come in", prefs.remindCards) { prefs.remindCards = it }
            SwitchRow("Payday", "On the day, to bring it in and get a new number", prefs.remindPayday) { prefs.remindPayday = it }
            SwitchRow("Time for newer transactions", "When the last ones are more than 5 days old", prefs.remindNewer) { prefs.remindNewer = it }
        }
        Text("They come in your colours with a sound of their own, so they don't get lost between other apps. Swiped away, they're back the next day.", Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet)
        if (allowed) QuietButton("Show me one", onExample, Modifier.fillMaxWidth())
        Label("These are quiet")
        Group {
            SwitchRow("A bill is coming up", "One or two days before, for bills of $50 or more", prefs.remindBills) { prefs.remindBills = it }
            SwitchRow("Something you don't use renews", "While there's time to cancel it", prefs.remindUnused) { prefs.remindUnused = it }
            SwitchRow("A day you're saving for", "Two weeks before a birthday or an event", prefs.remindEvents) { prefs.remindEvents = it }
            SwitchRow("New room in your TFSA", "Once, in January", prefs.remindRoom) { prefs.remindRoom = it }
            SwitchRow("Your week", "On Sunday, about two minutes", prefs.remindWeek) { prefs.remindWeek = it }
        }
    }
}

/** The hour for all of them. */
@Composable
fun HourChoice(prefs: Prefs, onTime: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Prefs.REMIND_HOURS.forEach { h ->
            val on = prefs.remindHour == h
            Text(
                LocalTime.of(h, 0).format(DateTimeFormatter.ofPattern("h a", Locale.ENGLISH)),
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp)).background(if (on) Look.colors.chosen else Look.colors.card)
                    .selectable(on, role = Role.RadioButton) { prefs.remindHour = h; onTime() }.padding(horizontal = 4.dp, vertical = 13.dp),
                style = Type.strong, color = if (on) Look.colors.onChosen else Look.colors.ink, textAlign = TextAlign.Center, maxLines = 1,
            )
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, Modifier.padding(start = 6.dp, top = 6.dp).semantics { heading() }, style = Type.strong)

private class Viewer(val who: String, val sees: String, val stop: String?, val ask: Ask? = null)

/**
 * Who sees what: built from what the app is doing right now, never fixed text about what it might do. Under each one comes what
 * someone's own ChatGPT found in the source, because anyone can write a list like this.
 */
@Composable
fun WhoScreen(r: Reviews, onConnect: () -> Unit, lock: Boolean, looks: Boolean, bank: Boolean, alerts: Boolean, chatGpt: Boolean, second: Boolean, chat: Boolean, widget: Boolean, hidden: Boolean, backup: String?, repeats: Boolean) {
    val rows = listOfNotNull(
        Viewer("The person who made this app", "Nothing.", null, Ask.MAKER),
        Viewer("Anyone else", "Nothing. There are no ads, no tracking and no company in between.", null, Ask.OTHERS),
        Viewer(
            "Your phone",
            if (bank) "The transactions and alerts you brought in and your goals, scrambled so that only this phone can open them." + if (chat) " Your chat is kept the same way." else ""
            else "Only your settings. No real money is in the app yet.",
            if (lock) "The fingerprint lock is on." else "Turn on the fingerprint lock in Settings to keep others out.",
            Ask.PHONE,
        ),
        Viewer(
            "Anyone who sees your home screen",
            if (hidden) "No amounts. While the lock is on, the widget keeps your number to itself. It still says when something is waiting, such as a card payment." else "Your daily number, on the widget, and when something is waiting, such as a card payment.",
            if (hidden) null else "To take the widget away, hold it and drag it to Remove.",
        ).takeIf { widget },
        Viewer(
            if (backup == Backups.PHONE) "Other apps you give your files to" else (backup ?: "The place where you keep the backup"),
            "That there is a backup file, how big it is and when it changed. What's in it is scrambled, and only your recovery code opens it.",
            "Turn it off in Settings, under Backup. That can delete the file too.",
            Ask.BACKUP,
        ).takeIf { backup != null },
        Viewer(
            "Your bank",
            if (repeats) "That you signed in, on its own page inside this app. It can tell that isn't Chrome, and that the tapping afterwards is quick." else "That you signed in with Chrome, as always. The app never contacts your bank and never sees your password.",
            null, Ask.BANK,
        ),
        Viewer(
            "This app, on your bank's page",
            "What you tap after signing in, and your files. It stays out of the page for signing in, so it doesn't see your password. In Chrome your phone makes sure of that. Here it's only how this app is made, which anyone can read.",
            "Turn off Repeat my download in Settings, under your transactions.",
            Ask.BANK,
        ).takeIf { repeats },
        Viewer(
            "Chrome",
            if (repeats) "Your bank's pages, when you choose Chrome for them." else "Your bank's pages, as always. When you tap this app's bar under them, Chrome also tells this app which page you're on. The app doesn't read it.",
            null,
        ),
        Viewer("The government", "Nothing from this app. A button in the TFSA questions can open the CRA's page in your browser, and the app can't see it.", null),
        Viewer(
            "This app, reading alerts",
            if (alerts) "Alerts from the Scotiabank app. Every other notification is dropped unread." else "No notifications. Reading alerts is off.",
            if (alerts) "Turn it off in your phone's settings, under Notification access." else null,
            Ask.ALERTS,
        ),
        Viewer(
            "GitHub, where updates come from",
            if (looks) "That some phone checked for an update, and its internet address." else "Nothing. Looking for updates is off.",
            if (looks) "Turn off Look for updates in Settings." else null,
            Ask.GITHUB,
        ),
        Viewer(
            "OpenAI, which runs ChatGPT",
            if (chatGpt) "Each question you send, with your balances, card plans, any overspending, savings goals, TFSA, RESP and the last four months of transactions, but no account numbers. For a privacy check or an update, the app's public source and none of your data." + (if (second) " For the double-check, at most once a day: the dates and amounts of those transactions, with a number in place of each name unless it's a well-known company." else "") + " It also knows which ChatGPT account it is."
            else "Nothing. ChatGPT isn't connected.",
            if (chatGpt) "Sign out in Settings, under ChatGPT." else null,
            Ask.OPENAI,
        ),
    )
    val last = r.last
    val answers = remember(last) { last?.let { answers(it.second) } }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ChecksCard(r, chatGpt, answers, onConnect)
        Group {
            rows.forEach {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 13.dp).semantics(mergeDescendants = true) { }) {
                    Text(it.who, style = Type.strong)
                    Text(it.sees, style = Type.body)
                    if (it.stop != null) Text(it.stop, style = Type.small, color = Look.colors.quiet)
                    it.ask?.let { q -> answers?.get(q) }?.let { a -> AnswerLine(a) }
                }
            }
        }
    }
}

/** What ChatGPT made of it all, or the way to let it look. */
@Composable
private fun ChecksCard(r: Reviews, connected: Boolean, answers: Map<Ask, Checked>?, onConnect: () -> Unit) {
    val paint = if (answers == null || answers.values.all { it.found == Found.NO }) Look.colors.income else Look.colors.bill
    BlockCard(paint, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (r.busy) {
                Text("ChatGPT is checking", style = Type.say, color = paint.on)
                Text("It takes a few minutes. You can leave this page, but keep the app open.", style = Type.body, color = paint.soft)
                r.far()?.let { Text(it, style = Type.small, color = paint.soft) }
            } else if (answers != null) {
                Text(verdict(answers), style = Type.say, color = paint.on)
                r.last?.second?.let(::anythingElse)?.let { Text("It adds: ${it.replace("**", "")}", style = Type.body, color = paint.on) }
                Text(
                    "Your own ChatGPT read the source of version ${r.last!!.first} and answered the same questions. Its answers are in the list. It can be wrong, so treat it as advice." +
                        if (r.last!!.first != BuildConfig.VERSION_NAME) " You have ${BuildConfig.VERSION_NAME} now." else "",
                    style = Type.small, color = paint.soft,
                )
            } else {
                Text("Don't take the app's word for it", style = Type.say, color = paint.on)
                Text("Your own ChatGPT can read how this app is made and answer who can see your data. None of your data is sent for this.", style = Type.body, color = paint.soft)
            }
            if (r.problem != null) Text(r.problem!!.why, style = Type.strong, color = paint.on)
        }
    }
    if (!connected) ChatGptButton(onConnect)
    else if (!r.busy) {
        if (answers == null || r.last?.first != BuildConfig.VERSION_NAME || r.problem != null) BigButton(if (r.problem != null) "Try again" else "Have ChatGPT check", { r.installed(again = true) }, Modifier.fillMaxWidth())
        else QuietButton("Check again", { r.installed(again = true) }, Modifier.fillMaxWidth())
        if (answers == null) Text("It takes a few minutes and uses more of your ChatGPT plan than a question does.", style = Type.small, color = Look.colors.quiet)
    }
}

internal fun verdict(a: Map<Ask, Checked>, update: Boolean = false): String {
    val yes = a.count { it.value.found == Found.YES }
    val unsure = a.count { it.value.found == Found.UNSURE }
    return when {
        yes > 0 -> if (update) "ChatGPT found something to look at first" else "ChatGPT found something to look at"
        unsure > 0 -> "ChatGPT found nothing wrong, but couldn't tell about ${if (unsure == 1) "one thing" else "$unsure things"}"
        update -> "ChatGPT says this update keeps your data private"
        else -> "ChatGPT says your data stays private"
    }
}

@Composable
internal fun AnswerLine(a: Checked, on: Color = Look.colors.ink) {
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(
            when (a.found) { Found.NO -> Icons.check; Found.YES -> Icons.alert; Found.UNSURE -> Icons.ask },
            when (a.found) { Found.NO -> "Nothing found"; Found.YES -> "Something to look at"; Found.UNSURE -> "Couldn't tell" },
            Modifier.padding(top = 1.dp).size(18.dp), tint = on,
        )
        Text("ChatGPT: " + (if (a.found == Found.UNSURE) "couldn't tell. " else if (a.found == Found.YES) "look at this. " else "") + a.why.replace("**", ""), style = Type.small, color = on)
    }
}
