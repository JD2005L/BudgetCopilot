package io.github.jd2005l.budgetcopilot.bank

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.compose.ui.graphics.toArgb
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsServiceConnection
import androidx.browser.customtabs.CustomTabsSession
import io.github.jd2005l.budgetcopilot.App
import io.github.jd2005l.budgetcopilot.BuildConfig
import io.github.jd2005l.budgetcopilot.MainActivity
import io.github.jd2005l.budgetcopilot.Nudges
import io.github.jd2005l.budgetcopilot.R
import io.github.jd2005l.budgetcopilot.guide.Done
import io.github.jd2005l.budgetcopilot.ui.Colours
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class Task { SIGN_IN, OPEN, CSV, OFX, BALANCE }

/** One thing to do on the bank's page. The bar shows [say]; [help] is behind "Stuck?". */
data class VisitStep(
    val task: Task, val account: String?, val say: String, val help: String,
    /** For a later visit: the first day that is still missing, in case the bank asks. */
    val from: LocalDate? = null,
    /** An account that had a file before. It isn't asked again whether there is one. */
    val sure: Boolean = false,
) {
    /** Holds no name someone typed, so it can go on the results page. */
    val key get() = if (account == null) task.name else "$task $account"

    /** A download moves the bar on by itself. */
    val wantsFile get() = task == Task.CSV || task == Task.OFX
}

/** Signing in, then each account in turn. The second kind of file is asked for at one account, until it is known to say the same. From then on it is the only one. */
fun visitSteps(accounts: List<Account>, quicken: Boolean = false): List<VisitStep> = buildList {
    add(VisitStep(Task.SIGN_IN, null, "Sign in the way you always do", "This is Scotiabank's own page in Chrome. BudgetCopilot can't see what you type there. If the bank sends you a code, type it in as usual."))
    val first = accounts.find { !it.noFile }
    accounts.forEachIndexed { i, a ->
        val it = a.name + (a.nick?.let { n -> ", your $n" } ?: "")
        add(VisitStep(Task.OPEN, a.id, if (i == 0) "Tap $it" else "Go back, then tap $it", "You want the page of this one account. The bank may call it something else. If you don't have it, skip it. If it lists nothing, that's fine: tap Done."))
        if (a.noFile) add(VisitStep(Task.BALANCE, a.id, "Tap Type it, and copy the balance", "Last time there was nothing to download for this one, so its balance is enough. If the page has a Download now, tap Type it: the way to use it is there."))
        else if (quicken) add(VisitStep(Task.CSV, a.id, "Tap Download, pick Quicken (QFX), then Open", "If QFX isn't on the list, pick CSV. That works too. $DOWNLOAD_HELP"))
        else add(VisitStep(Task.CSV, a.id, "Tap Download, pick CSV, then Open", DOWNLOAD_HELP))
        if (a === first && !quicken) add(VisitStep(Task.OFX, a.id, "Again: pick Quicken (QFX) if it's listed", QUICKEN_HELP))
    }
}

private const val AGAIN = 14L
private val day = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

/** What the bank is still to be asked for. A few days twice does no harm: what the app already has is left out. */
internal fun Account.missingFrom(today: LocalDate): LocalDate? {
    val last = checked ?: entries.maxOfOrNull { it.day } ?: return null
    return LocalDate.ofEpochDay(minOf(last - 3, gapFrom?.takeIf { it > today.toEpochDay() - 60 } ?: last))
}

/** Its balance was typed long enough ago to ask for it again. */
internal fun Account.old(today: LocalDate) = today.toEpochDay() - maxOf(checked ?: 0, balanceDay ?: 0) !in 1..AGAIN

/**
 * Every visit after the first. All of it has been done before, so each account is one line on the bar: nothing to press in between,
 * because the file that arrives moves it on. A balance that was typed not long ago isn't asked for again.
 */
fun laterSteps(accounts: List<Account>, quicken: Boolean, today: LocalDate): List<VisitStep> {
    val asked = accounts.filter { !it.noFile || it.old(today) }.ifEmpty { accounts }
    val first = asked.find { !it.noFile }
    return buildList {
        asked.forEachIndexed { i, a ->
            val tap = if (i == 0) "Sign in, tap ${a.name}" else "Go back, tap ${a.name}"
            val from = a.missingFrom(today)
            val sure = a.entries.isNotEmpty()
            if (a.noFile) add(VisitStep(Task.BALANCE, a.id, "$tap, then Type it", "There was nothing to download for this one, so its balance is enough. Tap Type it, and copy what the bank shows. If the page has a Download now, tap Type it: the way to use it is there."))
            else add(VisitStep(Task.CSV, a.id, "$tap, then Download, ${if (quicken) "QFX" else "CSV"} and Open", (if (quicken) "QFX is Quicken on some lists. If it isn't there, CSV works too. " else "") + (if (sure) "" else LONGEST) + LOOK_FOR_IT, from, sure))
            if (a === first && !quicken) add(VisitStep(Task.OFX, a.id, "Again: pick Quicken (QFX) if it's listed", QUICKEN_HELP, from, sure))
        }
    }
}

/** What the small line on the bar says about dates. */
fun VisitStep.dates() = when {
    task != Task.CSV && task != Task.OFX -> ""
    from != null -> "If it asks for dates: from ${from.format(day)}."
    else -> "If it asks for dates: the longest."
}

/** What comes after [was], or after everything about its account. An account that turned out to have no download has other steps than before. */
fun stepAfter(steps: List<VisitStep>, was: VisitStep, wholeAccount: Boolean): VisitStep? {
    val at = if (wholeAccount && was.account != null) steps.indexOfLast { it.account == was.account }
        else steps.indexOfFirst { it.key == was.key }.takeIf { it >= 0 } ?: steps.indexOfLast { it.account == was.account }
    return if (at < 0) null else steps.getOrNull(at + 1)
}

private const val LONGEST = "If it asks for dates, choose the longest it offers: a few months shows which bills and pay come back. "
private const val LOOK_FOR_IT =
    "No Download anywhere? Some accounts don't have one. Tap No file, and type the balance instead. Otherwise, look near the top of the transactions for Download, Export or an arrow pointing down. If it isn't there, press the three dots at the top right of Chrome, tick Desktop site, and look again. If your phone asks which app opens the file, choose BudgetCopilot. If Chrome shows its list of downloads instead of Open, tap the one at the top."
private val DOWNLOAD_HELP = "$LOOK_FOR_IT $LONGEST".trim()
private const val QUICKEN_HELP =
    "Some banks also offer a file for Quicken or Money, called QFX or OFX. It says more than a CSV does. If it isn't on the list, skip this: that is worth knowing too."

/**
 * The trip through the bank's own site. The page is in Chrome, where this app can't see or touch it;
 * the app only draws the bar underneath and is handed a file when someone taps Open. The other way is [BankPage].
 */
object Visit {
    /** Opening this in Chrome is all the app does with it. A practice build can point somewhere else. */
    internal const val BANK = "https://www.scotiaonline.scotiabank.com/"
    private const val CHROME = "com.android.chrome"
    private const val LASTS_MS = 2 * 60 * 60_000L

    private val app get() = App.instance
    private var session: CustomTabsSession? = null

    /** What came of the last step, shown on the bar so nothing has to cover it. */
    private var said = ""
    private val main = MainScope()
    private var link: CustomTabsServiceConnection? = null

    private val later get() = app.money.data.plan.ready
    private val steps get() = app.money.data.let { d ->
        val used = d.accounts.filter { !it.skip }
        if (later) laterSteps(used, d.quicken, LocalDate.now()) else visitSteps(used, d.quicken)
    }

    /** The step the bar is on, or null when no visit is under way. */
    val step: VisitStep?
        get() = app.prefs.visitStep?.let { at -> steps.find { it.key == at } }
            ?.takeIf { System.currentTimeMillis() - app.prefs.visitAt in 0..LASTS_MS }

    val finished get() = app.prefs.visitStep == OVER

    fun begin() {
        app.prefs.visitStep = null
        app.money.change { it.copy(check = Check()) }
    }

    /** Whether it was Chrome that handed something over. Another app could do it at the same moment. */
    fun fromChrome(activity: Activity) = activity.run {
        // What the sender says about itself goes first otherwise, and Chrome names the page. Without it, this is what Android saw.
        intent.removeExtra(Intent.EXTRA_REFERRER)
        intent.removeExtra(Intent.EXTRA_REFERRER_NAME)
        referrer
    }?.let { it.scheme == "android-app" && it.host == CHROME } == true

    /** [chrome]: there, even when the app repeats the taps in a page of its own ([BankPage]). */
    suspend fun open(activity: Activity, chrome: Boolean = false): Done {
        if (app.prefs.repeats && !chrome) {
            activity.startActivity(Intent(activity, BankPage::class.java))
            return Done.Stay
        }
        if (step == null) go(steps.first())
        connect(activity) ?: return Done.Problem("This part needs Chrome, and it isn't answering. Open Chrome once, then try again.")
        val colours = CustomTabColorSchemeParams.Builder().setToolbarColor(palette(activity).main.fill.toArgb()).build()
        CustomTabsIntent.Builder(session)
            .setDefaultColorSchemeParams(colours)
            .setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .setSecondaryToolbarViews(bar(activity), BUTTONS, taps(activity))
            .build()
            .apply { intent.setPackage(CHROME) }
            .launchUrl(activity, Uri.parse(BuildConfig.PRACTICE_BANK.ifEmpty { BANK }))
        return Done.Stay
    }

    /** Notes how the step went and moves the bar on, or comes back to the app after the last one. */
    fun moveOn(ctx: Context, how: String, from: VisitStep? = step, news: String = "") {
        val was = from ?: return
        val took = (System.currentTimeMillis() - app.prefs.visitAt) / 1000
        app.money.change { it.copy(check = it.check.copy(steps = it.check.steps + (was.key to "$how, $took s"))) }
        var next = stepAfter(steps, was, wholeAccount = how == NO_FILE || (was.task == Task.OPEN && how == SKIPPED))
        // Fetched out of turn.
        while (next != null && app.money.data.check.steps[next.key]?.startsWith(EARLY) == true) next = stepAfter(steps, next, wholeAccount = false)
        if (next == null) {
            stop(ctx)
            return
        }
        go(next)
        show(ctx, news)
    }

    /** Nothing to download for it: it is linked with the balance that was typed, if there was one. */
    fun noFile(ctx: Context, from: VisitStep, cents: Long?) {
        val a = from.account?.let(app.money.data::account) ?: return
        val today = LocalDate.now()
        app.money.change { d -> d.nothingIn(a.id, today).let { if (cents == null) it else it.balanceIs(a.id, cents, today) } }
        moveOn(ctx, NO_FILE, from, "${a.called} is linked.")
    }

    /** A file that says itself which account it is for, and it isn't the one on the bar. It counts, and the bar stays where it is. */
    fun early(ctx: Context, accounts: List<String>, news: String) {
        app.money.change { d -> d.copy(check = d.check.copy(steps = d.check.steps + accounts.map { "${Task.CSV} $it" to EARLY })) }
        show(ctx, news)
    }

    /** The bank has a download for it after all. */
    fun hasFile(ctx: Context, from: VisitStep) {
        app.money.change { d -> d.copy(accounts = d.accounts.map { if (it.id == from.account) it.copy(noFile = false) else it }) }
        steps.find { it.task == Task.CSV && it.account == from.account }?.let(::go)
        show(ctx, "")
    }

    /** Puts the bar's step on it again, with [news] above. */
    fun show(ctx: Context, news: String) {
        said = news
        val now = step
        // Chrome only takes a new bar while its page is showing, which can be a moment after the "Stuck?" page closes.
        // If it never does, Android closed the page in the background, or Chrome's own list of downloads is in front of it. Then the page is opened again.
        main.launch {
            repeat(10) {
                if (session?.setSecondaryToolbarViews(bar(app), BUTTONS, taps(app)) == true) return@launch
                delay(200)
            }
            if (step == now) front(ctx, Nudges.OPEN_IMPORT)
        }
    }

    fun stop(ctx: Context) {
        app.prefs.visitStep = OVER
        front(ctx)
    }

    private fun go(s: VisitStep) {
        app.prefs.visitStep = s.key
        app.prefs.visitAt = System.currentTimeMillis()
    }

    fun front(ctx: Context, open: String? = null) = ctx.startActivity(
        Intent(ctx, MainActivity::class.java).putExtra(Nudges.EXTRA_OPEN, open).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    )

    private fun palette(ctx: Context) = Colours.of(app.prefs.colours).let {
        if (ctx.resources.configuration.isNightModeActive) it.night else it.day
    }

    private fun bar(ctx: Context) = RemoteViews(ctx.packageName, R.layout.bar).apply {
        val s = step ?: steps.first()
        setTextViewText(R.id.count, "$said Step ${steps.indexOf(s) + 1} of ${steps.size}${if (later) ". ${s.dates()}" else ""}".trim())
        setTextViewText(R.id.say, s.say)
        val c = palette(ctx)
        setInt(R.id.bar, "setBackgroundColor", c.main.fill.toArgb())
        setTextColor(R.id.count, c.main.soft.toArgb())
        setTextColor(R.id.say, c.main.on.toArgb())
        setTextColor(R.id.stuck, c.main.on.toArgb())
        setTextColor(R.id.done, c.press.on.toArgb())
        setColorStateList(R.id.done, "setBackgroundTintList", ColorStateList.valueOf(c.press.fill.toArgb()))
        // A file moves the bar on by itself, so those steps only have a button for when there is nothing to download.
        setViewVisibility(R.id.done, if (s.task != Task.OFX && !s.sure) View.VISIBLE else View.GONE)
        setTextViewText(R.id.done, ctx.getString(when (s.task) { Task.CSV -> R.string.bar_no_file; Task.BALANCE -> R.string.bar_type; else -> R.string.bar_done }))
    }

    private fun taps(ctx: Context) =
        PendingIntent.getBroadcast(ctx, 0, Intent(ctx, BarReceiver::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    internal suspend fun connect(ctx: Context): CustomTabsSession? {
        session?.let { return it }
        val answer = CompletableDeferred<CustomTabsSession?>()
        val connection = object : CustomTabsServiceConnection() {
            override fun onCustomTabsServiceConnected(name: ComponentName, client: CustomTabsClient) {
                client.warmup(0)
                session = client.newSession(null)
                answer.complete(session)
            }

            override fun onServiceDisconnected(name: ComponentName) {
                session = null
            }
        }
        link?.let { old -> runCatching { app.unbindService(old) } }
        link = connection
        if (!CustomTabsClient.bindCustomTabsService(app, CHROME, connection)) return null
        return withTimeoutOrNull(5_000) { answer.await() }
    }

    const val SKIPPED = "skipped"
    const val NO_FILE = "nothing to download"
    private const val EARLY = "before its turn"
    private const val OVER = "over"
    private val BUTTONS = intArrayOf(R.id.done, R.id.stuck)
}

/**
 * A tap on the bar. Chrome sends the address of the page along with it. The app has no use for that
 * and never reads it.
 */
class BarReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.getIntExtra(CustomTabsIntent.EXTRA_REMOTEVIEWS_CLICKED_ID, 0)) {
            R.id.done -> if (Visit.step?.task == Task.CSV || Visit.step?.task == Task.BALANCE) ctx.startActivity(sheet(ctx).putExtra(StuckActivity.TYPE, true)) else Visit.moveOn(ctx, "done")
            R.id.stuck -> ctx.startActivity(sheet(ctx))
        }
    }

    private fun sheet(ctx: Context) = Intent(ctx, StuckActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
