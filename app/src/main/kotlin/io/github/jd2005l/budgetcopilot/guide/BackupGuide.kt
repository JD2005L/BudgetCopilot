package io.github.jd2005l.budgetcopilot.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.backup.Backups
import io.github.jd2005l.budgetcopilot.backup.Code
import io.github.jd2005l.budgetcopilot.backup.Had
import io.github.jd2005l.budgetcopilot.backup.codeFromPasswords
import io.github.jd2005l.budgetcopilot.backup.copyCode
import io.github.jd2005l.budgetcopilot.backup.keepInPasswords
import io.github.jd2005l.budgetcopilot.backup.printCode
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.SmallButton
import io.github.jd2005l.budgetcopilot.ui.Pick
import io.github.jd2005l.budgetcopilot.ui.Type
import io.github.jd2005l.budgetcopilot.ui.words
import io.github.jd2005l.budgetcopilot.ui.WordField
import kotlinx.coroutines.launch

const val BACKUP = "backup"
const val RESTORE = "restore"
const val FIND_CODE = "find-code"

@Composable
private fun Ticks(lines: List<Pair<String, Boolean>>) {
    val c = Look.colors.income
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        lines.forEach { (what, kept) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(if (kept) Icons.check else Icons.close, if (kept) "In the backup" else "Not in the backup", Modifier.size(28.dp), tint = c.on)
                Text(what, style = Type.lead, color = c.on)
            }
        }
    }
}

/** The code in big groups of five, five lines at most, so that it can be read aloud or copied by hand. */
@Composable
internal fun CodeText(code: String) {
    SelectionContainer {
        Text(
            Code.show(code).split("-").chunked(2).joinToString("\n") { it.joinToString("  ") },
            style = Type.title.copy(fontFamily = FontFamily.Monospace), color = Look.colors.bill.on,
        )
    }
}

/** Every way to keep the code. [onKept] is told once one of them worked. */
@Composable
internal fun CodeKeeper(code: String, onKept: () -> Unit) {
    val activity = activityOf()
    val scope = rememberCoroutineScope()
    val c = Look.colors.bill
    var said by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CodeText(code)
        SmallButton("Save to my passwords", {
            scope.launch {
                keepInPasswords(activity, code).let {
                    if (it.done) onKept()
                    if (it.words != null) said = it.words
                }
            }
        })
        SmallButton("Print it, or save it as a PDF", {
            printCode(activity, code)
            onKept()
        })
        SmallButton("Copy it", {
            copyCode(activity, code)
            onKept()
            said = "Copied. Now paste it somewhere you'd find it without this phone."
        })
        said?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong, color = c.on) }
    }
}

/** A code counts as kept once it has been brought back. Copied isn't pasted, and a print can be cancelled. */
private fun findStep(b: Backups, moving: () -> Boolean): Step {
    var typed by mutableStateOf("")
    return Step(
        "find",
        Block.BILL,
        { "Can you find the code again?" },
        { "Look where you put it, and bring it back one time. On a new phone it's the only way in." },
        {
            val activity = activityOf()
            val scope = rememberCoroutineScope()
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                var none by remember { mutableStateOf(false) }
                SmallButton("Get it from my passwords", { scope.launch { codeFromPasswords(activity).let { if (it != null) typed = it; none = it == null } } })
                if (none) Text("Nothing was picked there. You can type it instead.", style = Type.strong, color = Look.colors.bill.on)
                WordField("Recovery code", typed, "Or type its last five signs") { typed = it }
            }
        },
        { "That's it" },
        act = {
            if (b.prove(typed)) Done.Next
            else if (typed.isBlank()) Done.Problem("Get it from your passwords, or type the last five letters and digits of it.")
            else Done.Problem("That isn't the code of this backup. You can see the right one in Settings, under Backup, and save it again.")
        },
        skip = "Later",
        notNeeded = { moving() || b.place?.proven == true },
        wordsFirst = true,
        help = Help("Copying a code isn't the same as having it. This makes sure it's really somewhere.", "Not there? Go to Settings, Backup, Show my recovery code, and save it again. Later means the app asks another day."),
    )
}

/** For a backup that is on, with a code nobody has brought back yet. */
fun findCodeGuide(b: Backups) = Guide(FIND_CODE, "finding your recovery code", listOf(findStep(b) { false }))

/** Turning the backup on: what it is, the code, and where to keep the file. */
fun backupGuide(b: Backups, pickPlace: suspend () -> Done): Guide {
    val moving = b.before != null
    var kept = moving
    fun placed() = b.place?.file.let { it != null && it != b.before }
    return Guide(
        BACKUP,
        "turning on the backup",
        listOf(
            Step(
                "what",
                Block.IN,
                { "If you lose this phone, get everything back." },
                { "One scrambled file, kept where you choose. It saves by itself every day, and after every change." },
                { Ticks(listOf("Transactions, balances and bills" to true, "Goals, your TFSA and RESP" to true, "Your chat with ChatGPT" to true, "Every setting, and all you told the app" to true, "Your ChatGPT sign-in. You sign in again." to false)) },
                { "Next" },
                skip = "No backup",
                onSkip = b::refuse,
                skipEnds = true,
                notNeeded = { moving },
                help = Help("Everything in this app is only on this phone. Without a backup it would be gone with the phone.", "Press the X to do it later: the app asks again. No backup means it stops asking, and you can still turn it on in Settings."),
            ),
            Step(
                "code",
                Block.BILL,
                { "This is your recovery code. Save it now." },
                { "It opens the backup on a new phone. Nobody else has it, and without it nobody can open the file, not even you." },
                { CodeKeeper(remember { b.code() }) { kept = true } },
                { "It's saved" },
                act = { if (kept) Done.Next else Done.Problem("Save it first, with one of the three buttons. It takes one tap.") },
                notNeeded = { moving },
                wordsFirst = true,
                help = Help(
                    "The file can only be opened with this code. That's what keeps it private wherever you put it.",
                    "Save to my passwords is the easiest: your phone fills it in later. You can see the code again in Settings, under Backup, for as long as you have this phone.",
                ),
            ),
            Step(
                "place",
                Block.MAIN,
                { "Pick where to keep it. Google Drive is a good place." },
                { "Your phone shows its own list of places. This app gets that one file and nothing else in your Drive." },
                {
                    val c = Look.colors.main
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        listOf("Tap the three lines at the top left", "Tap Drive, then My Drive", "Tap Save at the bottom").forEachIndexed { i, t ->
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text("${i + 1}", style = Type.title, color = c.soft)
                                Text(t, style = Type.lead, color = c.on)
                            }
                        }
                        (if (b.working) "Saving the first backup" else b.trouble)?.let { Text(it, style = Type.strong, color = c.on) }
                    }
                },
                { if (b.working) "Saving" else "Pick a place" },
                act = { if (placed()) Done.Next else pickPlace() },
                doneWhen = { placed() },
                help = Help(
                    "It has to be somewhere other than this phone, or it would be lost together with it.",
                    "No Drive in the list? Open the Drive app once and sign in, then press Pick a place again. Any other place that isn't this phone works too.",
                ),
            ),
            findStep(b) { moving },
            Step(
                "done",
                Block.IN,
                { "Your backup is on." },
                {
                    if (b.place?.app == Backups.PHONE) "It's saved, but on this phone, so it would be lost with it. In Settings, under Backup, you can move it."
                    else "It's in ${b.place?.app ?: "its place"}, and it was opened once to make sure it works. From now on it saves by itself every day. You don't have to do anything."
                },
                { BigIcon(Icons.check, Look.colors.income) },
                { "Done" },
                help = Help("The backup was written, read back and opened with your code.", "It's all in Settings, under Backup: when it was last saved, your code, and how to turn it off."),
            ),
        ),
    )
}

/** Bringing a backup back, usually on a new phone. */
fun restoreGuide(b: Backups, hasSome: () -> Boolean, pickFile: suspend () -> Done): Guide {
    var typed by mutableStateOf("")
    var back = false
    /** The day to bring back, once there is a choice. */
    var which by mutableStateOf<Long?>(null)
    fun days() = which != null && b.inside != null
    return Guide(
        RESTORE,
        "bringing back your backup",
        listOf(
            Step(
                "find",
                Block.MAIN,
                { "Let's find your backup." },
                { "It's called ${Backups.FILE_NAME}. If you kept it in Drive, tap the three lines at the top left, then Drive." },
                {
                    val c = Look.colors.main
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        BigIcon(Icons.down, c)
                        (if (b.working) "Opening it" else b.trouble)?.let { Text(it, style = Type.strong, color = c.on) }
                    }
                },
                { if (b.found != null) "Next" else "Find it" },
                act = { if (b.found != null) Done.Next else pickFile() },
                doneWhen = { b.found != null },
                help = Help("It opens your phone's list of files. This app gets only the one you pick.", "Not in Drive? Sign in to the Drive app with the Google account you used before, then press Find it again."),
            ),
            Step(
                "code",
                Block.BILL,
                { if (days()) "Which day do you want back?" else "Now your recovery code." },
                { if (days()) "The newest is right for nearly everyone. Pick an earlier one only if something went wrong after it." else if (hasSome()) "What's in the app now will be replaced by the backup." else "Big or small letters and the dashes don't matter." },
                {
                    val activity = activityOf()
                    val scope = rememberCoroutineScope()
                    if (days()) {
                        val all = b.inside?.let { listOf(it) + it.older }.orEmpty()
                        Pick(all.map { it.made }, which ?: all.first().made, { it.words() }, { m -> if (m == all.first().made) "The newest" else null }) { which = it }
                    } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        WordField("Recovery code", typed, "Type or paste it") { typed = it }
                        var none by remember { mutableStateOf(false) }
                        SmallButton("Get it from my passwords", { scope.launch { codeFromPasswords(activity).let { if (it != null) typed = it; none = it == null } } })
                        if (none) Text("Nothing was picked there. You can type or paste the code.", style = Type.strong, color = Look.colors.bill.on)
                    }
                },
                { if (b.inside == null) "Open it" else "Bring it back" },
                act = {
                    val code = Code.read(typed)
                    when {
                        back && b.found == null -> Done.Next
                        b.found == null -> Done.Problem("Go back one step and pick the backup again.")
                        code == null -> Done.Problem("That isn't the whole code, or one sign is off. It has five groups of five letters and digits.")
                        else -> {
                            // Opened, and with earlier days in it: the same step then asks which one.
                            val opened = if (b.inside == null) b.unlock(code) else Done.Next
                            if (opened != Done.Next) opened
                            else if (which == null && b.inside?.older?.isNotEmpty() == true) Done.Stay.also { which = b.inside?.made }
                            else b.restore(code, which).also { back = it == Done.Next }
                        }
                    }
                },
                wordsFirst = true,
                help = Help("Only this code opens the backup. It keeps how things were on a few earlier days too, and all of them stay in the file.", "Look in your password manager under BudgetCopilot backup, or for the page you printed. Without the code it can't be opened. Then start fresh with an import: the bank has your transactions."),
            ),
            Step(
                "done",
                Block.IN,
                { "Everything is back." },
                { (if (b.on) "The same file goes on as your backup." else "The backup isn't on for this phone yet. The app asks you about it next.") + if (Had.CHATGPT in b.again) " Next, sign in to ChatGPT again. A backup never holds that sign-in." else "" },
                { BigIcon(Icons.check, Look.colors.income) },
                { if (Had.CHATGPT in b.again) "Sign in to ChatGPT" else "Show me" },
                help = Help("Your transactions, goals, chat and settings are in the app again.", "Some things only a phone can allow, such as reading bank alerts. If you had them on, the home screen asks about each one."),
            ),
        ),
    )
}
