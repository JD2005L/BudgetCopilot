package io.github.jd2005l.budgetcopilot.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.Prefs
import io.github.jd2005l.budgetcopilot.bank.BANK_APP
import io.github.jd2005l.budgetcopilot.bank.BankPage
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.withSpace
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.bank.balanceIs
import io.github.jd2005l.budgetcopilot.bank.nothingIn
import io.github.jd2005l.budgetcopilot.ui.AmountField
import io.github.jd2005l.budgetcopilot.ui.KindPlaces
import io.github.jd2005l.budgetcopilot.ui.many
import io.github.jd2005l.budgetcopilot.ui.one
import io.github.jd2005l.budgetcopilot.ui.readTyped
import java.time.LocalDate
import io.github.jd2005l.budgetcopilot.ui.VisitPlaces
import io.github.jd2005l.budgetcopilot.ui.Group
import io.github.jd2005l.budgetcopilot.ui.RepeatWords
import io.github.jd2005l.budgetcopilot.ui.SwitchRow
import io.github.jd2005l.budgetcopilot.bank.PhoneSetting
import io.github.jd2005l.budgetcopilot.bank.Question
import io.github.jd2005l.budgetcopilot.bank.Visit
import io.github.jd2005l.budgetcopilot.ui.BlockCard
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.Paint
import io.github.jd2005l.budgetcopilot.ui.Type

const val BANK = "bank"
const val ALERTS = "alerts"
const val LINK = "link"

@Composable
private fun card() = Paint(Look.colors.card, Look.colors.ink, Look.colors.quiet)

/** Fetching transactions: the visit to the bank's site, then a few questions while it's fresh. */
fun bankGuide(money: Money, prefs: Prefs) = Guide(
    BANK,
    "fetching your transactions",
    listOf(
        Step(
            "start",
            Block.MAIN,
            { "Let's fetch your transactions from Scotiabank." },
            { "It takes about ten minutes this first time. If the bank asks for dates, choose the longest it offers." },
            { BigIcon(Icons.down, Look.colors.main) },
            { "Next" },
            act = {
                Visit.begin()
                // The two most people have. The next steps add or take away.
                if (money.data.accounts.isEmpty()) money.change { it.withSpace(Kind.CHEQUING).withSpace(Kind.CARD) }
                Done.Next
            },
            notNeeded = { money.data.plan.ready },
            help = Help(
                "Your bank can save a list of your transactions as a file. This guide helps you get that file, and the app reads it.",
                "Press the X to stop. Nothing has started yet.",
            ),
        ),
    ) + Kind.entries.map { kindStep(money, it) } + listOf(
        Step(
            "try",
            Block.MAIN,
            { "Want to try something new? The app can repeat your taps." },
            { "It's experimental. Chrome works as always if you'd rather not, and you can change your mind at any import." },
            { RepeatWords() },
            { "Try it" },
            act = {
                prefs.bankWay = Prefs.REPEAT
                if (money.data.plan.ready) {
                    Visit.begin()
                    Visit.open(it)
                }
                Done.Next
            },
            skip = "No, use Chrome",
            onSkip = { prefs.bankWay = Prefs.CHROME },
            notNeeded = { prefs.bankWay != null },
            wordsFirst = true,
            help = Help(
                "Getting the files is the same few taps every time. This lets the app do them after you've signed in. If a page looks different, it stops and asks you to show it again.",
                "Not sure? Use Chrome. There, your phone keeps this app away from the bank's page, and your files come in just the same.",
            ),
        ),
        // Every time after the first. The bank is opened along with this page, so it's only seen after closing Chrome partway.
        Step(
            "again",
            Block.IN,
            { if (prefs.repeats) "Sign in, and the app taps the rest." else "Sign in, and the bar does the counting." },
            { if (prefs.repeats) "The first time, you show it how to get each file." else "One line for each account. When its file is in, the bar moves on by itself." },
            {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    VisitPlaces(money)
                    RepeatChoice(prefs)
                }
            },
            { if (Visit.step == null) "Open Scotiabank" else "Carry on at Scotiabank" },
            act = {
                if (money.data.accounts.none { !it.skip }) Done.Problem("Turn on at least one account first.")
                else {
                    if (Visit.step == null) Visit.begin()
                    Visit.open(it)
                }
            },
            skip = "That's enough",
            doneWhen = { Visit.finished },
            notNeeded = { !money.data.plan.ready },
            wordsFirst = true,
            help = Help(
                "The guide visits each of these in turn, and keeps their transactions apart. You sign in on the bank's own page, and that part stays yours.",
                "Turn off one that never changes, and it's left out until you turn it on again. A new account goes in with Add an account.",
            ),
        ),
        Step(
            "visit",
            Block.BILL,
            { "Follow the bar at the bottom." },
            { if (prefs.repeats) "The bank's own page opens, and you sign in there. Then show the app how to get each file. It notes what you tap, never what you type." else "Your bank opens in Chrome. The bar at the bottom says what to tap next. You sign in on the bank's own page, and this app never sees your password. If your phone asks which app opens a file, choose BudgetCopilot." },
            {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BarPicture()
                    RepeatChoice(prefs)
                }
            },
            { if (Visit.step == null) "Open Scotiabank" else "Carry on at Scotiabank" },
            act = { Visit.open(it) },
            skip = "Skip this part",
            doneWhen = { Visit.finished },
            notNeeded = { money.data.plan.ready },
            help = Help(
                "The page is Scotiabank's own. In Chrome, the app can't see it or tap anything on it, and all it gets is a file when you tap Open. With Repeat my download on, the page is inside this app instead.",
                "If you close Chrome partway, press the button again. It carries on at the same step.",
            ),
        ),
        question(money, Question.PASSWORD, Block.IN),
        question(money, Question.CODE, Block.IN),
        question(money, Question.FOUND, Block.IN),
        question(money, Question.KINDS, Block.IN),
        question(money, Question.WORDS, Block.IN),
        Step(
            "done",
            Block.MAIN,
            { "That's it. Your transactions are in." },
            null,
            { BigIcon(Icons.check, Look.colors.main) },
            { "Next" },
            // Home says what came in.
            notNeeded = { money.data.plan.ready },
            help = Help("Next comes your number, worked out from these.", "Press Next. You can see every transaction under Settings, Your Scotiabank transactions."),
        ),
    ),
)

/** The way back in for a no, and the way out for a yes, where the bank is opened. */
@Composable
private fun RepeatChoice(prefs: Prefs) = Group {
    SwitchRow("Repeat my download", if (prefs.repeats) "Experimental. The bank's page opens inside this app. Off: in Chrome." else "Experimental. The app taps what you show it once, on the bank's page inside this app. Scotiabank hasn't approved it.", prefs.repeats) {
        prefs.bankWay = if (it) Prefs.REPEAT else Prefs.CHROME
        if (!it) BankPage.forget()
    }
}

/** One kind of account at a time, until there are no more of it. */
private fun kindStep(money: Money, kind: Kind) = Step(
    "accounts-${kind.name.lowercase()}",
    Block.IN,
    { if (money.data.accounts.none { it.kind == kind }) "Do you have ${kind.one} there?" else "Any more ${kind.many}?" },
    { if (money.data.accounts.none { it.kind == kind }) "It counts even with no transactions yet." else "Use the name the bank shows, so it's easy to spot. The nickname is what this app calls it." },
    { KindPlaces(money, kind) },
    { if (money.data.accounts.none { it.kind == kind }) "No" else "No, that's all" },
    act = { if (kind == Kind.entries.last() && money.data.accounts.isEmpty()) Done.Problem("Add at least one account first. Go back with a swipe, or add one here.") else Done.Next },
    notNeeded = { money.data.plan.ready },
    wordsFirst = true,
    help = Help(
        "The guide visits each account in turn, and keeps their transactions apart. You can have more than one of a kind.",
        "Not sure? Go on. You can add more at any time under Settings, Your Scotiabank transactions.",
    ),
)

/** Linking accounts that have nothing to download: their balance is enough. [id] is one to update. */
fun linkGuide(money: Money, id: String?): Guide? {
    val which = id?.let { listOfNotNull(money.data.account(it)) } ?: money.data.accounts.filter { !it.linked }
    if (which.isEmpty()) return null
    val typed = mutableMapOf<String, String>()
    return Guide(
        LINK,
        "linking an account",
        which.map { a ->
            Step(
                "link-${a.id}",
                if (a.kind.owed) Block.BILL else Block.IN,
                { if (a.kind.owed) "How much is owed on ${a.called}?" else "How much is in ${a.called}?" },
                { "Type what the bank shows. That links it, with no download needed." },
                { AmountField(if (a.kind.owed) "Amount owed" else "Balance", typed[a.id].orEmpty(), focus = true) { typed[a.id] = it } },
                { "Link it" },
                act = {
                    val cents = readTyped(typed[a.id].orEmpty())
                    if (cents == null) Done.Problem("Type an amount, like 420.50. If it's empty, type 0.")
                    else {
                        val today = LocalDate.now()
                        money.change { it.nothingIn(a.id, today).balanceIs(a.id, cents, today) }
                        Done.Next
                    }
                },
                skip = "Not now",
                wordsFirst = true,
                help = Help("Some accounts have nothing to download. The balance is enough to count them.", "It's in the Scotiabank app, on its first screen. Don't have this account? Press Not now, then remove it under Settings, Your Scotiabank transactions."),
            )
        },
    )
}

/** Letting the app read the bank app's purchase alerts. Each phone setting opens by itself and comes back by itself. */
fun alertsGuide(money: Money) = Guide(
    ALERTS,
    "setting up bank alerts",
    listOf(
        Step(
            "what",
            Block.MAIN,
            { "Let purchases count the moment they happen." },
            { "The Scotiabank app can send an alert for each purchase. BudgetCopilot can read those alerts and take each one off your number right away. It drops every other notification unread." },
            { BigIcon(Icons.bell, Look.colors.main) },
            { "Next" },
            help = Help(
                "Downloads from the bank are a few days apart. Alerts fill the gap in between.",
                "This is a choice. Press the X to leave it off, and downloads still work.",
            ),
        ),
        Step(
            "try",
            Block.BILL,
            { "Tap the switch. Your phone will say no." },
            { "That's expected the first time, for an app from outside the Play Store. Tap Close, then swipe back to this guide." },
            { PhoneRow("Allow notification access", false) },
            { "Open the switch" },
            act = {
                PhoneSetting.sentTo("try")
                PhoneSetting.openAlerts(it)
                PhoneSetting.comeBackWhen(it) { PhoneSetting.alertsAllowed(it) }
                Done.Stay
            },
            skip = "It said no",
            doneWhen = { PhoneSetting.backFrom("try") || PhoneSetting.alertsAllowed(it) },
            notNeeded = { PhoneSetting.alertsAllowed(it) },
            help = Help(
                "Android only offers the next step after it has said no once.",
                "If the switch turns on straight away, even better. The guide skips ahead by itself.",
            ),
        ),
        Step(
            "unblock",
            Block.PRESS,
            { "Tap the three dots, then \"Allow restricted settings\"." },
            { "The dots are at the top right. Your phone asks for your fingerprint or PIN. Then swipe back to this guide." },
            { PhoneRow("Allow restricted settings", null) },
            { "Open that page" },
            act = {
                PhoneSetting.sentTo("unblock")
                PhoneSetting.openAppInfo(it)
                Done.Stay
            },
            skip = "I did that",
            doneWhen = { PhoneSetting.backFrom("unblock") || PhoneSetting.alertsAllowed(it) },
            notNeeded = { PhoneSetting.alertsAllowed(it) },
            help = Help(
                "Android keeps this switch locked for apps that didn't come from the Play Store. This unlocks it for BudgetCopilot only.",
                "If there are no three dots, swipe back twice and tap the switch once more. They only appear after your phone has said no.",
            ),
        ),
        Step(
            "allow",
            Block.BILL,
            { "Now turn the switch on, and tap Allow." },
            { "Your phone lists everything such an app could do. This one reads the Scotiabank app's alerts and nothing else." },
            { PhoneRow("Allow notification access", true) },
            { "Open the switch" },
            act = {
                PhoneSetting.openAlerts(it)
                PhoneSetting.comeBackWhen(it) { PhoneSetting.alertsAllowed(it) }
                Done.Stay
            },
            doneWhen = { PhoneSetting.alertsAllowed(it) },
            notNeeded = { PhoneSetting.alertsAllowed(it) },
            help = Help(
                "Android has one switch for all notifications, not one per app. The code that drops everything not from Scotiabank is short, and public.",
                "If your phone says no again, swipe back twice and do the three dots step once more. You can turn the switch off at any time, on the same screen.",
            ),
        ),
        Step(
            "bank",
            Block.IN,
            { "Turn on purchase alerts in the Scotiabank app." },
            { "Look for Alerts or Notifications in its settings. Choose the lowest amount it offers, for your debit card and your credit card. Then come back here." },
            { BigIcon(Icons.phone, Look.colors.income) },
            { "Open the Scotiabank app" },
            act = { activity ->
                val open = activity.packageManager.getLaunchIntentForPackage(BANK_APP)
                if (open == null) Done.Problem("The Scotiabank app isn't on this phone. Install it from the Play Store first, or press Next to skip this.")
                else {
                    activity.startActivity(open)
                    Done.Stay
                }
            },
            skip = "Next",
            help = Help(
                "The alerts come from the bank's own app, so they are switched on there.",
                "Every version of the bank's app puts this somewhere else. Try the menu, then Settings, then Alerts.",
            ),
        ),
        question(money, Question.ALERTS, Block.IN),
        Step(
            "wait",
            Block.MAIN,
            { "Now just use your card as usual." },
            { "When the first alert comes, the app reads it and tells you." },
            { BigIcon(Icons.check, Look.colors.main) },
            { "Done" },
            help = Help("There is nothing to do until your next purchase.", "If an alert shows on your phone but not in the app, open Your bank and look at the results page."),
        ),
    ),
)

private fun question(money: Money, q: Question, block: Block) = Step(
    q.name.lowercase(),
    block,
    { q.ask },
    if (q.choices.isEmpty()) ({ "Leave out names and account numbers." }) else if (q.many) ({ "Tap all that were there." }) else null,
    { Answer(q, money.data.check.answers[q.name].orEmpty()) { a -> money.change { it.copy(check = it.check.copy(answers = it.check.answers + (q.name to a))) } } },
    { "Next" },
    // Once is enough: later visits are only about the transactions.
    notNeeded = { q != Question.ALERTS && money.data.plan.ready },
    help = Help(
        "Every bank's site is a little different. Your answers help the guide match yours. They stay on this phone unless you share them.",
        "Not sure? Press Next and leave it empty.",
    ),
)

@Composable
private fun Answer(q: Question, now: String, onChange: (String) -> Unit) {
    val c = card()
    if (q.choices.isEmpty()) {
        var words by remember { mutableStateOf(now) }
        BasicTextField(
            words,
            {
                words = it.take(400)
                onChange(words)
            },
            Modifier.fillMaxWidth().heightIn(min = 160.dp).clip(RoundedCornerShape(22.dp)).background(c.fill).padding(18.dp).semantics { contentDescription = q.ask },
            textStyle = Type.lead.copy(color = c.on),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(c.on),
        )
        return
    }
    val picked = now.split(", ").filter { it.isNotEmpty() }.toSet().let { p -> if (q.many) p else q.choices.filter { it == now }.toSet() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        q.choices.forEach { choice ->
            val on = choice in picked
            val paint = if (on) Look.colors.dark else c
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(18.dp)).background(paint.fill)
                    .toggleable(on, role = if (q.many) Role.Checkbox else Role.RadioButton) { yes ->
                        onChange(if (q.many) q.choices.filter { it in if (yes) picked + choice else picked - choice }.joinToString(", ") else choice)
                    }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(choice, style = Type.strong, color = paint.on, modifier = Modifier.weight(1f))
                if (on) Icon(Icons.check, null, Modifier.size(20.dp), tint = paint.on)
            }
        }
    }
}

@Composable
private fun BarPicture() {
    val c = Look.colors.main
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BlockCard(card(), Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Scotiabank", style = Type.name, color = Look.colors.ink)
                Text("The bank's own page", style = Type.body, color = Look.colors.quiet)
            }
        }
        BlockCard(c, Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Step 2 of 6", style = Type.small, color = c.soft)
                    Text("Tap Chequing", style = Type.strong, color = c.on)
                }
                Text("Done", style = Type.strong, color = Look.colors.press.on, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Look.colors.press.fill).padding(horizontal = 16.dp, vertical = 12.dp))
            }
        }
    }
}

/** The one line to look for on Android's own screen. */
@Composable
fun PhoneRow(text: String, switch: Boolean?) {
    val c = card()
    BlockCard(c, Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text, style = Type.strong, color = c.on, modifier = Modifier.weight(1f))
            if (switch != null) androidx.compose.material3.Switch(switch, null) else Text("⋮", style = Type.say, color = c.on)
        }
    }
}
