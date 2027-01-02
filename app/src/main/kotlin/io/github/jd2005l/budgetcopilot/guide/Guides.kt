package io.github.jd2005l.budgetcopilot.guide

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.github.jd2005l.budgetcopilot.NumberWidget
import io.github.jd2005l.budgetcopilot.ui.plain
import io.github.jd2005l.budgetcopilot.ui.SmallButton
import io.github.jd2005l.budgetcopilot.ai.Found
import io.github.jd2005l.budgetcopilot.ai.Reviews
import io.github.jd2005l.budgetcopilot.ai.answers
import io.github.jd2005l.budgetcopilot.ai.anythingElse
import io.github.jd2005l.budgetcopilot.ui.AnswerLine
import io.github.jd2005l.budgetcopilot.ui.verdict
import io.github.jd2005l.budgetcopilot.ai.ChatGpt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.BuildConfig
import io.github.jd2005l.budgetcopilot.Nudges
import io.github.jd2005l.budgetcopilot.Prefs
import io.github.jd2005l.budgetcopilot.bank.PhoneSetting
import io.github.jd2005l.budgetcopilot.lock.Lock
import io.github.jd2005l.budgetcopilot.lock.confirmItsYou
import io.github.jd2005l.budgetcopilot.lock.phoneHasLock
import io.github.jd2005l.budgetcopilot.ui.BlockCard
import io.github.jd2005l.budgetcopilot.ui.ColourChoices
import io.github.jd2005l.budgetcopilot.ui.Colours
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.SwitchRow
import io.github.jd2005l.budgetcopilot.ui.Shade
import io.github.jd2005l.budgetcopilot.ui.LookChoices
import io.github.jd2005l.budgetcopilot.ui.HourChoice
import io.github.jd2005l.budgetcopilot.ui.Paint
import io.github.jd2005l.budgetcopilot.ui.QuietButton
import io.github.jd2005l.budgetcopilot.ui.Type
import io.github.jd2005l.budgetcopilot.update.GitHub
import io.github.jd2005l.budgetcopilot.update.Updates

const val WELCOME = "welcome"
const val UPDATE = "update"

/** Android 17 shows two choices where older versions have one switch. */
private val ALLOW_IS_A_CHOICE = Build.VERSION.SDK_INT >= 37

@Composable
internal fun BigIcon(icon: ImageVector, paint: Paint) =
    Icon(icon, contentDescription = null, tint = paint.on, modifier = Modifier.size(150.dp))

/** A small made-up version of the home figure. */
@Composable
private fun FigurePicture() {
    val c = Look.colors.main
    Column(Modifier.fillMaxWidth()) {
        Text("You can spend", style = Type.lead, color = c.soft)
        Text("$53", style = Type.figure.copy(fontSize = Type.say.fontSize * 3.6f, lineHeight = Type.say.fontSize * 3.7f), color = c.on)
        Text("a day until payday", style = Type.lead, color = c.on)
    }
}

@Composable
private fun WhoPicture() {
    val c = Look.colors.income
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((who, sees) in listOf("You" to true, "Whoever made this app" to false, "Advertisers" to false, "Anyone else" to false)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(if (sees) Icons.check else Icons.close, if (sees) "Can see" else "Can't see", Modifier.size(30.dp), tint = c.on)
                Text(who, style = Type.title, color = c.on)
            }
        }
    }
}

/** What this app does, who can see what, and the lock. */
fun welcomeGuide(prefs: Prefs, askForNudges: suspend () -> Boolean, onColour: (Colours) -> Unit, onShade: (Shade) -> Unit) = Guide(
    WELCOME,
    "the welcome",
    listOf(
        Step(
            "number",
            Block.MAIN,
            { "One number tells you what's safe to spend." },
            { "Bills, savings and what's on your Visa are already taken off." },
            { FigurePicture() },
            { "Next" },
            help = Help("It shows what the app is for. There is nothing to do here.", "Press Next. You can come back to any of this from Settings."),
        ),
        Step(
            "who",
            Block.IN,
            { "Only you can see what's in here." },
            { "It stays on this phone. Settings always shows who can see what." },
            { WhoPicture() },
            { "Next" },
            help = Help(
                "It says where your information is kept. The app has no account to sign up for and no company behind it.",
                "Press Next. The full list is under Settings, Who can see my data.",
            ),
        ),
        Step(
            "lock",
            Block.BILL,
            { "Lock it with your fingerprint." },
            { "Your face or your phone's PIN work too." },
            { BigIcon(Icons.lock, Look.colors.bill) },
            { "Turn on the lock" },
            act = { activity ->
                when {
                    !phoneHasLock(activity) -> {
                        activity.startActivity(Intent(Settings.ACTION_BIOMETRIC_ENROLL))
                        Done.Problem("Your phone has no lock of its own yet, so it is asking you to add one. Do that, come back here, and press the button again.")
                    }
                    confirmItsYou(activity, "Turn on the lock") -> {
                        Lock.unlocked()
                        prefs.lock = true
                        NumberWidget.refresh(activity)
                        Done.Next
                    }
                    else -> Done.Problem("That didn't go through, so the lock is still off. Try again, or press Not now.")
                }
            },
            skip = "Not now",
            notNeeded = { prefs.lock },
            help = Help(
                "With the lock on, the app asks for your fingerprint each time it opens. Your fingerprint stays with your phone. The app only hears yes or no.",
                "Press Not now to skip it. You can turn it on later in Settings.",
            ),
        ),
        Step(
            "nudges",
            Block.PRESS,
            { "Get a quiet nudge when something needs you." },
            { "Not often, and never at night. Pick the hour that suits you." },
            {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
                    BigIcon(Icons.bell, Look.colors.press)
                    HourChoice(prefs) { }
                }
            },
            { "Allow notifications" },
            act = {
                if (askForNudges()) Done.Next
                else Done.Problem("Notifications are off. That's fine: press Not now to carry on without them.")
            },
            skip = "Not now",
            notNeeded = { Nudges.allowed(it) },
            help = Help(
                "It lets the app send a short, quiet message, such as when an update is ready.",
                "Press Not now to skip it. If your phone doesn't ask, it was turned down before, and that's fine too.",
            ),
        ),
        Step(
            "colours",
            Block.IN,
            { "Pick your colours." },
            { "Tap a set to put it on. You can change it later in Settings." },
            {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    LookChoices(Shade.of(prefs.shade), onShade, prefs.motion) { prefs.motion = it }
                    ColourChoices(Colours.of(prefs.colours), onColour)
                }
            },
            { "Next" },
            wordsFirst = true,
            help = Help(
                "It only changes how the app looks. Each colour keeps its meaning: one for what you can spend, one for bills, one for money coming in and one for buttons.",
                "Press Next to keep the set that has the thick border.",
            ),
        ),
        Step(
            "ready",
            Block.MAIN,
            { "Now bring in your Scotiabank transactions." },
            { "A guide does it with you. Or look around with made-up numbers first." },
            { BigIcon(Icons.down, Look.colors.main) },
            { "Import from Scotiabank" },
            act = {
                prefs.demo = false
                Done.Next
            },
            skip = "Look around first",
            onSkip = { prefs.demo = true },
            help = Help(
                "The app works from the list of transactions your bank keeps. You sign in on the bank's own page, and this app never sees your password.",
                "Press Look around first. Import from Scotiabank stays near the top of the home screen.",
            ),
        ),
    ),
)

@Composable
private fun ChangesPicture(prefs: Prefs, updates: Updates, activity: Activity, onConnect: (() -> Unit)?, onSeen: () -> Unit) {
    val r = updates.ready ?: return
    // ChatGPT starts reading now, so that its answer is there by the next step.
    LaunchedEffect(r.versionName) { onSeen() }
    val c = Look.colors.income
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val all = r.since(BuildConfig.VERSION_NAME)
        all.forEachIndexed { i, one ->
            if (all.size > 1) Text(if (i == 0) "Newest" else "Also new, from ${one.versionName}", Modifier.padding(top = if (i == 0) 0.dp else 10.dp), style = Type.name, color = c.on)
            one.changes.forEach {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.check, null, Modifier.padding(top = 2.dp).size(22.dp), tint = c.on)
                    Text(it, style = Type.lead, color = c.on)
                }
            }
        }
        BlockCard(Paint(Look.colors.card, Look.colors.ink, Look.colors.quiet), Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column {
                QuietButton("See every change in the source", { openWeb(activity, GitHub.changesUrl(BuildConfig.VERSION_NAME, r.versionName)) }, Modifier.fillMaxWidth())
                if (onConnect != null) QuietButton("Have my ChatGPT check my privacy first", onConnect, Modifier.fillMaxWidth())
                QuietButton("Ask another AI app about this update", { askMyAi(activity, r.versionName) }, Modifier.fillMaxWidth())
                SwitchRow("Look for updates", "Daily, and when you open the app. You decide about each one.", prefs.lookForUpdates) {
                    prefs.lookForUpdates = it
                    updates.scheduleDailyLook()
                }
            }
        }
    }
}

@Composable
private fun ReviewPicture(reviews: Reviews, onAgain: () -> Unit) {
    val c = Look.colors.income
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        reviews.found().forEach { Text(it, style = Type.strong, color = c.on) }
        PrivacyReport(reviews, c.on, onAgain)
    }
}

/** Each question about who sees what, with ChatGPT's answer for this update, or how far it is. */
@Composable
private fun PrivacyReport(reviews: Reviews, on: Color, onAgain: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val problem = reviews.problem
        BlockCard(Paint(Look.colors.card, Look.colors.ink, Look.colors.quiet), Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (problem != null) {
                    Text(problem.why, style = Type.body, color = Look.colors.ink)
                    SmallButton("Try again", onAgain)
                } else if (!reviews.done) Text("This can take a few minutes. You can leave this page, but keep the app open.", style = Type.body, color = Look.colors.ink)
                else {
                    val answers = answers(reviews.text)
                    Text(verdict(answers, update = true), style = Type.name, color = Look.colors.ink)
                    anythingElse(reviews.text)?.let { Text("It adds: ${it.replace("**", "")}", style = Type.body, color = Look.colors.ink) }
                    // What needs a look comes first.
                    answers.entries.sortedBy { (_, a) -> listOf(Found.YES, Found.UNSURE, Found.NO).indexOf(a.found) }.forEach { (q, a) ->
                        Column {
                            Text(q.title, style = Type.strong, color = Look.colors.ink)
                            AnswerLine(a)
                        }
                    }
                }
            }
        }
        reviews.far()?.let { Text(it, style = Type.small, color = on) }
    }
}

/** What changed, the phone's permission if it's missing, then install. */
fun updateGuide(prefs: Prefs, updates: Updates, reviews: Reviews, gpt: ChatGpt, onConnect: () -> Unit) = Guide(
    UPDATE,
    "the update",
    listOf(
        Step(
            "changes",
            Block.IN,
            { "Here's what's new in ${updates.ready?.versionName ?: "this version"}." },
            { "Nothing is installed unless you say so." },
            { ChangesPicture(prefs, updates, activityOf(), if (gpt.signedIn) null else onConnect) { updates.ready?.let { reviews.start(it) } } },
            { "Continue" },
            help = Help(
                "You decide about every update. The list says what changed in plain words. You can also open the exact changes, or have your own AI read them and tell you what it thinks. An AI's answer is advice, and it can be wrong.",
                "Press the X to leave this version alone. The one you have keeps working.",
            ),
        ),
        Step(
            "review",
            Block.IN,
            { if (reviews.problem != null) "ChatGPT couldn't finish the privacy report." else if (reviews.done) "Here's your ChatGPT's privacy report." else "Your ChatGPT is checking your privacy." },
            { if (reviews.done) "This is advice, and it can be wrong. You decide." else "It reads the public source for this update. None of your money is sent." },
            { ReviewPicture(reviews) { updates.ready?.let { reviews.start(it, again = true) } } },
            { if (reviews.done || reviews.problem != null) "Continue" else "Continue without waiting" },
            notNeeded = { !gpt.signedIn },
            wordsFirst = true,
            help = Help(
                "The app fetches every line of source that changed, for exactly the build on offer, and your own ChatGPT reads all of it for you and reports on your privacy: what leaves your phone, who gets it and what is taken out first. The two lines at the top are checked by the app itself.",
                "You can carry on without it, or press the X to leave this version alone. The one you have keeps working.",
            ),
        ),
        Step(
            "allow",
            Block.BILL,
            { if (ALLOW_IS_A_CHOICE) "Tap \"Always allow\"." else "Switch on \"Allow from this source\"." },
            { "Your phone asks this once. It's on the next screen, and this guide comes back by itself." },
            { PhoneRow(if (ALLOW_IS_A_CHOICE) "Always allow" else "Allow from this source", if (ALLOW_IS_A_CHOICE) null else true) },
            { "Open that screen" },
            act = { activity ->
                updates.openInstallSetting(activity)
                PhoneSetting.comeBackWhen(activity) { updates.mayInstall() }
                Done.Stay
            },
            doneWhen = { updates.mayInstall() },
            notNeeded = { updates.mayInstall() },
            help = Help(
                "Android asks before any app may install an update. This lets BudgetCopilot update itself, and only itself: it refuses any file that isn't a newer BudgetCopilot signed with the same key.",
                "If you see a list of apps instead, tap BudgetCopilot first. Swipe back if you'd rather not.",
            ),
        ),
        Step(
            "install",
            Block.MAIN,
            { "Ready to install." },
            { "It takes about a minute, then the app closes. Tap the notification, or the app's icon, to open it again." },
            { InstallPicture(updates) },
            { if (updates.progress != null) "Installing" else "Install" },
            act = { updates.install() },
            help = Help(
                "The app downloads the new version from its public page, checks that it is the real one, and hands it to your phone to install. Everything you've set stays as it is.",
                "If it stops, nothing has changed and the version you have still works. Try again when you have a good connection.",
            ),
        ),
    ),
)

@Composable
internal fun activityOf(): Activity = androidx.activity.compose.LocalActivity.current!!

@Composable
private fun InstallPicture(updates: Updates) {
    val c = Look.colors.main
    val p = updates.progress
    if (p == null) BigIcon(Icons.down, c)
    else Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${(p * 100).toInt()}%", style = Type.figure.copy(fontSize = Type.say.fontSize * 2.6f, lineHeight = Type.say.fontSize * 2.8f), color = c.on)
        Text(if (p < 1f) "Downloading" else "Checking and installing", style = Type.lead, color = c.on)
    }
}

fun openWeb(ctx: Context, address: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
    } catch (_: ActivityNotFoundException) {
        // A phone with no browser at all: there is nothing to open it with.
    }
}

/** Hands a ready-made question to whichever AI app is picked. It holds no personal information. */
fun askMyAi(ctx: Context, newVersion: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, reviewQuestion(BuildConfig.VERSION_NAME, newVersion))
    ctx.startActivity(Intent.createChooser(send, "Ask my AI"))
}

fun reviewQuestion(from: String, to: String) = """
    I use BudgetCopilot, an open-source Android app that keeps my budget on my phone. It wants to update from version $from to $to. Please read the source changes here:
    ${GitHub.changesUrl(from, to)}

    Tell me in plain words, about my privacy only:
    1. What information leaves my phone, who gets it, and what is taken out first?
    2. Does this update change any of that, or who can see my data?
    3. Does the app contact any new internet address?
    4. Does it ask my phone for any new permission?
    5. Is there any privacy concern I should know about before installing it?

    If you can't open the link or can't see all of the changes, say so instead of guessing.
""".trimIndent()
