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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.find
import io.github.jd2005l.budgetcopilot.bank.nameFor
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.asExact
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val whole = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)

class DataActions(val onPage: () -> Unit, val onSheet: () -> Unit, val onFind: () -> Unit, val onNotes: () -> Unit, val onErase: () -> Unit)

/** All that can be done with everything in the app at once. [said] is how the last one went. */
@Composable
fun DataScreen(has: Boolean, said: String?, a: DataActions) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        said?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong) }
        if (has) {
            Group { OpenRow("Find a transaction", "By name, amount or month", a.onFind) }
            Text("Keep a copy to read", style = Type.name)
            Text("You pick where it goes. Unlike the backup it isn't scrambled, so anyone who gets the file can read it. Your chat isn't in it.", style = Type.body, color = Look.colors.quiet)
            Group {
                OpenRow("A page to read or print", "Balances, pay, bills, goals and every transaction", a.onPage)
                OpenRow("A list for a spreadsheet", "Every transaction, for Google Sheets or Excel", a.onSheet)
            }
        }
        Group {
            OpenRow("Technical notes", "What went wrong, if anything did. No amounts or names.", a.onNotes)
            OpenRow("Delete everything", "The backup and the ChatGPT sign-in too", a.onErase)
        }
    }
}

@Composable
fun FindScreen(data: MoneyData) {
    var text by rememberSaveable { mutableStateOf("") }
    val found = remember(data, text) { data.find(text) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        WordField("What to look for", text, "A name, an amount or a month") { text = it }
        if (text.isBlank()) Text("Try a shop, 42.50, or a name and a month together.", style = Type.body, color = Look.colors.quiet)
        else Text(
            if (found.isEmpty()) "Nothing like that in what you brought in. It goes back to ${data.accounts.flatMap { it.entries }.minOfOrNull { it.day }?.let { LocalDate.ofEpochDay(it).format(whole) } ?: "nothing yet"}."
            else "${found.size} ${if (found.size == 1) "transaction" else "transactions"}, " +
                listOf(found.filter { it.second.cents < 0 }.sumOf { -it.second.cents } to "out", found.filter { it.second.cents > 0 }.sumOf { it.second.cents } to "in").filter { it.first > 0 }.joinToString(" and ") { (c, way) -> "${Cents(c).asExact()} $way" } + "." + if (found.size > SHOWN) " These are the newest $SHOWN." else "",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong,
        )
        if (found.isNotEmpty()) Group {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                found.take(SHOWN).forEach { (a, e) ->
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(data.nameFor(e) ?: e.name.ifBlank { "No description" }, style = Type.strong)
                            if (data.nameFor(e) != null) Text(e.name, style = Type.small, color = Look.colors.quiet)
                            Text("${LocalDate.ofEpochDay(e.day).format(whole)}, ${a.called}" + if (e.pending) ", pending" else "", style = Type.small, color = Look.colors.quiet)
                        }
                        Text(Cents(e.cents).asExact(), style = Type.strong)
                    }
                }
            }
        }
    }
}

private const val SHOWN = 100

@Composable
fun NotesScreen(text: String, onShare: (String) -> Unit, onClear: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("If something doesn't work, these help to fix it. This is all of it, with no amounts, names or shops. It goes nowhere unless you share it.", style = Type.body, color = Look.colors.quiet)
        BigButton("Share it", { onShare(text) })
        BlockCard(Paint(Look.colors.card, Look.colors.ink, Look.colors.quiet), Modifier.fillMaxWidth()) {
            SelectionContainer { Text(text, style = Type.small, modifier = Modifier.padding(2.dp)) }
        }
        QuietButton("Clear the notes", onClear, Modifier.fillMaxWidth())
    }
}

/** How each part of it went. Null: there was nothing to do. */
class Erased(val backup: Boolean?, val file: String, val place: String, val chatGpt: Boolean?)

/**
 * Two stages. What is elsewhere goes first, because the app can only tell how that went while it still has something to tell it with.
 * Then Android empties the app, as it was before it was ever opened.
 */
@Composable
fun EraseScreen(hasBackup: Boolean, hasChatGpt: Boolean, alertsOn: Boolean, onOutside: suspend () -> Erased, onAlerts: () -> Unit, onDownloads: () -> Unit, onPhone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf<Ask?>(null) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<Erased?>(null) }
    Sure(ask) { ask = null }
    val d = done
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (d == null) {
            BlockCard(Look.colors.bill, Modifier.fillMaxWidth(), corner = 32) {
                Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This is what would go", style = Type.say, color = Look.colors.bill.on)
                    listOfNotNull(
                        "Your transactions, pay, bills and goals",
                        "Your chat and every setting",
                        "The backup file".takeIf { hasBackup },
                        "The ChatGPT sign-in, here and at OpenAI".takeIf { hasChatGpt },
                    ).forEach { Text(it, style = Type.body, color = Look.colors.bill.on) }
                    Text("None of it can be brought back. Your bank keeps its own records, and nothing changes there.", style = Type.strong, color = Look.colors.bill.on)
                }
            }
            BigButton(if (busy) "Deleting" else "Delete everything", {
                if (!busy) ask = Ask("Delete everything?", "It can't be brought back" + (if (hasBackup) ", because the backup goes too." else "."), "Delete it all", "Keep it") {
                    busy = true
                    scope.launch { done = onOutside(); busy = false }
                }
            }, paint = Look.colors.dark)
        } else {
            Group {
                @Composable fun Told(title: String, text: String) = Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp).semantics(mergeDescendants = true) { }) {
                    Text(title, style = Type.strong)
                    Text(text, style = Type.small, color = Look.colors.quiet)
                }
                if (d.backup != null) Told(if (d.backup) "The backup is deleted" else "The backup file is still there", if (d.backup) if (d.place == "this phone") "It was on this phone." else "It was in ${d.place}. Drive keeps deleted files in its bin for 30 days." else "${d.place.replaceFirstChar(Char::uppercase)} didn't let the app delete it. It's called ${d.file}. Nobody can open it without your code.")
                if (d.chatGpt != null) Told("You're signed out of ChatGPT", if (d.chatGpt) "OpenAI ended it too." else "OpenAI didn't answer. ChatGPT's settings show connected apps, and you can remove BudgetCopilot there.")
                Told("One thing is left: this phone", "The last button empties the app, and it closes. Open it again and it's as new, or uninstall it.")
            }
            Group {
                OpenRow("Files you downloaded from your bank", "They're in your phone's Downloads, maybe with copies you saved. The app can't delete those.", onDownloads)
                if (alertsOn) OpenRow("Reading bank alerts", "Turn it off in your phone's settings", onAlerts)
            }
            BigButton("Empty the app and close it", onPhone)
        }
    }
}
