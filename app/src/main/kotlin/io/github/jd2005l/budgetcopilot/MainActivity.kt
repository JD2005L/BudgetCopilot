package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.ui.BillForm
import io.github.jd2005l.budgetcopilot.ui.PlannedScreen
import io.github.jd2005l.budgetcopilot.ui.QuietButton
import io.github.jd2005l.budgetcopilot.ui.StuckActions
import io.github.jd2005l.budgetcopilot.ui.StuckScreen
import io.github.jd2005l.budgetcopilot.money.Rhythm
import io.github.jd2005l.budgetcopilot.money.overdue
import io.github.jd2005l.budgetcopilot.bank.PlannedBill
import io.github.jd2005l.budgetcopilot.bank.lateBills
import android.Manifest
import android.app.UiModeManager
import android.app.ActivityManager
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.jd2005l.budgetcopilot.ai.ChatGpt
import io.github.jd2005l.budgetcopilot.ai.Fix
import io.github.jd2005l.budgetcopilot.ai.demoFacts
import io.github.jd2005l.budgetcopilot.ai.moneyFacts
import io.github.jd2005l.budgetcopilot.bank.FileActivity
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.PhoneSetting
import io.github.jd2005l.budgetcopilot.bank.Sort
import io.github.jd2005l.budgetcopilot.bank.Tfsa
import io.github.jd2005l.budgetcopilot.bank.CardDue
import io.github.jd2005l.budgetcopilot.bank.behind
import io.github.jd2005l.budgetcopilot.bank.cardsDue
import io.github.jd2005l.budgetcopilot.bank.maybeBill
import io.github.jd2005l.budgetcopilot.bank.usual
import io.github.jd2005l.budgetcopilot.bank.fund
import io.github.jd2005l.budgetcopilot.bank.Resp
import io.github.jd2005l.budgetcopilot.bank.uncounted
import io.github.jd2005l.budgetcopilot.bank.open
import io.github.jd2005l.budgetcopilot.money.Fund
import io.github.jd2005l.budgetcopilot.bank.plans
import io.github.jd2005l.budgetcopilot.bank.toClear
import io.github.jd2005l.budgetcopilot.bank.toPay
import io.github.jd2005l.budgetcopilot.bank.sights
import io.github.jd2005l.budgetcopilot.bank.toSpare
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.People
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.asExact
import io.github.jd2005l.budgetcopilot.money.nearestDollars
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.unknown
import io.github.jd2005l.budgetcopilot.guide.ALERTS
import io.github.jd2005l.budgetcopilot.guide.BANK
import io.github.jd2005l.budgetcopilot.guide.BIG_BILLS
import io.github.jd2005l.budgetcopilot.guide.RIGHT
import io.github.jd2005l.budgetcopilot.guide.rightGuide
import io.github.jd2005l.budgetcopilot.ui.FitScreen
import io.github.jd2005l.budgetcopilot.guide.CHATGPT
import io.github.jd2005l.budgetcopilot.guide.GOAL
import io.github.jd2005l.budgetcopilot.guide.Guide
import io.github.jd2005l.budgetcopilot.guide.GuidePlace
import io.github.jd2005l.budgetcopilot.guide.LINK
import io.github.jd2005l.budgetcopilot.guide.KEEP
import io.github.jd2005l.budgetcopilot.guide.LATE_PAY
import io.github.jd2005l.budgetcopilot.guide.WHERE
import io.github.jd2005l.budgetcopilot.guide.bigBillsGuide
import io.github.jd2005l.budgetcopilot.guide.keepGuide
import io.github.jd2005l.budgetcopilot.bank.homeless
import io.github.jd2005l.budgetcopilot.bank.whereTo
import io.github.jd2005l.budgetcopilot.guide.FOUND
import io.github.jd2005l.budgetcopilot.guide.NEW_PAY
import io.github.jd2005l.budgetcopilot.guide.foundGuide
import io.github.jd2005l.budgetcopilot.guide.NUMBER
import io.github.jd2005l.budgetcopilot.guide.payGuide
import io.github.jd2005l.budgetcopilot.bank.counted
import io.github.jd2005l.budgetcopilot.bank.latePay
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.payers
import io.github.jd2005l.budgetcopilot.bank.unseen
import io.github.jd2005l.budgetcopilot.guide.linkGuide
import io.github.jd2005l.budgetcopilot.guide.UPDATE
import io.github.jd2005l.budgetcopilot.guide.WEEK
import io.github.jd2005l.budgetcopilot.guide.WELCOME
import io.github.jd2005l.budgetcopilot.guide.alertsGuide
import io.github.jd2005l.budgetcopilot.guide.bankGuide
import io.github.jd2005l.budgetcopilot.guide.chatGptGuide
import io.github.jd2005l.budgetcopilot.guide.goalGuide
import io.github.jd2005l.budgetcopilot.guide.numberGuide
import io.github.jd2005l.budgetcopilot.guide.openWeb
import io.github.jd2005l.budgetcopilot.guide.updateGuide
import io.github.jd2005l.budgetcopilot.guide.weekGuide
import io.github.jd2005l.budgetcopilot.guide.weekIsDue
import io.github.jd2005l.budgetcopilot.guide.welcomeGuide
import io.github.jd2005l.budgetcopilot.lock.Lock
import io.github.jd2005l.budgetcopilot.lock.confirmItsYou
import io.github.jd2005l.budgetcopilot.lock.phoneHasLock
import io.github.jd2005l.budgetcopilot.ui.AccountsScreen
import io.github.jd2005l.budgetcopilot.ui.AddGoalScreen
import io.github.jd2005l.budgetcopilot.ui.AffordFirst
import io.github.jd2005l.budgetcopilot.ui.AffordScreen
import io.github.jd2005l.budgetcopilot.ui.FloorScreen
import io.github.jd2005l.budgetcopilot.ui.AskActions
import io.github.jd2005l.budgetcopilot.ui.AskFirst
import io.github.jd2005l.budgetcopilot.ui.AskScreen
import io.github.jd2005l.budgetcopilot.ui.BackupScreen
import io.github.jd2005l.budgetcopilot.ui.BalanceScreen
import io.github.jd2005l.budgetcopilot.ui.line
import io.github.jd2005l.budgetcopilot.ui.BankActions
import io.github.jd2005l.budgetcopilot.ui.RepeatScreen
import io.github.jd2005l.budgetcopilot.bank.BankPage
import io.github.jd2005l.budgetcopilot.backup.Backups
import io.github.jd2005l.budgetcopilot.backup.Had
import io.github.jd2005l.budgetcopilot.guide.BACKUP
import io.github.jd2005l.budgetcopilot.guide.FIND_CODE
import io.github.jd2005l.budgetcopilot.guide.findCodeGuide
import io.github.jd2005l.budgetcopilot.guide.CATCH_UP
import io.github.jd2005l.budgetcopilot.guide.CLEAR
import io.github.jd2005l.budgetcopilot.guide.SPARE
import io.github.jd2005l.budgetcopilot.guide.catchUpGuide
import io.github.jd2005l.budgetcopilot.guide.clearGuide
import io.github.jd2005l.budgetcopilot.guide.offeredLately
import io.github.jd2005l.budgetcopilot.guide.spareGuide
import io.github.jd2005l.budgetcopilot.guide.Done
import io.github.jd2005l.budgetcopilot.guide.RESTORE
import io.github.jd2005l.budgetcopilot.guide.backupGuide
import io.github.jd2005l.budgetcopilot.guide.restoreGuide
import io.github.jd2005l.budgetcopilot.ui.BankCard
import io.github.jd2005l.budgetcopilot.ui.AlertsScreen
import io.github.jd2005l.budgetcopilot.ui.BankScreen
import io.github.jd2005l.budgetcopilot.ui.BigButton
import io.github.jd2005l.budgetcopilot.ui.BillsScreen
import io.github.jd2005l.budgetcopilot.ui.BudgetTheme
import io.github.jd2005l.budgetcopilot.ui.CardScreen
import io.github.jd2005l.budgetcopilot.ui.ChatGptActions
import io.github.jd2005l.budgetcopilot.ui.ChatGptScreen
import io.github.jd2005l.budgetcopilot.ui.Colours
import io.github.jd2005l.budgetcopilot.ui.ColoursScreen
import io.github.jd2005l.budgetcopilot.ui.GoalScreen
import io.github.jd2005l.budgetcopilot.ui.GoalsScreen
import io.github.jd2005l.budgetcopilot.ui.GuideScreen
import io.github.jd2005l.budgetcopilot.ui.HomeAction
import io.github.jd2005l.budgetcopilot.ui.HomeScreen
import io.github.jd2005l.budgetcopilot.ui.IconButton
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.AddRegularScreen
import io.github.jd2005l.budgetcopilot.ui.NumberActions
import io.github.jd2005l.budgetcopilot.ui.RealBills
import io.github.jd2005l.budgetcopilot.ui.RegularScreen
import io.github.jd2005l.budgetcopilot.ui.RemindersScreen
import io.github.jd2005l.budgetcopilot.ui.ResultsScreen
import io.github.jd2005l.budgetcopilot.ui.ScreenTitle
import io.github.jd2005l.budgetcopilot.ui.SettingsActions
import io.github.jd2005l.budgetcopilot.ui.SecondScreen
import io.github.jd2005l.budgetcopilot.ui.SettingsScreen
import io.github.jd2005l.budgetcopilot.ui.Shade
import io.github.jd2005l.budgetcopilot.ui.SubscriptionsScreen
import io.github.jd2005l.budgetcopilot.ui.Type
import io.github.jd2005l.budgetcopilot.ui.WhoScreen
import io.github.jd2005l.budgetcopilot.ui.WidgetScreen
import io.github.jd2005l.budgetcopilot.update.GitHub
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.lifecycle.lifecycleScope
import androidx.work.ExistingWorkPolicy
import io.github.jd2005l.budgetcopilot.bank.Morning
import io.github.jd2005l.budgetcopilot.bank.page
import io.github.jd2005l.budgetcopilot.bank.sheet
import io.github.jd2005l.budgetcopilot.ui.DataScreen
import io.github.jd2005l.budgetcopilot.ui.DataActions
import io.github.jd2005l.budgetcopilot.ui.FindScreen
import io.github.jd2005l.budgetcopilot.ui.NotesScreen
import io.github.jd2005l.budgetcopilot.ui.EraseScreen
import io.github.jd2005l.budgetcopilot.ui.Erased
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.jd2005l.budgetcopilot.bank.main
import io.github.jd2005l.budgetcopilot.bank.months
import io.github.jd2005l.budgetcopilot.ui.MonthsScreen
import io.github.jd2005l.budgetcopilot.ui.called
import io.github.jd2005l.budgetcopilot.bank.Visit
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val app get() = application as App

    /** Set by a notification; the screen takes it once. */
    private var open by mutableStateOf<String?>(null)

    /** The guide on screen. Kept outside the screens, so that unlocking comes back to it. */
    private var running by mutableStateOf<String?>(null)
    /** The guide to go back to once ChatGPT is connected, if that is where it was asked for. */
    private var afterChatGpt: String? = null
    /** The same for newer transactions. */
    private var afterBank: String? = null
    private var nudgeAnswer: CompletableDeferred<Boolean>? = null
    private val askNudges = registerForActivityResult(ActivityResultContracts.RequestPermission()) { nudgeAnswer?.complete(it) }

    /** Android's file picker. What is picked goes to the backup right away, because the app may lock before anyone is back on the guide. */
    private var fileAnswer: CompletableDeferred<Deferred<Done>?>? = null
    private val makeFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri -> fileAnswer.answer(uri?.let(app.backups::begin)) }
    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> fileAnswer.answer(uri?.let(app.backups::look)) }

    /** How saving a copy went, for the page that asked. */
    private var kept by mutableStateOf<String?>(null)
    private val keepPage = registerForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri -> uri?.let { keep(it) { page(app.money.data, LocalDate.now()) } } }
    private val keepSheet = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let { keep(it) { sheet(app.money.data) } } }

    private fun saveAs(how: ActivityResultLauncher<String>, name: String) {
        try {
            how.launch(name)
        } catch (_: ActivityNotFoundException) {
            kept = "Your phone has no file picker. Nothing was saved."
        }
    }

    private fun keep(to: Uri, what: () -> String) {
        kept = "Saving"
        lifecycleScope.launch {
            kept = try {
                withContext(Dispatchers.IO) { (contentResolver.openOutputStream(to, "wt") ?: throw IOException()).use { it.write(what().toByteArray()) } }
                "Saved where you picked. Anyone with the file can read it."
            } catch (e: IOException) {
                Notes.add("couldn't save a copy", e)
                "That place didn't take it. Try again, or pick another place."
            } catch (e: SecurityException) {
                Notes.add("couldn't save a copy", e)
                "That place didn't take it. Try again, or pick another place."
            }
        }
    }

    /** The parts of everything that aren't in the app itself. */
    private suspend fun eraseOutside(): Erased {
        val p = app.backups.place?.takeIf { it.file != null }
        return Erased(p?.let { app.backups.stop(delete = true) }, p?.name.orEmpty(), p?.app.orEmpty(), if (app.chatGpt.signedIn) app.chatGpt.signOut() else null)
    }

    private fun CompletableDeferred<Deferred<Done>?>?.answer(a: Deferred<Done>?) {
        this?.complete(a)
    }

    private suspend fun askForFile(open: () -> Unit): Done {
        val answer = CompletableDeferred<Deferred<Done>?>().also { fileAnswer = it }
        try {
            open()
        } catch (_: ActivityNotFoundException) {
            return Done.Problem("Your phone has no file picker. Nothing changed.")
        }
        return (answer.await()?.await() ?: Done.Stay).also { app.backups.heard() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openIn(Colours.of(app.prefs.colours))
        if (savedInstanceState == null) open = intent.getStringExtra(Nudges.EXTRA_OPEN)
        // First run opens the welcome; after that a guide only opens when it's asked for.
        running = if (savedInstanceState != null) savedInstanceState.getString(RUNNING)
            else if (!app.prefs.welcomed && app.prefs.openGuide == null) WELCOME else null
        app.ready()
        setContent {
            BudgetTheme(app.prefs.motion) {
                Box(Modifier.fillMaxSize().background(Look.colors.ground)) {
                    if (app.prefs.lock && !Lock.open) LockScreen() else Main()
                }
            }
        }
    }

    /** The moment before the first screen, while Android opens the app, is in the chosen colours too. */
    private fun openIn(set: Colours) {
        splashScreen.setSplashScreenTheme(set.opening)
        val now = if (resources.configuration.isNightModeActive) set.night else set.day
        window.setBackgroundDrawable(now.ground.toArgb().toDrawable())
    }

    private fun pick(set: Colours) {
        app.prefs.colours = set.name
        openIn(set)
    }

    /** Light, dark or like the phone. Android keeps it for this app, and applies it everywhere. */
    private fun shade(to: Shade) {
        app.prefs.shade = to.name
        getSystemService(UiModeManager::class.java).setApplicationNightMode(to.mode)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Nudges.EXTRA_OPEN)?.let { open = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(RUNNING, running)
    }

    override fun onStart() {
        super.onStart()
        PhoneSetting.stopWatching()
        Lock.cameBack()
        // The app's picture stays out of the recent apps list: anyone who holds the phone for a moment could see it there.
        setRecentsScreenshotEnabled(false)
    }

    override fun onResume() {
        super.onResume()
        app.chatGpt.cameBack()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) Lock.left()
        // The lock and the colours change what it shows.
        NumberWidget.refresh(this)
    }

    private suspend fun askForNudges(): Boolean {
        if (Nudges.allowed(this)) return true
        val answer = CompletableDeferred<Boolean>().also { nudgeAnswer = it }
        askNudges.launch(Manifest.permission.POST_NOTIFICATIONS)
        return answer.await()
    }

    /** Every time after the first, there is nothing to choose: straight to the bank, with the guide behind it. */
    private fun toTheBank() {
        // Asked once, in the import itself, whether the app may repeat the taps.
        if (app.prefs.bankWay == null || !app.money.data.plan.ready || app.money.data.accounts.all { it.skip }) return
        Visit.begin()
        lifecycleScope.launch { Visit.open(this@MainActivity) }
    }

    private fun openNudgeSetting() =
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))

    private fun guide(id: String): Guide? = when (id) {
        WELCOME -> welcomeGuide(app.prefs, ::askForNudges, ::pick, ::shade)
        UPDATE -> updateGuide(app.prefs, app.updates, app.reviews, app.chatGpt) {
            afterChatGpt = UPDATE
            running = CHATGPT
        }.takeIf { app.updates.ready != null }
        BANK -> bankGuide(app.money, app.prefs)
        ALERTS -> alertsGuide(app.money)
        LINK -> linkGuide(app.money, linking)
        NUMBER -> numberGuide(shown)
        GOAL -> goalGuide(shown)
        NEW_PAY -> payGuide(shown, payee)
        FOUND -> foundGuide(shown)
        BIG_BILLS -> bigBillsGuide(shown)
        RIGHT -> rightGuide(shown)
        KEEP -> keepGuide(shown)
        CATCH_UP -> catchUpGuide(shown)
        CLEAR -> clearGuide(shown, clearing)
        SPARE -> spareGuide(shown)
        WEEK -> weekGuide(shown) {
            afterBank = WEEK
            app.prefs.openGuide = null
            running = BANK
            toTheBank()
        }
        CHATGPT -> chatGptGuide(app.chatGpt)
        FIND_CODE -> findCodeGuide(app.backups).takeIf { app.backups.on }
        BACKUP -> backupGuide(app.backups) { askForFile { makeFile.launch(Backups.FILE_NAME) } }
        RESTORE -> restoreGuide(app.backups, { !app.money.data.isEmpty }) { askForFile { pickFile.launch(arrayOf("*/*")) } }
        else -> null
    }

    /** The card a plan is being made for. Null: the one that comes first. */
    private var clearing: String? = null

    /** The account whose balance is being typed. Null: each one that isn't linked. */
    private var linking: String? = null
    /** The payee that the questions about new pay are for. Null: the first one there is. */
    private var payee: String? = null

    /** Made-up money while looking around, otherwise the real thing. */
    private val shown get() = if (app.prefs.demo) app.practice() else app.money

    private fun share(text: String) =
        startActivity(
            Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share the results")
                // This app takes files from other apps' Share, and would otherwise be on its own list.
                .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(this, FileActivity::class.java))),
        )

    @Composable
    private fun LockScreen() {
        val scope = rememberCoroutineScope()
        // The clock and battery sit on the block, so they follow its colour and not the theme.
        val light = Look.colors.main.fill.luminance() > 0.4f
        DisposableEffect(light) {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            val before = bars.isAppearanceLightStatusBars
            bars.isAppearanceLightStatusBars = light
            onDispose { bars.isAppearanceLightStatusBars = before }
        }
        fun ask() = scope.launch {
            // The phone's own lock was removed since: there is nothing left to ask with.
            if (!phoneHasLock(this@MainActivity) || confirmItsYou(this@MainActivity, "Open BudgetCopilot")) Lock.unlocked()
        }
        LifecycleResumeEffect(Unit) {
            val asking = ask()
            onPauseOrDispose { if (isFinishing) asking.cancel() }
        }
        Column(
            Modifier.fillMaxSize().background(Look.colors.main.fill).windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.lock, null, Modifier.size(120.dp), tint = Look.colors.main.on)
                Text("BudgetCopilot is locked", style = Type.title, color = Look.colors.main.on, modifier = Modifier.padding(top = 20.dp))
            }
            BigButton("Unlock", { ask() })
        }
    }

    private enum class Tab(val label: String) { HOME("Home"), BILLS("Bills"), AFFORD("Afford"), GOALS("Goals"), ASK("Ask") }
    private enum class Page(val title: String) { SETTINGS("Settings"), WHO("Who can see my data"), BANK("Your bank"), TAPS("Bank alerts"), RESULTS("Bank check"), COLOURS("Colours"), CHATGPT("ChatGPT"), ACCOUNTS("Your accounts"), REGULAR("Pay or bill"), MISSING("Employer or bill"), BALANCE("Does your bank show this?"), FIT("How it adds up"), TYPE("Is this a bill?"), FLOOR("Your safety floor"), GOAL("Goal"), REMINDERS("Reminders"), CARD("Card payment"), RENEWS("Subscriptions"), WIDGET("Home screen"), ADD("Add a goal"), BACKUP("Backup"), SECOND("Double-check"), DATA("Your data"), FIND("Find a transaction"), NOTES("Technical notes"), ERASE("Delete everything"), MONTHS("Where it went"), REPEAT("Repeat my download") }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Main() {
        val prefs = app.prefs
        val updates = app.updates
        val scope = rememberCoroutineScope()
        var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
        var pages by rememberSaveable { mutableStateOf(listOf<Page>()) }
        var regular by rememberSaveable { mutableStateOf("") }
        var drafted by remember { mutableStateOf<PlannedBill?>(null) }
        val money = shown
        var card by rememberSaveable { mutableStateOf("") }
        var balanced by rememberSaveable { mutableStateOf("") }
        var month by rememberSaveable { mutableStateOf<LocalDate?>(null) }
        var widget by remember { mutableStateOf(NumberWidget.isThere(this)) }
        var goal by rememberSaveable { mutableStateOf("") }
        var nudges by remember { mutableStateOf(Nudges.allowed(this)) }
        // Going through a guide again starts it from the top.
        fun start(id: String) {
            prefs.openGuide = null
            if (id == BACKUP || id == RESTORE) app.backups.fresh()
            running = id
            if (id == BANK) toTheBank()
        }
        fun fetch() {
            if (GuidePlace.read(prefs.openGuide)?.guide == BANK && (!app.money.data.plan.ready || Visit.step != null)) {
                running = BANK
                if (Visit.step != null) scope.launch { Visit.open(this@MainActivity) }
            } else start(BANK)
        }
        /** New pay and new bills are asked about right away, because the number goes by them. */
        fun askWhatIsNew(data: MoneyData) {
            payee = null
            if (data.plan.ready) if (data.payers(LocalDate.now()).isNotEmpty()) start(NEW_PAY) else if (data.unseen(LocalDate.now()).isNotEmpty()) start(FOUND) else if (!prefs.demo && app.backups.open && !prefs.backupShown) {
                // All the answers are in, which is when there is something to lose.
                prefs.backupShown = true
                start(BACKUP)
            }
        }
        fun lockIt(on: Boolean) {
            scope.launch {
                if (on && !phoneHasLock(this@MainActivity)) {
                    prefs.openGuide = GuidePlace(WELCOME, "lock").save()
                    running = WELCOME
                } else if (confirmItsYou(this@MainActivity, if (on) "Turn on the lock" else "Turn off the lock")) {
                    Lock.unlocked()
                    prefs.lock = on
                    NumberWidget.refresh(this@MainActivity)
                }
            }
        }
        var alertsOn by remember { mutableStateOf(PhoneSetting.alertsAllowed(this)) }
        var today by remember { mutableStateOf(LocalDate.now()) }
        var updateLine by remember { mutableStateOf<String?>(null) }

        LifecycleResumeEffect(Unit) {
            today = LocalDate.now()
            alertsOn = PhoneSetting.alertsAllowed(this@MainActivity)
            nudges = Nudges.allowed(this@MainActivity)
            widget = NumberWidget.isThere(this@MainActivity)
            // Paydays since the last time add to the goals.
            app.money.change { it }
            scope.launch { updates.lookOnOpening() }
            onPauseOrDispose { }
        }
        LaunchedEffect(open) {
            if (open == Nudges.OPEN_UPDATE) {
                if (updates.ready == null) updateLine = updates.look()
                if (updates.ready != null) running = UPDATE else pages = listOf(Page.SETTINGS)
            }
            if (open == Nudges.OPEN_BANK) pages = listOf(Page.TAPS)
            if (open in listOf(Nudges.OPEN_BILLS, Nudges.OPEN_IMPORT, Nudges.OPEN_RENEWS, Nudges.OPEN_WEEK, Nudges.OPEN_GOALS)) {
                prefs.demo = false
                pages = emptyList()
                running = null
            }
            if (open == Nudges.OPEN_BILLS) tab = Tab.BILLS
            if (open == Nudges.OPEN_RENEWS) {
                tab = Tab.BILLS
                pages = listOf(Page.RENEWS)
            }
            if (open == Nudges.OPEN_GOALS) tab = Tab.GOALS
            if (open == Nudges.OPEN_WEEK) start(WEEK)
            if (open == Nudges.OPEN_IMPORT) fetch()
            open = null
        }

        fun figures() = (if (prefs.demo) demoFacts(money.data, LocalDate.now()) else moneyFacts(money.data, LocalDate.now())) to People(money.data.accounts.flatMap { a -> a.entries.map { it.open() } })
        val now = remember(running, updates.ready) { running?.let(::guide) }
        if (now != null) {
            GuideScreen(
                this,
                now,
                GuidePlace.read(prefs.openGuide)?.takeIf { it.guide == now.id }?.step,
                onPlace = { prefs.openGuide = it?.save() },
                onLeave = {
                    running = null
                    afterChatGpt = null
                    afterBank = null
                    if (now.id == UPDATE) {
                        // Leaving an update is an answer: not today.
                        updates.later()
                        prefs.openGuide = null
                    }
                },
                onFinish = {
                    running = null
                    if (now.id == CHATGPT) {
                        // Asked for from there, so back there to turn it on.
                        if (pages.lastOrNull() != Page.SECOND && pages.lastOrNull() != Page.WHO) {
                            pages = emptyList()
                            tab = Tab.ASK
                        }
                        // The question that was waiting for this goes out now.
                        if (app.chat.problem?.fix == Fix.SIGN_IN) app.chat.again(prefs.demo, ::figures)
                        afterChatGpt?.let { start(it) }
                        afterChatGpt = null
                        return@GuideScreen
                    }
                    if (now.id == WELCOME) {
                        prefs.welcomed = true
                        if (!prefs.demo && !money.data.hasEntries) start(BANK)
                    }
                    // Back to where it was asked, Home or the backup page.
                    if (now.id == FIND_CODE) return@GuideScreen
                    if (now.id == BACKUP) {
                        pages = listOf(Page.SETTINGS, Page.BACKUP)
                        return@GuideScreen
                    }
                    if (now.id == RESTORE) {
                        pick(Colours.of(prefs.colours))
                        if (prefs.shade != null) shade(Shade.of(prefs.shade))
                        updates.scheduleDailyLook()
                        if (Had.CHATGPT in app.backups.again) {
                            app.backups.asked(Had.CHATGPT)
                            start(CHATGPT)
                        }
                    }
                    if (now.id == GOAL || now.id == KEEP) {
                        pages = emptyList()
                        tab = Tab.GOALS
                        return@GuideScreen
                    }
                    if (now.id == BANK && app.money.data.hasEntries) {
                        // The real thing is in, so the made-up numbers have done their work.
                        prefs.demo = false
                        // The number is what the transactions were for.
                        if (!app.money.data.plan.ready || app.money.data.unknown().isNotEmpty()) start(NUMBER) else afterBank?.let { start(it) }
                        afterBank = null
                        if (running == null) askWhatIsNew(app.money.data)
                    }
                    if (now.id == NUMBER || now.id == NEW_PAY || now.id == FOUND) askWhatIsNew(money.data)
                    if (now.id == LINK) {
                        pages = if (linking != null) listOf(Page.SETTINGS, Page.BANK, Page.ACCOUNTS) else emptyList()
                        linking = null
                        if (app.money.data.plan.ready && app.money.data.unknown().isNotEmpty()) start(NUMBER)
                        return@GuideScreen
                    }
                    pages = if (now.id == ALERTS) listOf(Page.BANK) else emptyList()
                    tab = Tab.HOME
                },
            )
            return
        }

        if (app.money.stuck && !prefs.demo) {
            val copy = remember { app.money.copy() }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 18.dp, vertical = 12.dp)) {
                StuckScreen(copy?.first, today, if (updates.looking) "Checking" else updateLine, StuckActions(
                    onCopy = { copy?.let { app.money.replace(it.second) } },
                    onBackup = { start(RESTORE) },
                    onUpdate = { if (!updates.looking) scope.launch { updateLine = updates.look(); if (updates.ready != null) running = UPDATE } },
                    onEmpty = { app.money.replace(MoneyData()) },
                ))
            }
            return
        }

        val figures = remember(money.data, today) { money.data.figures(today) }
        val usual = remember(money.data, today) { money.data.usual(figures.found) }
        val spare = remember(money.data, today) { if (offeredLately(money.data.offered, SPARE, today) || (figures.outlook?.knownTo ?: today) < today.minusDays(5)) Cents.ZERO else money.data.toSpare(today) }
        fun offer(what: String) = money.change { it.copy(offered = it.offered + (what to today.toEpochDay())) }
        val left = GuidePlace.read(prefs.openGuide)?.let { place -> guide(place.guide)?.let { it to place } }
        fun openRegular(key: String) {
            regular = key
            pages = pages + Page.REGULAR
        }
        fun newGoal(target: Long = 0, sort: Sort = Sort.THING, tfsa: Tfsa? = null) {
            money.change { it.copy(draft = Goal(target = target, sort = sort, tfsa = tfsa, name = tfsa?.fund?.label.orEmpty())) }
            start(GOAL)
        }
        val where = remember(money.data, today) { money.data.whereTo(today)?.first?.size ?: 0 }
        val uncounted = remember(money.data, today) { if (money.data.plan.ready) money.data.uncounted()?.takeIf { !offeredLately(money.data.offered, it.name, today, 60) } else null }
        val payer = remember(money.data, today) { if (money.data.plan.ready) money.data.payers(today).firstOrNull() else null }
        val unseen = remember(money.data, today) { if (money.data.plan.ready) money.data.unseen(today) else emptyList() }
        val late = remember(money.data, today) { if (money.data.plan.ready) money.data.latePay(today) else null }
        val maybe = remember(money.data, today) { if (money.data.plan.ready) money.data.maybeBill(today)?.takeIf { !offeredLately(money.data.offered, MAYBE + it.amount.value, today) && !offeredLately(money.data.offered, NOT_A_BILL + it.amount.value, today, 3650) } else null }
        val unsure = if (money.data.plan.ready) money.data.accounts.find { it.ask && it.balance != null && !offeredLately(money.data.offered, UNSURE + it.id, today, 3) } else null
        // An old hole no longer changes what is expected.
        val gap = if (money.data.plan.ready) money.data.accounts.find { it.gapFrom != null && it.gapTo != null && it.gapTo > today.toEpochDay() - 60 && !offeredLately(money.data.offered, GAP + it.id, today) } else null
        val lateBill = remember(money.data, today) { if (money.data.plan.ready) money.data.lateBills(today).let { l -> l.find { !offeredLately(money.data.offered, LATE_BILL + it.key, today, 7) } } else null }
        val sights = remember(money.data, today) { if (!prefs.demo && app.second.on) money.data.sights(today).size else 0 }
        LaunchedEffect(money.data, today) { app.second.lookIfNew(today) }
        val months = remember(money.data, today) { if (money.data.plan.ready && money.data.hasEntries) money.data.months(today) else emptyList() }
        // Last month, once every day of it is in. Later than that it's old news.
        val lookBack = months.find { it.whole && it.from.withDayOfMonth(1) == today.withDayOfMonth(1).minusMonths(1) }?.takeIf { today.dayOfMonth <= 25 && !offeredLately(money.data.offered, MONTH + it.from.withDayOfMonth(1), today, 60) }
        val noCopy = !prefs.demo && app.backups.open && !app.money.data.isEmpty
        fun keepBackup(first: Boolean) = HomeAction("There is no backup yet", "If you lose this phone, all of this is gone with it. About two minutes sets one up.", "Set up", first = first) {
            offer(BACKUP)
            start(BACKUP)
        }
        val again = if (prefs.demo) null else app.backups.again.firstOrNull()
        fun bringBack(h: Had) {
            app.backups.asked(h)
            when (h) {
                Had.CHATGPT -> start(CHATGPT)
                Had.ALERTS -> start(ALERTS)
                Had.NUDGES -> scope.launch { nudges = askForNudges(); if (!nudges) openNudgeSetting() }
                Had.WIDGET -> pages = listOf(Page.SETTINGS, Page.WIDGET)
            }
        }
        val action = when {
            payer != null -> HomeAction(if (payer.back) "${payer.name} is paying you again" else money.data.plan.said[payer.key].let { if (it?.sure != null) "Does ${it.name ?: payer.name} replace other pay?" else "New pay from ${payer.name}?" }, "Say what it is, and what it takes the place of. Your number follows.", "Look", first = true) {
                if (left?.first?.id == NEW_PAY) running = NEW_PAY else start(NEW_PAY)
            }
            figures.outlook?.let(money.data::behind) != null -> HomeAction("About ${Cents(money.data.slip!!.over).nearestDollars()} over your number", "Pick how to make it up. Every bill is still covered.", "See how", first = true) { start(CATCH_UP) }
            // These two come before late pay and late bills: a hole in the downloads is often why one is missing.
            unsure != null -> HomeAction("Does ${unsure.called} show ${(if (unsure.kind.owed) Cents(Math.abs(unsure.balance!!)) else Cents(unsure.balance!!)).asExact()}?", "You typed its balance, and the download changed it. A look at your bank makes sure nothing counted twice.", "Check", first = true) {
                offer(UNSURE + unsure.id)
                balanced = unsure.id
                pages = pages + Page.BALANCE
            }
            gap != null -> HomeAction("Some days may be missing", "${gap.called} has nothing between ${LocalDate.ofEpochDay(gap.gapFrom!!).format(DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH))} and ${LocalDate.ofEpochDay(gap.gapTo!!).format(DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH))}. Bring that time in too: choose dates that go back far enough.", "Get them") {
                offer(GAP + gap.id)
                start(BANK)
            }
            late != null && !offeredLately(money.data.offered, LATE_PAY, today, 7) -> HomeAction("No pay from ${late.name} since ${late.seen.last().date.format(DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH))}", "Is it late, or has it ended?", "Look") {
                offer(LATE_PAY)
                openRegular(late.key)
            }
            lateBill != null && !offeredLately(money.data.offered, LATE_BILL + lateBill.key, today, 7) -> HomeAction("${lateBill.name} hasn't shown up", "It was due ${lateBill.overdue()!!.format(DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH))}. Its money stays set aside. Did you pay it another way?", "Say") {
                offer(LATE_BILL + lateBill.key)
                openRegular(lateBill.key)
            }
            unseen.isNotEmpty() -> unseen.partition { it.income }.let { (pay, bills) ->
                HomeAction(
                    if (unseen.size == 1) "${if (pay.isEmpty()) "New bill" else "Pay"} found: ${unseen[0].name}" else if (pay.isEmpty()) "${bills.size} regular bills found" else if (bills.isEmpty()) "${pay.size} kinds of pay found" else "Pay and bills found",
                    "Is it right? Name it, fix it, or say it isn't one.", "Look", first = true,
                ) { start(FOUND) }
            }
            maybe != null -> HomeAction("Is ${Cents(-maybe.amount.value).asDollars()} a month a bill?", "It went out on ${maybe.date.format(DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH))}, and a month before. If it's rent or something like it, your number should keep it aside.", "Look", first = true) {
                offer(MAYBE + maybe.amount.value)
                drafted = PlannedBill("", "", -maybe.amount.value, maybe.date.plusMonths(1).toEpochDay(), Rhythm.MONTHLY)
                pages = pages + Page.TYPE
            }
            left != null && left.first.id != BANK && left.first.id != NEW_PAY && left.first.id != FOUND && (left.first.id != NUMBER || figures.outlook != null) && (left.first.id != GOAL || money.data.draft != null) && !offeredLately(money.data.offered, LEFT + left.first.id, today, 3) -> HomeAction("Pick up where you left off", "You were partway through ${left.first.name}.", "Go on") {
                // Left again: then the other questions get their turn.
                offer(LEFT + left.first.id)
                running = left.first.id
            }
            !prefs.demo && money.data.plan.ready && money.data.hasEntries && !offeredLately(money.data.offered, BIG_BILLS, today, 3650) -> HomeAction("Are your big bills here?", "Rent, insurance, anything once a year. A minute now keeps your number honest.", "Check") {
                offer(BIG_BILLS)
                start(BIG_BILLS)
            }
            !prefs.demo && money.data.plan.ready && money.data.hasEntries && !offeredLately(money.data.offered, RIGHT, today, 3650) -> HomeAction("Does this look right?", "Your balances, pay and bills on one page. A quick look keeps your number honest.", "Check") {
                offer(RIGHT)
                start(RIGHT)
            }
            again != null -> HomeAction(
                when (again) { Had.CHATGPT -> "Sign in to ChatGPT again"; Had.ALERTS -> "Let the app read bank alerts again"; Had.NUDGES -> "Turn your reminders back on"; Had.WIDGET -> "Put your number back on the home screen" },
                "You had this before. This phone has to be asked again.", if (again == Had.CHATGPT) "Sign in" else "Turn on", first = true,
            ) { bringBack(again) }
            // Once a day it comes before the rest. The other times it waits at the end of the line, until there is a backup or a clear no.
            noCopy && !offeredLately(money.data.offered, BACKUP, today, 1) -> keepBackup(true)
            !prefs.demo && money.data.plan.ready && money.data.accounts.any { !it.linked } && !offeredLately(money.data.offered, LINK, today) -> money.data.accounts.filter { !it.linked }.let { new ->
                HomeAction(if (new.size == 1) "${new[0].called} isn't linked yet" else "${new.size} accounts aren't linked yet", "No download at the bank? Its balance is enough.", "Link") {
                    offer(LINK)
                    linking = null
                    start(LINK)
                }
            }
            updates.remind(today) -> HomeAction("An update is ready", "See what's new, then decide.", "Look") { running = UPDATE }
            money.data.plan.ready && money.data.toClear() != null && figures.outlook != null && !offeredLately(money.data.offered, CLEAR, today) -> HomeAction("Let's clear ${money.data.toClear()!!.called}", "What stays on a card costs interest. A plan clears it bit by bit.", "Make a plan") {
                offer(CLEAR)
                clearing = null
                start(CLEAR)
            }
            !prefs.demo && weekIsDue(money.data, today) -> HomeAction("Your week, in two minutes", "How it went and what's coming.", "Look") { start(WEEK) }
            !prefs.demo && lookBack != null -> HomeAction("All of ${lookBack.called(today)} is in", "See where the money went. Nothing to do or sort.", "Look") {
                offer(MONTH + lookBack.from.withDayOfMonth(1))
                month = lookBack.from.withDayOfMonth(1)
                pages = listOf(Page.MONTHS)
            }
            money.data.plan.ready && money.data.homeless().isNotEmpty() && !offeredLately(money.data.offered, KEEP, today) -> HomeAction("Where do you keep your savings?", "Then your goals follow what's really in the account.", "Say") {
                offer(KEEP)
                start(KEEP)
            }
            money.data.plan.ready && where > 0 && !offeredLately(money.data.offered, WHERE, today, 3) -> HomeAction(if (where == 1) "Did a transfer go to savings?" else "Did $where transfers go to savings?", "Say which account, and your goals are right again.", "Look") {
                offer(WHERE)
                tab = Tab.GOALS
            }
            !prefs.demo && money.data.plan.ready && money.data.hasEntries && !nudges && !offeredLately(money.data.offered, REMIND, today, 30) -> HomeAction("May the app remind you?", "Of a card that has to be paid, and payday. In your colours and with its own sound, so it stands out.", "Yes") {
                offer(REMIND)
                // Which ones and at what hour is asked there, while it's on someone's mind.
                scope.launch { nudges = askForNudges(); pages = listOf(Page.SETTINGS, Page.REMINDERS) }
            }
            !prefs.demo && money.data.plan.ready && money.data.hasEntries && !widget && NumberWidget.canAdd(this@MainActivity) && !offeredLately(money.data.offered, ON_HOME, today, 45) -> HomeAction("Want your number on your home screen?", "You'd see it without opening the app, and when something is due. Your phone asks once, then puts it there.", "Put it there") {
                offer(ON_HOME)
                NumberWidget.add(this@MainActivity)
            }
            sights > 0 -> HomeAction(if (sights == 1) "One thing to double-check" else "$sights things to double-check", "ChatGPT spotted ${if (sights == 1) "it" else "them"}. You decide.", "Look") { pages = listOf(Page.SECOND) }
            !prefs.demo && money.data.plan.ready && money.data.hasEntries && !app.second.on && !offeredLately(money.data.offered, SECOND_LOOK, today, 30) -> HomeAction("Want a more exact number?", "ChatGPT can double-check your transactions. Personal names and account numbers stay on your phone.", "See how") {
                offer(SECOND_LOOK)
                pages = listOf(Page.SECOND)
            }
            !prefs.demo && money.data.plan.ready && money.data.hasEntries && !alertsOn && !offeredLately(money.data.offered, ALERTS, today, 45) -> HomeAction("Want today's spending to count today?", "The app can read the Scotiabank app's purchase alerts, so your number doesn't wait for a download.", "See how") {
                offer(ALERTS)
                start(ALERTS)
            }
            // Choices that someone who never opens Settings would not know about, each asked once it matters.
            !prefs.demo && nudges && !prefs.hourChosen && money.data.plan.ready && money.data.hasEntries && !offeredLately(money.data.offered, HOUR, today, 3650) -> HomeAction("When should reminders come?", "At 9 in the morning now. Pick another hour, and which ones you want.", "Pick") {
                offer(HOUR)
                pages = listOf(Page.SETTINGS, Page.REMINDERS)
            }
            !prefs.demo && !prefs.lock && money.data.plan.ready && money.data.hasEntries && phoneHasLock(this@MainActivity) && !offeredLately(money.data.offered, LOCK, today, 90) -> HomeAction("Lock this with your fingerprint?", "Your transactions are in here now. Then only you can open it.", "Lock it") {
                offer(LOCK)
                lockIt(true)
            }
            !prefs.demo && widget && prefs.lock && !prefs.widgetShows && !offeredLately(money.data.offered, HIDDEN, today, 3650) -> HomeAction("Your home screen hides your number", "That's because of the lock. Want to see it there anyway?", "Choose") {
                offer(HIDDEN)
                pages = listOf(Page.SETTINGS, Page.WIDGET)
            }
            uncounted != null -> HomeAction("Keep count of your ${uncounted.label}?", if (uncounted == Fund.RESP) "See how much grant can still come this year." else "See how much may still go in this year.", "Look") {
                offer(uncounted.name)
                if (uncounted == Fund.RESP) newGoal(sort = Sort.RESP, tfsa = Tfsa(resp = Resp())) else newGoal(sort = Sort.TFSA, tfsa = Tfsa())
            }
            !prefs.demo && app.backups.on && app.backups.place?.proven == false && !offeredLately(money.data.offered, FIND_CODE, today) -> HomeAction("Can you find your recovery code?", "Without it, your backup can't be opened on a new phone. One minute makes sure.", "Check") {
                offer(FIND_CODE)
                start(FIND_CODE)
            }
            !prefs.demo && app.backups.place?.failed != null && app.backups.stale() -> HomeAction("Your backup needs a look", "It hasn't been saved for a few days.", "Look") { pages = listOf(Page.SETTINGS, Page.BACKUP) }
            spare >= Cents.dollars(50) -> HomeAction("About ${spare.asDollars()} to spare", "That's after bills, goals and what you usually spend. Give it a job?", "See where") {
                offer(SPARE)
                start(SPARE)
            }
            noCopy -> keepBackup(false)
            prefs.demo -> HomeAction("These numbers are made up", "Look around. Nothing here is real.", "Clear") { prefs.demo = false }
            else -> null
        }

        // A visit from days ago isn't carried on, but started again.
        val importing = left?.first?.id == BANK && (!app.money.data.plan.ready || Visit.step != null)
        val bank = BankCard(
            has = app.money.data.hasEntries,
            started = importing,
            onImport = ::fetch,
        )
        fun openCard(id: String) {
            card = id
            pages = pages + Page.CARD
        }
        val page = pages.lastOrNull()
        BackHandler(enabled = page != null || tab != Tab.HOME) {
            if (page != null) pages = pages.dropLast(1) else tab = Tab.HOME
        }
        Box(Modifier.fillMaxSize()) {
            val asking = page == null && tab == Tab.ASK && (app.chatGpt.signedIn || app.chat.problem?.fix == Fix.SIGN_IN)
            val typing = WindowInsets.isImeVisible
            if (asking) AskScreen(
                app.chat, prefs.demo, money.data.hasEntries,
                AskActions(
                    onImport = bank.onImport,
                    onSignIn = {
                        // Everything before that page has been read already.
                        prefs.openGuide = GuidePlace(CHATGPT, "signin").save()
                        running = CHATGPT
                    },
                    onUsage = { openWeb(this@MainActivity, ChatGpt.USAGE) },
                    facts = ::figures,
                ),
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = if (typing) 4.dp else 92.dp),
            ) else androidx.compose.runtime.key(page, tab) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                        // Outside the scrolling, so that a field further down isn't left behind the keyboard.
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                        .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = if (page == null) 104.dp else 24.dp),
                ) {
                    if (page != null) {
                        Row(Modifier.padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            IconButton(Icons.back, "Back", { pages = pages.dropLast(1) })
                            ScreenTitle(page.title)
                        }
                    }
                    when (page) {
                        Page.SETTINGS -> SettingsScreen(
                            prefs.lock, prefs.demo, prefs.motion, prefs.lookForUpdates, app.money.data.hasEntries, Colours.of(prefs.colours), app.chatGpt.saved,
                            updateLine = when {
                                updates.looking -> "Checking"
                                updates.ready != null -> "Version ${updates.ready?.versionName} is ready. See what's new."
                                else -> updateLine ?: "Check for an update now"
                            },
                            updateReady = updates.ready != null,
                            SettingsActions(
                                onLock = ::lockIt,
                                onDemo = { prefs.demo = it },
                                onMotion = { prefs.motion = it },
                                onLookForUpdates = {
                                    prefs.lookForUpdates = it
                                    updates.scheduleDailyLook()
                                },
                                onLookNow = { if (!updates.looking) scope.launch { updateLine = updates.look() } },
                                onUpdate = { running = UPDATE },
                                onBank = { pages = pages + Page.BANK },
                                onChatGpt = { pages = pages + Page.CHATGPT },
                                onColours = { pages = pages + Page.COLOURS },
                                onColour = ::pick,
                                onWeek = if (money.data.plan.ready && money.data.hasEntries) ({ start(WEEK) }) else null,
                                onWidget = { pages = pages + Page.WIDGET },
                                onReminders = { pages = pages + Page.REMINDERS },
                                backupLine = app.backups.line(),
                                onBackup = { pages = pages + Page.BACKUP },
                                onWho = { pages = pages + Page.WHO },
                                onData = { kept = null; pages = pages + Page.DATA },
                                onWelcome = {
                                    start(WELCOME)
                                },
                                onSource = { openWeb(this@MainActivity, GitHub.REPOSITORY) },
                            ),
                        )
                        Page.WHO -> WhoScreen(app.report, { start(CHATGPT) }, prefs.lock, prefs.lookForUpdates, !app.money.data.isEmpty, alertsOn, app.chatGpt.signedIn, app.second.on, app.chat.talk.lines.isNotEmpty(), widget, prefs.lock && !prefs.widgetShows, app.backups.place?.app?.takeIf { app.backups.on }, prefs.repeats)
                        Page.BANK -> BankScreen(
                            app.money.data, alertsOn, prefs.repeats, app.money.removed,
                            BankActions({ start(BANK) }, { start(ALERTS) }, { pages = pages + Page.RESULTS }, { pages = pages + Page.ACCOUNTS }, { if (prefs.repeats) BankPage.forget(); app.money.forget() }, { app.money.bringBack() }, { app.money.forgetRemoved() }, { pages = pages + Page.FIND }, { month = null; pages = pages + Page.MONTHS }, { pages = pages + Page.TAPS }) { pages = pages + Page.REPEAT },
                        )
                        Page.REPEAT -> RepeatScreen(app.money.data, prefs.repeats, { on ->
                            prefs.bankWay = if (on) Prefs.REPEAT else Prefs.CHROME
                            if (!on) BankPage.forget()
                        }, { start(BANK) }, { app.money.change { it.copy(routes = emptyList()) }; start(BANK) }) { pages = pages + Page.RESULTS }
                        Page.CHATGPT -> ChatGptScreen(
                            app.chatGpt.saved, app.chat.talk.lines.isNotEmpty(),
                            ChatGptActions(
                                onSignIn = { start(CHATGPT) },
                                onUsage = { openWeb(this@MainActivity, ChatGpt.USAGE) },
                                onData = { openWeb(this@MainActivity, ChatGpt.DATA) },
                                onSignOut = { app.chatGpt.signOut() },
                                onOther = {
                                    app.chatGpt.forgetAccount()
                                    start(CHATGPT)
                                },
                                onForgetChat = { app.chat.forget() },
                                secondLine = if (app.second.on) "On. See what it found." else "Off. See what it would send, then decide.",
                                onSecond = { pages = pages + Page.SECOND },
                            ),
                        )
                        Page.SECOND -> SecondScreen(app.second, app.money, app.chatGpt.signedIn, today) { start(CHATGPT) }
                        Page.ACCOUNTS -> AccountsScreen(app.money, { start(BANK) }, { balanced = it; pages = pages + Page.BALANCE }) { linking = it; start(LINK) }
                        Page.REGULAR -> if (regular.startsWith("=")) PlannedScreen(money, regular, figures, today) { pages = pages.dropLast(1) } else RegularScreen(money, regular, figures, today) { pages = pages.dropLast(1) }
                        Page.MISSING -> AddRegularScreen(money, today) { key ->
                            pages = pages.dropLast(1)
                            payee = key
                            // New pay may take the place of other pay, so that gets asked first.
                            if (money.data.plan.ready && money.data.payers(today).any { it.key == key }) start(NEW_PAY) else openRegular(key)
                        }
                        Page.TYPE -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("If it is, say what it's for, and save it. Your number keeps it aside from then on.", style = Type.body)
                            BillForm(money, today, drafted) { pages = pages.dropLast(1) }
                            QuietButton("It isn't a bill", { drafted?.let { offer(NOT_A_BILL + -it.cents) }; pages = pages.dropLast(1) })
                        }
                        Page.COLOURS -> ColoursScreen(Colours.of(prefs.colours), ::pick, Shade.of(prefs.shade), ::shade, prefs.motion) { prefs.motion = it }
                        Page.TAPS -> AlertsScreen(money.data, today) { a, yes -> money.change { d -> d.copy(alerts = d.alerts.map { if (it.at == a.at && it.text == a.text) it.copy(counts = yes) else it }) } }
                        Page.RESULTS -> ResultsScreen(app.money.data, ::share)
                        Page.BALANCE -> BalanceScreen(money, balanced, today) { pages = pages.dropLast(1) }
                        Page.CARD -> CardScreen(money, card, today, { clearing = card; start(CLEAR) }) { pages = pages.dropLast(1) }
                        Page.BACKUP -> BackupScreen(app.backups, { start(BACKUP) }, { start(FIND_CODE) }, { start(RESTORE) }) { !phoneHasLock(this@MainActivity) || confirmItsYou(this@MainActivity, "Show your recovery code") }
                        Page.RENEWS -> SubscriptionsScreen(money.data, figures.found, today, ::openRegular)
                        Page.WIDGET -> WidgetScreen(widgetWords(app.money.data, today, prefs.lock && !prefs.widgetShows, prefs.reminders()), widget, NumberWidget.canAdd(this@MainActivity), prefs.lock, prefs.widgetShows, { NumberWidget.add(this@MainActivity) }) { prefs.widgetShows = it; NumberWidget.refresh(this@MainActivity) }
                        Page.FLOOR -> FloorScreen(money, today)
                        Page.DATA -> DataScreen(app.money.data.hasEntries, kept, DataActions(
                            { saveAs(keepPage, "My money ${today}.html") }, { saveAs(keepSheet, "My transactions ${today}.csv") }, { pages = pages + Page.FIND }, { pages = pages + Page.NOTES }, { pages = pages + Page.ERASE },
                        ))
                        Page.FIND -> FindScreen(app.money.data)
                        Page.MONTHS -> MonthsScreen(money.data, today, month)
                        Page.NOTES -> {
                            var notes by remember { mutableStateOf(Notes.read()) }
                            NotesScreen(notes, ::share) { Notes.clear(); notes = Notes.read() }
                        }
                        Page.ERASE -> EraseScreen(
                            app.backups.on, app.chatGpt.signedIn, alertsOn, ::eraseOutside, { start(ALERTS) },
                            { runCatching { startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) } },
                        ) {
                            // So that the widget doesn't go on showing the last number.
                            app.money.forget()
                            getSystemService(ActivityManager::class.java).clearApplicationUserData()
                        }
                        Page.FIT -> figures.outlook?.let { FitScreen(money.data, it, remember(money.data, today) { money.data.toSpare(today) }, today) }
                        Page.ADD -> AddGoalScreen(money.data.goals.any { it.isTfsa }, money.data.goals.any { it.resp != null }) { sort, tfsa -> newGoal(sort = sort, tfsa = tfsa) }
                        Page.GOAL -> GoalScreen(money, goal, today, { money.change { d -> d.copy(draft = d.goals.find { it.id == goal }) }; start(GOAL) }, { pages = pages.dropLast(1) })
                        Page.REMINDERS -> RemindersScreen(prefs, nudges, { scope.launch { nudges = askForNudges(); if (!nudges) openNudgeSetting() } }, { Morning.plan(this@MainActivity, ExistingWorkPolicy.REPLACE) }) { Nudges.example(this@MainActivity) }
                        null -> when (tab) {
                            Tab.HOME -> HomeScreen(prefs.demo, today, action, bank, figures.outlook?.takeIf { money.data.plan.ready && money.data.hasEntries }, money.data.goals.isNotEmpty(), NumberActions(usual, { pages = listOf(Page.TAPS) }, money.data.cardsDue(today), ::openCard, ::openRegular, { tab = Tab.AFFORD }, { tab = Tab.GOALS },
                                money.data.accounts.filter { it.plans && it.aside >= 5_00 }.map { CardDue(it.id, it.called, today, it.toPay()) }, { clearing = it; start(CLEAR) },
                                money.data.accounts.filter { it.kind == Kind.CARD && it.carried == null && (it.balance ?: 0) != 0L }.map { it.id to it.called },
                                Cents(money.data.accounts.filter { it.kind == Kind.SAVINGS && it.fund == null }.sumOf { maxOf(0, it.balance ?: 0) }), figures.outlook?.let(money.data::behind) != null, money.data.counted(figures.found).count { it.income }, { pages = listOf(Page.FIT) },
                                money.data.latest?.takeIf { (prefs.demo || Visit.step == null) && it.day > today.toEpochDay() - 5 }, { money.change { it.copy(latest = null) } },
                                months.main()?.let { m -> "${m.called(today)}${if (m.whole || m.to.plusDays(1).dayOfMonth == 1) "" else " so far"}: about ${m.spent.nearestDollars()} besides bills" }, { month = null; pages = listOf(Page.MONTHS) }), { if (left?.first?.id == NUMBER) running = NUMBER else start(NUMBER) }, { pages = listOf(Page.SETTINGS) }, { prefs.demo = true }, { start(RESTORE) })
                            Tab.BILLS -> BillsScreen(bank, prefs.demo, { start(NUMBER) }) {
                                RealBills(money.data, figures, today, ::openRegular, { pages = listOf(Page.MISSING) }, ::openCard) { pages = listOf(Page.RENEWS) }
                            }
                            Tab.AFFORD -> if (figures.outlook != null && money.data.plan.ready && money.data.hasEntries) AffordScreen(money.data, today, { pages = listOf(Page.FLOOR) }, { pages = listOf(Page.FIT) }) { price -> newGoal(price) }
                            else AffordFirst(bank) { if (left?.first?.id == NUMBER) running = NUMBER else start(NUMBER) }
                            Tab.GOALS -> GoalsScreen(money, today, remember(money.data, today) { money.data.toSpare(today) }, { offer(SPARE); start(SPARE) }, { pages = listOf(Page.FIT) }, { pages = listOf(Page.ADD) }, { start(KEEP) }) { goal = it; pages = listOf(Page.GOAL) }
                            Tab.ASK -> AskFirst { start(CHATGPT) }
                        }
                    }
                }
            }
            // What scrolls fades away before it reaches the bar, so that nothing shows around or under it.
            if (page == null && !(asking && typing)) Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(0f to Look.colors.ground.copy(alpha = 0f), 0.3f to Look.colors.ground)).navigationBarsPadding().height(104.dp),
            )
            if (page == null && !(asking && typing)) Tabs(tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
        }
    }

    @Composable
    private fun Tabs(now: Tab, onPick: (Tab) -> Unit, modifier: Modifier) {
        val bar = Look.colors.bar
        // Five words have to fit next to each other, so these stop growing a little earlier than the rest.
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, 1.4f))) { Row(
            modifier.navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 12.dp).fillMaxWidth()
                .clip(RoundedCornerShape(26.dp)).background(bar.fill).padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
            for (t in Tab.entries) {
                val on = t == now
                val tint = if (on) bar.fill else bar.soft
                Column(
                    Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (on) bar.on else bar.fill)
                        .selectable(on, role = Role.Tab) { onPick(t) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        when (t) {
                            Tab.HOME -> Icons.home
                            Tab.BILLS -> Icons.bills
                            Tab.AFFORD -> Icons.afford
                            Tab.GOALS -> Icons.goals
                            Tab.ASK -> Icons.ask
                        },
                        contentDescription = null, tint = tint, modifier = Modifier.size(22.dp),
                    )
                    Text(t.label, style = Type.small, color = tint)
                }
            }
        } }
    }

    private companion object {
        const val SECOND_LOOK = "second"
        const val MONTH = "month "
        const val REMIND = "remind"
        const val HOUR = "remind hour"
        const val LOCK = "lock"
        const val HIDDEN = "widget hidden"
        const val ON_HOME = "widget"
        const val RUNNING = "running"
        const val LATE_BILL = "late "
        const val MAYBE = "maybe "
        const val UNSURE = "unsure "
        const val GAP = "gap "
        const val LEFT = "left "
        const val NOT_A_BILL = "not a bill "
    }
}
