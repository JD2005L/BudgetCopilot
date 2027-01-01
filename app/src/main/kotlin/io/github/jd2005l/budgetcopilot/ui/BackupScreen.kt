package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.backup.Backups
import io.github.jd2005l.budgetcopilot.guide.CodeKeeper
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val whenSaved = DateTimeFormatter.ofPattern("MMMM d, h:mm a", Locale.ENGLISH)

internal fun Long.words() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).format(whenSaved)

private fun String.at() = if (this == Backups.PHONE) "on $this" else "in $this"

/** One line for Settings. */
fun Backups.line(): String = when {
    refused -> "Off, as you chose"
    !on -> "Off. Keep a copy in case you lose this phone."
    place?.failed != null -> "Not saved lately. Tap to see."
    else -> "Every day, ${place!!.app.at()}"
}

/** [confirm] asks for a fingerprint or the phone's PIN before the code is shown. */
@Composable
fun BackupScreen(b: Backups, onStart: () -> Unit, onFind: () -> Unit, onRestore: () -> Unit, confirm: suspend () -> Boolean) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    Sure(ask) { ask = null }
    val p = b.place
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (p?.file == null) {
            BlockCard(Look.colors.income, Modifier.fillMaxWidth(), corner = 32) {
                Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (b.refused) "There is no backup, as you chose" else "If you lose this phone, get everything back", style = Type.say, color = Look.colors.income.on)
                    Text(if (b.refused) "If you lose this phone, everything in this app is gone with it: your goals, your chat and all you told it. You can turn a backup on any time." else "One scrambled file in a place you choose, such as your Google Drive. It holds everything in this app and saves by itself every day. Only a code you keep can open it.", style = Type.body, color = Look.colors.income.soft)
                }
            }
            said?.let { Text(it, style = Type.strong) }
            BigButton("Turn on the backup", onStart)
            Group {
                OpenRow("I have a backup", "Bring it back on this phone", onRestore)
                if (b.open) OpenRow("I don't want a backup", "The app stops asking about it") { ask = Ask("No backup?", "If you lose this phone, everything in this app is gone with it.", "No backup", "Go back", b::refuse) }
            }
            return@Column
        }
        val move = p.app == Backups.PHONE && p.failed == null
        val paint = if (p.failed != null || p.app == Backups.PHONE) Look.colors.bill else Look.colors.income
        BlockCard(paint, Modifier.fillMaxWidth(), corner = 32) {
            Column(Modifier.padding(6.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (b.working) "Saving" else if (p.failed != null) "It couldn't be saved" else "Your backup is on", style = Type.say, color = paint.on)
                Text("${p.name}, ${p.app.at()}. " + (p.saved?.let { "Last saved ${it.words()}." } ?: "Not saved yet.") + (p.checked?.let { " Opened again ${it.words()}, and it was whole." } ?: ""), style = Type.body, color = paint.soft)
                if (p.failed == null) Text("It saves by itself every day, and after every change.", style = Type.body, color = paint.on)
                if (p.failed != null) Text("${p.app.replaceFirstChar(Char::uppercase)} didn't answer on ${p.failed.words()}. Press Save now to try again. If the file was moved or deleted, keep it somewhere else.", style = Type.body, color = paint.on)
                else if (p.app == Backups.PHONE) Text("It's on this phone, so it would be lost with it. Keep it somewhere else to be safe.", style = Type.body, color = paint.on)
            }
        }
        if (move) BigButton("Keep it somewhere else", onStart)
        else BigButton("Save now", { if (!b.working) scope.launch { b.save() } })
        if (code) BlockCard(Look.colors.bill, Modifier.fillMaxWidth(), corner = 32) { CodeKeeper(p.code) { } }
        Group {
            if (!p.proven) OpenRow("Check that you have the code", "Bring it back one time, from where you keep it", onFind)
            if (!code) OpenRow("Show my recovery code", "To save it again somewhere") { scope.launch { if (confirm()) code = true } }
            if (!move) OpenRow("Keep it somewhere else", "Pick another place. The code stays the same.", onStart)
            OpenRow("Bring back a backup", "Replaces what's in the app now", onRestore)
            OpenRow("Turn it off", "The file stays where it is, and the code still opens it") {
                ask = Ask("Turn the backup off?", "Nothing new is saved after this. If you lose this phone, you only have what's in the file now.", "Turn it off", "Keep it on") { scope.launch { b.stop(delete = false); said = "The backup is off. The file is still ${p.app.at()}." } }
            }
            OpenRow("Turn it off and delete the file", "Nothing in the app changes") {
                ask = Ask("Delete your backup?", "If you lose this phone after this, everything in this app is gone with it.", "Delete it", "Keep it") { scope.launch {
                    said = if (b.stop(delete = true)) "The backup is off and its file is deleted." else "The backup is off, but ${p.app} didn't let the app delete the file. It's called ${p.name}. Nobody can open it without your code."
                } }
            }
        }
    }
}
