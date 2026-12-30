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
import io.github.jd2005l.budgetcopilot.R
import io.github.jd2005l.budgetcopilot.guide.Done
import io.github.jd2005l.budgetcopilot.money.Format
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.ui.Colours
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One thing to do on the bank's page. The bar shows [say]; [help] is behind "Stuck?". */
enum class VisitStep(val say: String, val kind: Kind?, val wants: Format?, val help: String) {
    SIGN_IN("Sign in the way you always do", null, null, "This is Scotiabank's own page in Chrome. BudgetCopilot can't see what you type there. If the bank sends you a code, type it in as usual."),
    CHEQUING("Tap your chequing account", Kind.CHEQUING, null, "You want the page that lists that account's transactions."),
    CHEQUING_CSV("Tap Download, pick CSV, then Open", Kind.CHEQUING, Format.CSV, DOWNLOAD_HELP),
    CHEQUING_OFX("Again: pick Quicken (QFX) if it's listed", Kind.CHEQUING, Format.OFX, QUICKEN_HELP),
    CARD("Go back, then tap your credit card", Kind.CARD, null, "You want the page that lists the card's transactions. If you have no credit card with this bank, skip it and the next two."),
    CARD_CSV("Tap Download, pick CSV, then Open", Kind.CARD, Format.CSV, DOWNLOAD_HELP),
    CARD_OFX("Again: pick Quicken (QFX) if it's listed", Kind.CARD, Format.OFX, QUICKEN_HELP),
}

private const val DOWNLOAD_HELP =
    "Look near the top of the transactions for Download, Export or an arrow pointing down. If it isn't there, press the three dots at the top right of Chrome, tick Desktop site, and look again. If your phone asks which app opens the file, choose BudgetCopilot. Any dates will do; the last 30 days are plenty."
private const val QUICKEN_HELP =
    "Some banks also offer a file for Quicken or Money, called QFX or OFX. It says more than a CSV does. If it isn't on the list, skip this: that is worth knowing too."

/**
 * The trip through the bank's own site. The page is in Chrome, where this app can't see or touch it;
 * the app only draws the bar underneath and is handed a file when someone taps Open.
 */
object Visit {
    /** Opening this in Chrome is all the app does with it. A practice build can point somewhere else. */
    private const val BANK = "https://www.scotiaonline.scotiabank.com/"
    private const val CHROME = "com.android.chrome"
    private const val LASTS_MS = 2 * 60 * 60_000L

    private val app get() = App.instance
    private var session: CustomTabsSession? = null

    /** What came of the last step, shown on the bar so nothing has to cover it. */
    private var said = ""
    private val main = MainScope()
    private var link: CustomTabsServiceConnection? = null

    /** The step the bar is on, or null when no visit is under way. */
    val step: VisitStep?
        get() = app.prefs.visitStep?.let { at -> VisitStep.entries.find { it.name == at } }
            ?.takeIf { System.currentTimeMillis() - app.prefs.visitAt in 0..LASTS_MS }

    val finished get() = app.prefs.visitStep == OVER

    fun begin() {
        app.prefs.visitStep = null
        app.money.change { it.copy(check = Check()) }
    }

    suspend fun open(activity: Activity): Done {
        if (step == null) go(VisitStep.entries.first())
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
        app.money.change { it.copy(check = it.check.copy(steps = it.check.steps + (was.name to "$how, $took s"))) }
        val next = VisitStep.entries.getOrNull(was.ordinal + 1 + if (was == VisitStep.CARD && how == SKIPPED) 2 else 0)
        if (next == null) {
            stop(ctx)
            return
        }
        go(next)
        said = news
        // Chrome only takes a new bar while its page is showing, which can be a moment after the "Stuck?" page closes.
        // If it never does, Android closed the page in the background, and the guide takes over.
        main.launch {
            repeat(15) {
                if (session?.setSecondaryToolbarViews(bar(app), BUTTONS, taps(app)) == true) return@launch
                delay(200)
            }
            if (step == next) front(ctx)
        }
    }

    fun stop(ctx: Context) {
        app.prefs.visitStep = OVER
        front(ctx)
    }

    private fun go(s: VisitStep) {
        app.prefs.visitStep = s.name
        app.prefs.visitAt = System.currentTimeMillis()
    }

    fun front(ctx: Context) = ctx.startActivity(
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    )

    private fun palette(ctx: Context) = Colours.of(app.prefs.colours).let {
        if (ctx.resources.configuration.isNightModeActive) it.night else it.day
    }

    private fun bar(ctx: Context) = RemoteViews(ctx.packageName, R.layout.bar).apply {
        val s = step ?: VisitStep.entries.first()
        setTextViewText(R.id.count, "$said Step ${s.ordinal + 1} of ${VisitStep.entries.size}".trim())
        setTextViewText(R.id.say, s.say)
        val c = palette(ctx)
        setInt(R.id.bar, "setBackgroundColor", c.main.fill.toArgb())
        setTextColor(R.id.count, c.main.soft.toArgb())
        setTextColor(R.id.say, c.main.on.toArgb())
        setTextColor(R.id.stuck, c.main.on.toArgb())
        setTextColor(R.id.done, c.press.on.toArgb())
        setColorStateList(R.id.done, "setBackgroundTintList", ColorStateList.valueOf(c.press.fill.toArgb()))
        // A file moves the bar on by itself, so those steps have nothing to press.
        setViewVisibility(R.id.done, if (s.wants == null) View.VISIBLE else View.GONE)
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
            R.id.done -> Visit.moveOn(ctx, "done")
            R.id.stuck -> ctx.startActivity(Intent(ctx, StuckActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
