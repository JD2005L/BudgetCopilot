package io.github.jd2005l.budgetcopilot.bank

import android.annotation.SuppressLint
import android.app.Activity
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.util.Base64
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.jd2005l.budgetcopilot.App
import io.github.jd2005l.budgetcopilot.BuildConfig
import io.github.jd2005l.budgetcopilot.ui.AmountField
import io.github.jd2005l.budgetcopilot.ui.BigButton
import io.github.jd2005l.budgetcopilot.ui.BudgetTheme
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.Paint
import io.github.jd2005l.budgetcopilot.ui.QuietButton
import io.github.jd2005l.budgetcopilot.ui.SmallButton
import io.github.jd2005l.budgetcopilot.ui.Type
import io.github.jd2005l.budgetcopilot.ui.readTyped
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The bank's own page inside this app. Only for someone who turned on "Repeat my download", which is experimental and not approved by
 * the bank. They sign in themselves, every time. Once they have shown how to get an account's file, the app taps the same things again
 * with a new start date. In Chrome, Android itself keeps this app away from the page. Here only this code does:
 *  - nothing goes into, or is read from, the bank's sign-in address or a page with a password box ([mayTouch], repeat.js),
 *  - taps are noted after someone pressed "I'm in", and never what was typed,
 *  - a button that could move money is neither noted nor tapped (RISK in repeat.js),
 *  - only the bank's own addresses open, only over https.
 */
class BankPage : ComponentActivity() {
    private enum class At { SIGN_IN, SHOW, REPEAT, BALANCE }
    private enum class Over { NONE, HELP, TYPE }

    @Serializable private class Took(val steps: List<Tap> = emptyList(), val files: List<String> = emptyList())

    private val app get() = App.instance
    private val practice = BuildConfig.PRACTICE_BANK
    private val script by lazy { assets.open("repeat.js").bufferedReader().use { it.readText() } }
    private val lenient = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val today = LocalDate.now()
    private val day = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

    private var web by mutableStateOf<WebView?>(null)
    private var state by mutableStateOf(At.SIGN_IN)
    private var over by mutableStateOf(Over.NONE)
    /** What came of the last thing, above what to do now. */
    private var said by mutableStateOf("")
    private var left by mutableStateOf(listOf<Account>())
    private var balances by mutableStateOf(listOf<Account>())
    private var total = 0
    /** Taps of the account it is on: noted so far, or to be repeated. */
    private val taps = mutableStateListOf<Tap>()
    private var next by mutableStateOf(0)
    private var waited = 0L
    /** Nothing was repeated in this visit yet, so it may not start where the route does. */
    private var fresh = true
    private var changed by mutableStateOf(false)
    private var busy = false
    private val notes = mutableListOf<String>()

    private val now get() = left.firstOrNull()
    private fun route(a: Account?) = app.money.data.routes.find { it.account == a?.id }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val used = app.money.data.accounts.filter { !it.skip }
        left = fetchOrder(used, app.money.data.routes)
        balances = used.filter { it.noFile && it.old(today) }
        total = left.size + balances.size
        if (!app.prefs.repeats || total == 0) {
            finish()
            return
        }
        // No picture of a bank's page in the list of recent apps, and none in a screenshot.
        if (practice.isEmpty()) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        note("opened, ${left.size} to fetch, ${left.count { route(it) != null }} known, desktop ${app.prefs.bankDesktop}")
        toSignIn("")
        setContent { BudgetTheme(app.prefs.motion) { Page() } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    if (over == Over.NONE && !busy) look()
                    delay(if (state == At.SHOW) 200L else STEP_MS)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        keepNotes()
    }

    override fun onDestroy() {
        close()
        super.onDestroy()
    }

    // The page

    @SuppressLint("SetJavaScriptEnabled")
    private fun make(activity: Activity) = WebView(activity).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            if (app.prefs.bankDesktop) userAgentString = asDesktop(userAgentString)
        }
        webViewClient = Client()
        setDownloadListener { url, _, _, type, _ -> download(url, type) }
        loadUrl(practice.ifEmpty { Visit.BANK })
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            if (!r.isForMainFrame || isBank(r.url.scheme, r.url.host, practice)) return false
            note("a link to ${r.url.scheme}://${r.url.host.orEmpty()} was not opened")
            return true
        }

        override fun onPageFinished(v: WebView, url: String) {
            val host = "page on ${Uri.parse(url).host}"
            if (notes.lastOrNull { it.startsWith("page on ") } != host) note(host)
        }

        override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
            if (r.isForMainFrame) note("the page on ${r.url.host} didn't open: ${e.errorCode}")
        }

        override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) {
            if (r.isForMainFrame) note("the page on ${r.url.host} answered ${e.statusCode}")
        }

        override fun onReceivedSslError(v: WebView, h: SslErrorHandler, e: SslError) = h.cancel()
    }

    private suspend fun ask(js: String): String? {
        val w = web ?: return null
        // JSON inside JSON: what comes back is always written as a JSON value, and every answer here is a string.
        return withTimeoutOrNull(4_000) { suspendCancellableCoroutine { c -> w.evaluateJavascript(js) { if (c.isActive) c.resume(it) } } }
            ?.let { runCatching { lenient.decodeFromString<String>(it) }.getOrNull() }
    }

    private fun allowed(): Boolean = web?.url?.let(Uri::parse).let { mayTouch(it?.scheme, it?.host, practice) }

    /** Puts the script into the page that is open, if the app may be there. It answers no by itself to a page with a password box. */
    private suspend fun ready() = allowed() && ask(script) == "ready"

    // What happens

    private suspend fun look() {
        when (state) {
            At.BALANCE -> Unit
            // Signing in is over once the first thing to tap is there. To note taps, someone says so themselves.
            At.SIGN_IN -> if (route(now) != null && ready()) play(signingIn = true)
            At.SHOW -> if (ready()) take() else if (!allowed()) toSignIn("The bank wants you to sign in again.")
            At.REPEAT -> if (ready()) {
                take()
                if (state == At.REPEAT && !busy) play()
            } else if (!allowed()) toSignIn("The bank wants you to sign in again.") else waiting("no answer from the page")
        }
    }

    private suspend fun took() = ask("(window.__repeat.on(true), window.__repeat.take())")?.let { runCatching { lenient.decodeFromString<Took>(it) }.getOrNull() }

    private suspend fun take() {
        val t = took() ?: return
        if (state == At.SHOW) taps += t.steps
        t.files.forEach { file(Base64.decode(it, Base64.DEFAULT), "made by the page") }
    }

    private suspend fun play(signingIn: Boolean = false) {
        val a = now ?: return
        if (next >= taps.size) return waiting("all taps done, and no file came", FILE_MS)
        // The first route of a visit can begin with going back from an account that wasn't opened this time.
        for (i in next..minOf(next + if (fresh) 2 else 0, taps.lastIndex)) {
            val t = taps[i]
            if (t.how == Tap.BACK) {
                if (fresh) continue
                if (web?.canGoBack() == true) web?.goBack()
                return tapped(i)
            }
            val date = if (endsRange(taps, i)) today else a.askFrom(today)
            val answer = ask("window.__repeat.play(${lenient.encodeToString(t)}, '$date', ${waited < PATIENT_MS})")
            if (answer == "done") {
                state = At.REPEAT
                return tapped(i)
            }
            if (answer != null && answer != "not yet") return toShow(answer)
        }
        if (!signingIn) waiting("not found")
    }

    private fun tapped(i: Int) {
        fresh = false
        waited = 0
        next = i + 1
    }

    private suspend fun waiting(why: String, most: Long = GIVE_UP_MS) {
        waited += STEP_MS
        if (waited > most) toShow(why)
    }

    /** The page is another one than it was. From here someone shows it again, and that takes the place of the old way. */
    private suspend fun toShow(why: String) {
        note("stopped at tap ${next + 1} of ${taps.size}: $why" + (taps.getOrNull(next)?.let { ". Looked for: ${it.shared()}" } ?: ""))
        ask("window.__repeat.see()")?.let { runCatching { lenient.decodeFromString<List<String>>(it) }.getOrNull() }?.let { l -> note("there instead: " + l.map(::hideLabel).distinct().joinToString("; ")) }
        while (taps.size > next) taps.removeAt(taps.lastIndex)
        changed = true
        said = "This looks different from last time."
        show()
    }

    /** [done]: the page still shows the account before, and a date on it is not part of the way to this one. */
    private suspend fun show(done: Boolean = false) {
        ask("window.__repeat.clear($done)")
        waited = 0
        state = At.SHOW
    }

    private fun toSignIn(why: String) {
        said = why
        state = At.SIGN_IN
        begin()
    }

    /** Gets ready for the account that is next. */
    private fun begin() {
        taps.clear()
        next = 0
        waited = 0
        changed = false
        if (state == At.SIGN_IN) fresh = true
        route(now)?.let { taps += it.taps }
    }

    private fun imIn() = lifecycleScope.launch {
        if (!ready()) {
            said = "This is still the page for signing in."
            return@launch
        }
        said = ""
        if (now == null) state = At.BALANCE
        else if (route(now) != null) state = At.REPEAT
        else show()
    }

    /** On to the next account, once this one is dealt with. */
    private fun onward(news: String) {
        said = news
        left = left.drop(1)
        begin()
        when {
            now != null -> lifecycleScope.launch { if (route(now) != null) state = At.REPEAT else show(done = true) }
            balances.isNotEmpty() -> state = At.BALANCE
            else -> done()
        }
    }

    private fun done() {
        note("done")
        keepNotes()
        Visit.stop(this)
        finish()
    }

    private suspend fun file(bytes: ByteArray, how: String) {
        val a = now ?: return
        if (busy) return
        busy = true
        val showed = state == At.SHOW
        // A file can be here before the tap that asked for it was picked up.
        if (showed && ready()) took()?.let { taps += it.steps }
        val got = withContext(Dispatchers.IO) { land(read(bytes, "$how, ${bytes.size} bytes", a.kind), a, "${Task.CSV} ${a.id}") }
        busy = false
        note("a file came, $how: ${got.how}, after ${if (showed) taps.size else next} taps")
        // The file says itself whose it is. Then the way there is that account's way.
        val whose = if (got.counts && a.id !in got.into) got.into.firstOrNull() else a.id
        if (got.counts && showed && whose != null) app.money.change { it.routed(Route(whose, taps.toList())) }
        keepNotes()
        if (got.counts && whose != a.id) {
            app.money.change { d -> if (showed) d else d.copy(routes = d.routes.filter { it.account != a.id }) }
            left = left.filter { it.id == a.id || it.id != whose }
            taps.clear()
            said = "${got.words} Now ${a.called}."
            show(done = true)
        } else if (got.counts) onward(got.words)
        // Nothing new since the last time can be a file with nothing in it.
        else if (got.empty && !showed) onward("Nothing new in ${a.called}.")
        else {
            said = got.words
            if (!showed) {
                taps.clear()
                show()
            }
        }
    }

    private fun download(url: String, type: String?) {
        if (state != At.SHOW && state != At.REPEAT) return
        // The page made that one itself, and the script hands it over.
        if (url.startsWith("blob:")) return
        lifecycleScope.launch {
            if (url.startsWith("data:")) {
                file(runCatching { if (";base64," in url) Base64.decode(url.substringAfter(','), Base64.DEFAULT) else Uri.decode(url.substringAfter(',')).toByteArray() }.getOrDefault(ByteArray(0)), "inside the link")
                return@launch
            }
            val u = Uri.parse(url)
            if (!mayTouch(u.scheme, u.host, practice)) return@launch note("a file from ${u.host} was left alone")
            val agent = web?.settings?.userAgentString
            val cookies = CookieManager.getInstance().getCookie(url)
            val bytes = withContext(Dispatchers.IO) { runCatching { fetch(url, agent, cookies) } }
            bytes.fold({ file(it, "from ${u.host}, type $type") }) {
                note("the file couldn't be fetched: ${hideLabel(it.message.orEmpty().take(40))}")
                said = "The bank didn't hand that file over here."
                over = Over.HELP
            }
        }
    }

    /** The file the bank just offered, asked for the way the page itself would. */
    private fun fetch(url: String, agent: String?, cookies: String?): ByteArray = (URL(url).openConnection() as HttpURLConnection).run {
        instanceFollowRedirects = false
        connectTimeout = 15_000
        readTimeout = 30_000
        agent?.let { setRequestProperty("User-Agent", it) }
        cookies?.let { setRequestProperty("Cookie", it) }
        if (responseCode != 200) throw IllegalStateException("answer $responseCode")
        inputStream.use { it.readNBytes(5_000_000) }
    }

    private fun note(s: String) { notes += s }

    private fun keepNotes() {
        if (notes.isEmpty()) return
        val l = notes.toList()
        notes.clear()
        app.money.change { it.copy(check = it.check.copy(repeated = (it.check.repeated + l).takeLast(120))) }
    }

    /** What signs someone in goes. What lets the bank recognize the phone stays, so that it asks for a code less often, until this is turned off. */
    private fun close() {
        web?.run { stopLoading(); loadUrl("about:blank"); clearHistory(); clearCache(true); destroy() }
        if (web != null) CookieManager.getInstance().removeSessionCookies(null)
        web = null
    }

    private fun inChrome() = lifecycleScope.launch {
        note("went on in Chrome")
        keepNotes()
        Visit.begin()
        Visit.open(this@BankPage, chrome = true)
        finish()
    }

    // What is on screen

    private fun back() {
        val w = web
        when {
            over != Over.NONE -> over = Over.NONE
            w?.canGoBack() == true && state != At.REPEAT -> {
                if (state == At.SHOW) taps += Tap(Tap.BACK)
                w.goBack()
            }
            else -> over = Over.HELP
        }
    }

    @Composable
    private fun Page() {
        BackHandler { back() }
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().background(Look.colors.ground).statusBarsPadding().imePadding()) {
                AndroidView({ make(this@BankPage).also { web = it } }, Modifier.weight(1f).fillMaxWidth())
                Bar()
            }
            when (over) {
                Over.NONE -> Unit
                Over.HELP -> HelpOver()
                Over.TYPE -> TypeOver()
            }
        }
    }

    @Composable
    private fun Bar() {
        val c = Look.colors.main
        val a = now
        val at = total - left.size - balances.size + 1
        val kind = if (app.money.data.quicken) "Quicken (QFX)" else "CSV"
        val (say, more) = when (state) {
            At.SIGN_IN -> "Sign in the way you always do" to if (a != null && route(a) != null) "Then hands off: the app taps the rest." else "The app leaves this page alone. Press the button once you see your accounts."
            At.SHOW -> (if (changed) "Show me once more: get the file for ${a?.called}" else "Show me: ${if (at == 1) "tap" else "go back, then tap"} ${a?.name}, then Download, $kind") to
                (taps.lastOrNull()?.let { "${taps.size}. ${it.say()}" } ?: if (a != null && a.entries.isNotEmpty()) "If it asks for dates: from ${a.askFrom(today).format(day)}." else "If it asks for dates: the longest.")
            At.REPEAT -> "Getting ${a?.called}" to if (next >= taps.size) "Waiting for the file." else "${next + 1} of ${taps.size}. ${taps[next].say()}"
            At.BALANCE -> "Look up ${balances.firstOrNull()?.called}, then type its balance" to "There was nothing to download for this one."
        }
        Column(
            Modifier.fillMaxWidth().background(c.fill).navigationBarsPadding().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.45f).dp).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("$said ${if (total > 1) "$at of $total" else ""}".trim(), style = Type.small, color = c.soft)
                Text(say, style = Type.strong, color = c.on)
                Text(more, style = Type.small, color = c.soft)
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SmallButton(if (state == At.REPEAT) "Stop" else "Stuck?", { over = Over.HELP }, Paint(c.fill, c.on, c.soft))
                when (state) {
                    At.SIGN_IN -> SmallButton("I'm in", { imIn() })
                    At.SHOW -> if (a != null && a.entries.isEmpty()) SmallButton("No file", { over = Over.TYPE })
                    At.BALANCE -> SmallButton("Type it", { over = Over.TYPE })
                    At.REPEAT -> Unit
                }
            }
        }
    }

    @Composable
    private fun HelpOver() {
        val a = now
        Sheet(
            when (state) { At.SIGN_IN -> "Signing in"; At.REPEAT -> "Paused"; At.SHOW -> "Showing it once"; At.BALANCE -> "Typing a balance" },
            when (state) {
                At.SIGN_IN -> "This is Scotiabank's own page. The app puts nothing into it and reads nothing from it. If it sends you a code, type it in as usual. If the page doesn't work here, Chrome always does."
                At.REPEAT -> "Nothing is tapped while this is open. Everything that came in so far is kept."
                At.SHOW -> "Get the file the way you would by hand. The app remembers what you tap, never what you type. Look near the top of the transactions for Download, Export or an arrow pointing down. Not there? The desktop page may have it."
                At.BALANCE -> "Copy the amount the bank shows for it."
            },
        ) {
            BigButton("Back to the bank", { over = Over.NONE })
            if (state == At.REPEAT) QuietButton("Let me show it again", { over = Over.NONE; lifecycleScope.launch { taps.clear(); changed = true; said = ""; show() } }, Modifier.fillMaxWidth())
            if (state == At.SHOW && taps.isNotEmpty()) QuietButton("I tapped the wrong things. Forget them", { over = Over.NONE; lifecycleScope.launch { taps.clear(); said = "Forgotten."; show() } }, Modifier.fillMaxWidth())
            if (state == At.SHOW && a != null) QuietButton("There's no download for this one", { over = Over.TYPE }, Modifier.fillMaxWidth())
            if (state != At.SIGN_IN) QuietButton("Skip ${(if (state == At.BALANCE) balances.first() else a)?.called}", { over = Over.NONE; skip() }, Modifier.fillMaxWidth())
            if (state == At.SIGN_IN || state == At.SHOW) QuietButton(if (app.prefs.bankDesktop) "Go back to the phone page" else "Show the desktop page", {
                app.prefs.bankDesktop = !app.prefs.bankDesktop
                over = Over.NONE
                web?.run { settings.userAgentString = if (app.prefs.bankDesktop) asDesktop(WebSettings.getDefaultUserAgent(this@BankPage)) else null; reload() }
            }, Modifier.fillMaxWidth())
            QuietButton("Use Chrome this time", { inChrome() }, Modifier.fillMaxWidth())
            QuietButton("Stop here", { done() }, Modifier.fillMaxWidth())
        }
    }

    private fun skip() {
        if (state == At.BALANCE) nextBalance("") else {
            note("skipped one")
            onward("Skipped.")
        }
    }

    private fun nextBalance(news: String) {
        said = news
        balances = balances.drop(1)
        if (balances.isEmpty()) done()
    }

    @Composable
    private fun TypeOver() {
        val a = (if (state == At.BALANCE) balances.firstOrNull() else now) ?: return
        var words by rememberSaveable(a.id) { mutableStateOf("") }
        var problem by rememberSaveable(a.id) { mutableStateOf("") }
        Sheet(if (a.kind.owed) "How much is owed on ${a.called}?" else "How much is in ${a.called}?", "Copy the amount the bank shows. That links it, with no download needed.") {
            AmountField(if (a.kind.owed) "Amount owed" else "Balance", words, focus = true) { words = it; problem = "" }
            if (problem.isNotEmpty()) Text(problem, style = Type.strong)
            BigButton("Link it", {
                val cents = readTyped(words)
                if (cents == null) problem = "Type an amount, like 420.50. If it's empty, type 0."
                else {
                    over = Over.NONE
                    app.money.change { it.nothingIn(a.id, today).balanceIs(a.id, cents, today) }
                    if (state == At.BALANCE) nextBalance("${a.called} is linked.") else onward("${a.called} is linked.")
                }
            })
            if (state == At.BALANCE) QuietButton("There's a download for it now", {
                over = Over.NONE
                app.money.change { d -> d.copy(accounts = d.accounts.map { if (it.id == a.id) it.copy(noFile = false) else it }) }
                balances = balances.drop(1)
                left = listOf(a)
                begin()
                lifecycleScope.launch { show() }
            }, Modifier.fillMaxWidth())
            QuietButton("Back to the bank", { over = Over.NONE }, Modifier.fillMaxWidth())
        }
    }

    companion object {
        private const val STEP_MS = 700L
        /** How long the exact thing is waited for before the nearest match will do, how long for anything, and how long for a file. */
        private const val PATIENT_MS = 8_000L
        private const val GIVE_UP_MS = 25_000L
        private const val FILE_MS = 40_000L

        /** What Chrome's own "Desktop site" does. */
        internal fun asDesktop(agent: String) = agent.replace(Regex("\\(Linux; Android[^)]*\\)"), "(X11; Linux x86_64)").replace(" Mobile ", " ").replace(Regex(" Version/[\\d.]+"), "")

        /** Turns it off and leaves nothing of it: the taps, and what the bank's page keeps on the phone to recognize it. */
        fun forget() {
            App.instance.money.change { it.copy(routes = emptyList()) }
            CookieManager.getInstance().run { removeAllCookies(null); flush() }
            WebStorage.getInstance().deleteAllData()
        }
    }
}
