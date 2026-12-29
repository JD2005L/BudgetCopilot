package io.github.jd2005l.budgetcopilot.bank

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
import io.github.jd2005l.budgetcopilot.ui.BigButton
import io.github.jd2005l.budgetcopilot.ui.BudgetTheme
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.QuietButton
import io.github.jd2005l.budgetcopilot.ui.Type
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val READ = "file read"
private const val BIGGEST = 10 * 1024 * 1024

val Kind.label get() = if (this == Kind.CARD) "credit card" else "chequing"

private class Arrived(val file: BankFile?, val problem: String?, val about: String)

private fun take(ctx: Context, uri: Uri, type: String?, asked: Kind?): Arrived {
    // Only files another app hands over. A plain path could point back inside this app.
    if (uri.scheme != "content") return Arrived(null, "That isn't a file the app can open.", "not a content address")
    val name = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readNBytes(BIGGEST + 1) } ?: throw IOException("nothing there")
    val head = "${hide(name ?: "no name")}, type ${type ?: ctx.contentResolver.getType(uri)}, ${bytes.size} bytes"
    if (bytes.size > BIGGEST) return Arrived(null, "That file is too big to be a list of transactions.", head)
    return try {
        val f = readBankFile(bytes, asked)
        val facts = f.statements.joinToString("; ") { s ->
            "${f.format} read: ${s.entries.size} entries, account ${s.kind ?: "not named"}, balance ${if (s.balance != null) "yes" else "no"}, pending ${s.entries.count { it.pending }}"
        }
        Arrived(f, null, listOf(head, facts, "skipped lines ${f.skipped}", f.notes.joinToString("; ").ifEmpty { "nothing guessed" }, describe(bytes)).joinToString("\n"))
    } catch (e: UnreadableFile) {
        Arrived(null, "The app can't read that kind of file yet. Its layout is noted, so that can be fixed.", "$head\nNOT READ: ${e.message}\n${describe(bytes)}")
    }
}

private fun put(ctx: Context, file: BankFile, asked: Kind): Int {
    var added = 0
    App.instance.money.change { before ->
        file.statements.fold(before) { data, s -> add(data, s.kind ?: asked, s).also { added += it.second }.first }
    }
    return added
}

private fun count(n: Int) = if (n == 1) "1 transaction" else "$n transactions"

/** During a visit a file goes straight to the account the bar is on, and the bar moves on. */
private suspend fun duringVisit(ctx: Context, step: VisitStep, uri: Uri, type: String?) {
    val (words, how) = withContext(Dispatchers.IO) {
        val a = try {
            take(ctx, uri, type, step.kind)
        } catch (e: IOException) {
            Arrived(null, "That file couldn't be opened. Download it again.", "couldn't be opened: ${e.javaClass.simpleName}")
        } catch (e: SecurityException) {
            Arrived(null, "That file couldn't be opened. Download it again.", "couldn't be opened: ${e.javaClass.simpleName}")
        }
        val added = a.file?.let { put(ctx, it, step.kind ?: Kind.CHEQUING) }
        App.instance.money.change { it.copy(check = it.check.copy(files = it.check.files + "${step.name}: ${a.about}\nnew entries: ${added ?: "none"}")) }
        val found = a.file?.statements?.sumOf { it.entries.size }
        (if (found != null) "Got it. ${count(found)}." else a.problem!!) to if (found != null) READ else "file not read"
    }
    val onTheBar = step.wants != null && how == READ
    if (!onTheBar) Toast.makeText(ctx, words, Toast.LENGTH_LONG).show()
    if (step.wants != null) Visit.moveOn(ctx, how, step, if (onTheBar) words else "")
}

@Composable
private fun Sheet(title: String, text: String, buttons: @Composable () -> Unit) {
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
            lifecycleScope.launch {
                duringVisit(this@FileActivity, step, uri, intent.type)
                finish()
            }
            return
        }
        enableEdgeToEdge()
        var arrived by mutableStateOf<Arrived?>(null)
        lifecycleScope.launch {
            arrived = withContext(Dispatchers.IO) {
                try {
                    take(this@FileActivity, uri, intent.type, null)
                } catch (_: IOException) {
                    Arrived(null, "That file couldn't be opened. Nothing was added.", "")
                } catch (_: SecurityException) {
                    Arrived(null, "That file couldn't be opened. Nothing was added.", "")
                }
            }
        }
        setContent {
            BudgetTheme(App.instance.prefs.motion) {
                val a = arrived ?: return@BudgetTheme
                val file = a.file
                if (file == null) Sheet("Not this one", a.problem.orEmpty()) { BigButton("Close", ::finish) }
                else Sheet(
                    "Add ${count(file.statements.sumOf { it.entries.size })}?",
                    "Anything the app already has is left out, so nothing is counted twice.",
                ) {
                    fun put(kind: Kind) {
                        // Read again for the account just named: a card's file can write its signs the other way round.
                        lifecycleScope.launch {
                            val added = withContext(Dispatchers.IO) { put(this@FileActivity, take(this@FileActivity, uri, intent.type, kind).file ?: file, kind) }
                            Toast.makeText(this@FileActivity, if (added == 0) "Nothing new in that file." else "${count(added)} added.", Toast.LENGTH_LONG).show()
                            Visit.front(this@FileActivity)
                            finish()
                        }
                    }
                    if (file.statements.all { it.kind != null }) BigButton("Add them", { put(Kind.CHEQUING) })
                    else Kind.entries.forEach { k -> BigButton("They're from my ${k.label}", { put(k) }) }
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
        setContent {
            BudgetTheme(App.instance.prefs.motion) {
                Sheet(step.say, step.help) {
                    BigButton("Back to the bank", ::finish)
                    if (step.wants != null) QuietButton("It downloaded, but nothing happened", { pick.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth())
                    if (step != VisitStep.SIGN_IN) QuietButton(
                        if (step.wants != null) "It isn't there. Skip it" else "Skip this",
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
}
