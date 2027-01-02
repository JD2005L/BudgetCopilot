package io.github.jd2005l.budgetcopilot.bank

import io.github.jd2005l.budgetcopilot.Notes
import io.github.jd2005l.budgetcopilot.money.Format
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import io.github.jd2005l.budgetcopilot.App
import io.github.jd2005l.budgetcopilot.money.BankFile
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.UnreadableFile
import io.github.jd2005l.budgetcopilot.money.describe
import io.github.jd2005l.budgetcopilot.money.hide
import io.github.jd2005l.budgetcopilot.money.readBankFile
import io.github.jd2005l.budgetcopilot.ui.AmountField
import io.github.jd2005l.budgetcopilot.ui.BigButton
import io.github.jd2005l.budgetcopilot.ui.readTyped
import io.github.jd2005l.budgetcopilot.ui.BudgetTheme
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.QuietButton
import io.github.jd2005l.budgetcopilot.ui.Type
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val READ = "file read"
private const val BLANK = "an empty file"
private const val TWICE = "the same list again"
private const val BIGGEST = 10 * 1024 * 1024

internal class Arrived(val file: BankFile?, val problem: String?, val about: String)

private fun take(ctx: Context, uri: Uri, type: String?, asked: Kind?): Arrived {
    // Only files another app hands over. A plain path could point back inside this app.
    if (uri.scheme != "content") return Arrived(null, "That isn't a file the app can open.", "not a content address")
    val name = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readNBytes(BIGGEST + 1) } ?: throw IOException("nothing there")
    return read(bytes, "${hide(name ?: "no name")}, type ${type ?: ctx.contentResolver.getType(uri)}, ${bytes.size} bytes", asked)
}

/** [head]: how it came, in words that can be shared. */
internal fun read(bytes: ByteArray, head: String, asked: Kind?): Arrived {
    if (bytes.all { it <= 32 }) return Arrived(null, "That file has nothing in it. Try again, or tap No file.", "$head\n$BLANK")
    if (bytes.size > BIGGEST) return Arrived(null, "That file is too big to be a list of transactions.", head)
    return try {
        val f = readBankFile(bytes, asked)
        val facts = f.statements.joinToString("; ") { s ->
            "${f.format} read: ${s.entries.size} entries, account ${s.kind ?: "not named"}, balance ${if (s.balance != null) "yes" else "no"}, pending ${s.entries.count { it.pending }}"
        }
        Notes.add("${f.format} file read, ${f.statements.sumOf { it.entries.size }} transactions, ${f.skipped} lines skipped")
        Arrived(f, null, listOf(head, facts, "skipped lines ${f.skipped}", f.notes.joinToString("; ").ifEmpty { "nothing guessed" }, describe(bytes)).joinToString("\n"))
    } catch (e: UnreadableFile) {
        Notes.add("a file from the bank wasn't read")
        Arrived(null, "The app can't read that kind of file yet. Its layout is noted, so that can be fixed.", "$head\nNOT READ: ${e.message}\n${describe(bytes)}")
    }
}

private class Outcome(val added: Int, val into: List<String>, val ids: List<String>)

/** Files each statement under its account, making a place for one the app hasn't met. */
private fun put(file: BankFile, asked: String?, today: LocalDate? = null): Outcome {
    var added = 0
    val into = mutableListOf<String>()
    val ids = mutableListOf<String>()
    App.instance.money.change { before ->
        added = 0
        into.clear()
        ids.clear()
        file.statements.fold(before) { old, s ->
            val data = if (file.format == Format.OFX && !old.quicken && old.account(place(old, asked, s))?.let { saysTheSame(it.opened(), s) } == true) old.copy(quicken = true) else old
            val ready = if (place(data, asked, s) != null) data else data.withSpace(s.kind ?: Kind.OTHER)
            val id = place(ready, asked, s) ?: return@fold data
            add(ready, id, s, today).also {
                added += it.second
                into += it.first.account(id)!!.called
                ids += id
            }.first
        }.changedSince(before, added, LocalDate.now())
    }
    return Outcome(added, into.distinct(), ids.distinct())
}

private fun count(n: Int) = if (n == 1) "1 transaction" else "$n transactions"

/** What became of a file that was fetched for an account: [words] for the person, [how] for the app, and the accounts it went [into]. */
internal class Landed(val words: String, val how: String, val into: List<String>) {
    val counts get() = how == READ || how == Visit.NO_FILE
    val empty get() = how == BLANK
}

/** Puts it where it belongs, unless it is the list of another account again. */
internal fun land(a: Arrived, asked: Account?, key: String): Landed {
    val money = App.instance.money
    val twice = a.file?.statements?.firstNotNullOfOrNull { alreadyIn(money.data, asked?.id, it) }
    val out = if (twice == null) a.file?.let { put(it, asked?.id, LocalDate.now()) } else null
    money.change { it.copy(check = it.check.copy(files = it.check.files + "$key: ${a.about}\nnew entries: ${out?.added ?: if (twice != null) "none, the same list as ${twice.id}" else "none"}")) }
    val ids = out?.ids.orEmpty()
    return when {
        twice != null -> Landed("That was ${twice.called} again. Open ${asked?.called ?: "the next account"} first.", TWICE, ids)
        out != null && a.file!!.statements.all { it.entries.isEmpty() } -> Landed("No transactions in it. ${out.into.joinToString()} is linked.", Visit.NO_FILE, ids)
        out != null -> Landed("Got it. ${count(a.file!!.statements.sumOf { it.entries.size })}" + (if (asked != null && out.into != listOf(asked.called)) " for ${out.into.joinToString()}" else "") + ".", READ, ids)
        a.about.endsWith(BLANK) -> Landed(a.problem!!, BLANK, ids)
        else -> Landed(a.problem!!, "file not read", ids)
    }
}

/** During a visit a file goes straight to the account the bar is on, and the bar moves on. */
private suspend fun duringVisit(ctx: Context, step: VisitStep, uri: Uri, type: String?) {
    val money = App.instance.money
    val asked = money.data.account(step.account)
    val landed = withContext(Dispatchers.IO) {
        val a = try {
            take(ctx, uri, type, asked?.kind)
        } catch (e: IOException) {
            Arrived(null, "That file couldn't be opened. Download it again.", "couldn't be opened: ${e.javaClass.simpleName}")
        } catch (e: SecurityException) {
            Arrived(null, "That file couldn't be opened. Download it again.", "couldn't be opened: ${e.javaClass.simpleName}")
        }
        land(a, asked, step.key)
    }
    val words = landed.words
    val how = landed.how
    val others = landed.into.takeIf { asked != null && asked.id !in it && money.data.plan.ready }.orEmpty()
    val onTheBar = step.wantsFile && (how == READ || how == TWICE || how == BLANK || how == Visit.NO_FILE)
    if (onTheBar && others.isNotEmpty()) {
        Visit.early(ctx, others, words)
        return
    }
    if (!onTheBar) Toast.makeText(ctx, words, Toast.LENGTH_LONG).show()
    if ((how == TWICE || how == BLANK) && step.wantsFile) Visit.show(ctx, words)
    else if (step.wantsFile) Visit.moveOn(ctx, how, step, if (onTheBar) words else "")
}

@Composable
internal fun Sheet(title: String, text: String, buttons: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(Look.colors.ground).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(title, style = Type.say)
        Text(text, style = Type.body, color = Look.colors.quiet)
        buttons()
    }
}

/** Where Chrome's Open button, or another app's Share, hands a downloaded file over. */
class FileActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data ?: IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        if (uri == null) {
            finish()
            return
        }
        val step = Visit.step
        if (step != null) {
            fun take() = lifecycleScope.launch {
                duringVisit(this@FileActivity, step, uri, intent.type)
                finish()
            }
            if (Visit.fromChrome(this)) {
                take()
                return
            }
            enableEdgeToEdge()
            val to = App.instance.money.data.account(step.account)?.called
            setContent {
                BudgetTheme(App.instance.prefs.motion) {
                    Sheet("Add this file${if (to == null) "" else " to $to"}?", "It didn't come straight from the bank's page in Chrome. If you just opened it yourself, it's fine.") {
                        BigButton("Yes, add it", { take() })
                        QuietButton("Leave it", ::finish, Modifier.fillMaxWidth())
                    }
                }
            }
            return
        }
        enableEdgeToEdge()
        var arrived by mutableStateOf<Arrived?>(null)
        val prefs = App.instance.prefs
        lifecycleScope.launch {
            arrived = withContext(Dispatchers.IO) {
                try {
                    take(this@FileActivity, uri, intent.type, null).also { prefs.lastFile = uri.toString() }
                } catch (_: IOException) {
                    Arrived(null, "That file couldn't be opened. Nothing was added.", "")
                } catch (_: SecurityException) {
                    // After an update, Android opens the app with the file that first opened it, and no longer lets it be read.
                    // Before 0.24.0 nobody noted which file that was.
                    if (uri.toString() == prefs.lastFile || (prefs.lastFile == null && App.instance.money.data.hasEntries)) null else Arrived(null, "That file couldn't be opened. Nothing was added.", "")
                }
            }
            if (arrived == null) {
                Visit.front(this@FileActivity)
                finish()
            }
        }
        setContent {
            BudgetTheme(prefs.motion) {
                val a = arrived ?: return@BudgetTheme
                val file = a.file
                if (file == null) Sheet("Not this one", a.problem.orEmpty()) { BigButton("Close", ::finish) }
                else Sheet(
                    "Add ${count(file.statements.sumOf { it.entries.size })}?",
                    "Anything the app already has is left out, so nothing is counted twice.",
                ) {
                    fun add(into: Account?, kind: Kind?) {
                        // Read again for the account just named: a card's file can write its signs the other way round.
                        lifecycleScope.launch {
                            val out = withContext(Dispatchers.IO) {
                                val known = into?.id ?: kind?.let { k ->
                                    val before = App.instance.money.data.accounts.map { it.id }
                                    App.instance.money.change { it.withSpace(k) }
                                    App.instance.money.data.accounts.first { it.id !in before }.id
                                }
                                put(take(this@FileActivity, uri, intent.type, into?.kind ?: kind).file ?: file, known)
                            }
                            Toast.makeText(this@FileActivity, if (out.added == 0) "Nothing new in that file." else "${count(out.added)} added.", Toast.LENGTH_LONG).show()
                            Visit.front(this@FileActivity)
                            finish()
                        }
                    }
                    val data = App.instance.money.data
                    var another by remember { mutableStateOf(data.accounts.isEmpty()) }
                    if (file.statements.all { it.kind != null || place(data, null, it) != null }) BigButton("Add them", { add(null, null) })
                    else {
                        data.accounts.forEach { a -> BigButton("They're from ${a.called}", { add(a, null) }) }
                        if (another) Kind.entries.forEach { k -> BigButton(if (data.accounts.isEmpty()) k.label else "New: ${k.label}", { add(null, k) }, paint = Look.colors.dark) }
                        else QuietButton("They're from another account", { another = true }, Modifier.fillMaxWidth())
                    }
                    QuietButton("Leave it", ::finish, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** Behind "Stuck?" on the bar. It sits on top of the bank's page, so closing it leaves everything where it was. */
class StuckActivity : ComponentActivity() {
    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val step = Visit.step
        if (uri != null && step != null) lifecycleScope.launch {
            duringVisit(this@StuckActivity, step, uri, null)
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val step = Visit.step
        if (step == null) {
            Visit.front(this)
            finish()
            return
        }
        val account = App.instance.money.data.account(step.account)
        setContent {
            BudgetTheme(App.instance.prefs.motion) {
                var typing by rememberSaveable { mutableStateOf(intent.getBooleanExtra(TYPE, false)) }
                var words by rememberSaveable { mutableStateOf("") }
                var problem by remember { mutableStateOf<String?>(null) }
                if (typing && account != null) Sheet(
                    if (account.kind.owed) "How much is owed on ${account.called}?" else "How much is in ${account.called}?",
                    "Copy the amount the bank shows. That links it, with no download needed. It's fine if it has no transactions.",
                ) {
                    AmountField(if (account.kind.owed) "Amount owed" else "Balance", words, focus = true) { words = it; problem = null }
                    problem?.let { Text(it, style = Type.strong) }
                    BigButton("Link it", {
                        val cents = readTyped(words)
                        if (cents == null) problem = "Type an amount, like 420.50. If it's empty, type 0."
                        else {
                            Visit.noFile(this, step, cents)
                            finish()
                        }
                    })
                    if (step.task == Task.BALANCE) QuietButton("There's a download for it now", { Visit.hasFile(this, step); finish() }, Modifier.fillMaxWidth())
                    QuietButton("Back to the bank", ::finish, Modifier.fillMaxWidth())
                } else Sheet(step.say, step.help) {
                    BigButton("Back to the bank", ::finish)
                    if (step.wantsFile) QuietButton("It downloaded, but nothing happened", { pick.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth())
                    if (step.task == Task.OPEN || step.task == Task.CSV) QuietButton("There's no download for this one", { typing = true }, Modifier.fillMaxWidth())
                    if (step.task != Task.SIGN_IN) QuietButton(
                        if (step.wantsFile) "I can't find it. Skip it" else "Skip this account",
                        {
                            Visit.moveOn(this, Visit.SKIPPED, step)
                            finish()
                        },
                        Modifier.fillMaxWidth(),
                    )
                    QuietButton(
                        "Stop here",
                        {
                            Visit.stop(this)
                            finish()
                        },
                        Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    companion object {
        /** Opens on typing a balance, instead of the help. */
        const val TYPE = "type"
    }
}
