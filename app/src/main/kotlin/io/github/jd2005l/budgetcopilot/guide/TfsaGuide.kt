package io.github.jd2005l.budgetcopilot.guide

import android.content.ActivityNotFoundException
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.Put
import io.github.jd2005l.budgetcopilot.bank.Tfsa
import io.github.jd2005l.budgetcopilot.bank.goalPay
import io.github.jd2005l.budgetcopilot.bank.isTfsa
import io.github.jd2005l.budgetcopilot.bank.tfsaYear
import io.github.jd2005l.budgetcopilot.bank.withDraft
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.easyAmount
import io.github.jd2005l.budgetcopilot.money.roomSince
import io.github.jd2005l.budgetcopilot.ui.AmountField
import io.github.jd2005l.budgetcopilot.ui.GoalEffect
import io.github.jd2005l.budgetcopilot.ui.Group
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.QuietButton
import io.github.jd2005l.budgetcopilot.ui.SwitchRow
import io.github.jd2005l.budgetcopilot.ui.WordField
import io.github.jd2005l.budgetcopilot.ui.readTyped
import java.time.LocalDate

/** A new one has nothing in it, so its worth is known; for one that exists already it has to be asked. */
val NEW_TFSA get() = LocalDate.now().toEpochDay().let { Tfsa(seen = it, first = it, since = it - 1) }

/** Someone's tax-free savings account: how much may still go in, what it is worth, and a bit each payday. */
internal fun tfsaGuide(money: Money): Guide {
    fun draft() = money.data.draft ?: Goal()
    fun tfsa() = draft().tfsa ?: Tfsa()
    fun set(how: (Goal) -> Goal) = money.change { it.copy(draft = how(it.draft ?: Goal())) }
    fun know(how: (Tfsa) -> Tfsa) = set { it.copy(tfsa = how(it.tfsa ?: Tfsa())) }
    val today = LocalDate.now()
    val year = today.year
    val changing = draft().id.isNotEmpty()
    val fresh = !changing && tfsa().seen != null
    val typed = mutableMapOf<String, String>()
    var born = ""
    var came: String? = null
    val found = money.data.tfsaYear(year, today)
    val shown = money.data.accounts.filter { it.isTfsa }.mapNotNull { it.balance }.takeIf { it.isNotEmpty() }?.sum()
    val last = money.data.tfsaYear(year - 1, today).let { y -> y.put + y.took.sumOf { it.amount } }
    // Everything up to today is in what they type; from tomorrow on it is found.
    fun began(put: Long) = know { t ->
        t.copy(puts = listOf(Put(LocalDate.of(year, 1, 1).toEpochDay(), put, within = true)).filter { put > 0 } + found.took, since = today.toEpochDay())
    }
    fun take(id: String, least: Long, use: (Long) -> Unit): Done {
        val cents = readTyped(typed[id].orEmpty())
        return if (cents == null || cents < least) Done.Problem("Type an amount, like 420.") else {
            use(cents)
            Done.Next
        }
    }
    fun propose() {
        if (!changing) set { g -> g.copy(each = easyAmount(Cents(g.left(today)), money.data.goalPay(today)).value) }
        typed["each"] = if (draft().each == 0L) "" else plain(draft().each)
    }
    return Guide(
        GOAL,
        "setting up your TFSA",
        listOf(
            Step(
                "born",
                Block.IN,
                { "Which year were you born?" },
                { "Room to put money in builds up every year from when you turn 18, even without an account." },
                { Born({ born = it }, { came = it }) },
                { "Next" },
                act = {
                    val b = born.toIntOrNull()?.takeIf { it in 1900..year }
                    val c = came?.let { w -> w.toIntOrNull()?.takeIf { it in 1900..year } ?: 0 }
                    when {
                        b == null -> Done.Problem("Type the year with four digits, like 1990.")
                        c == 0 -> Done.Problem("Type the year you moved to Canada, with four digits.")
                        b + 18 > year -> Done.Problem("A TFSA starts in the year someone turns 18.")
                        else -> {
                            know { it.copy(room = roomSince(maxOf(b + 18, c ?: 0), year).value, year = year) }
                            Done.Next
                        }
                    }
                },
                notNeeded = { !fresh },
                wordsFirst = true,
                help = Help("The app adds up the limit of each year since then. Only the result is kept, not the year you type.", "Put money in one before, even long ago? Leave this guide and choose I have one already."),
            ),
            Step(
                "is",
                Block.MAIN,
                { "You can put in up to ${Cents(tfsa().room ?: 0).asDollars()}." },
                { "That's your room for $year. Nobody expects you to use it all, and what you don't use stays yours for later years." },
                { Big(Cents(tfsa().room ?: 0).asDollars(), "of room", Look.colors.main) },
                { "Next" },
                notNeeded = { !fresh },
                help = Help("What a TFSA earns isn't taxed, and neither is taking money out.", "Does it look off? Go back and check the year. If you ever put money in a TFSA, this is too high."),
            ),
            Step(
                "room",
                Block.IN,
                { "How much TFSA room does the CRA show?" },
                { "In your CRA account it's under Savings and pension plans, then TFSA. It's called contribution room." },
                {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AmountField("TFSA room", typed.getOrPut("room") { "" }) { typed["room"] = it }
                        CraButton()
                    }
                },
                { "Next" },
                act = {
                    take("room", 0) { c ->
                        // Said again later, it replaces the start of this year. What went in this year still counts.
                        know { it.copy(room = c, year = year) }
                    }
                },
                skip = if (changing) "Keep what's there" else "I don't know",
                notNeeded = { fresh },
                wordsFirst = true,
                help = Help(
                    "Room is how much may go in. Going over it costs 1% a month. You only do this once: after it, the app keeps count.",
                    "The button opens the CRA's own page. This app can't see it. Close it with the X when you have the number. Can't find it now? Press ${if (changing) "Keep what's there" else "I don't know"}, and add it later.",
                ),
            ),
            Step(
                "worth",
                Block.IN,
                { "How much is in your TFSA right now?" },
                { "What the bank shows for the account today." },
                { AmountField("In it now", typed.getOrPut("worth") { shown?.let(::plain).orEmpty() }) { typed["worth"] = it } },
                { "Next" },
                act = { take("worth", 0) { c -> set { it.copy(moved = c, tfsa = tfsa().copy(seen = today.toEpochDay(), first = today.toEpochDay())) } } },
                skip = "Later",
                notNeeded = { fresh || changing },
                wordsFirst = true,
                help = Help("Then you can see it grow.", "It's in your bank's app, beside your other accounts. More than one TFSA? Add them together. Press Later to go on without it."),
            ),
            Step(
                "now",
                Block.IN,
                { "How much went in since January 1?" },
                {
                    if (found.put > 0) "The app found ${Cents(found.put).asDollars()} in your transactions. Change it if there was more."
                    else "The CRA's number is from January 1, so this comes off it."
                },
                { AmountField("Put in this year", typed.getOrPut("now") { if (found.put > 0) plain(found.put) else "" }) { typed["now"] = it } },
                { "Next" },
                act = { take("now", 0) { c -> began(c) } },
                skip = "Nothing yet",
                onSkip = { began(0) },
                notNeeded = { fresh || changing },
                wordsFirst = true,
                help = Help("From tomorrow on, the app finds what goes in by itself, in the transactions you bring in.", "Your bank's list of transactions for the account has it. Don't take off what came out. A guess on the high side is safe."),
            ),
            Step(
                "before",
                Block.IN,
                { "How much went in during ${year - 1}?" },
                { "Until about April, the CRA's number leaves that out. The app takes it off for you." },
                { AmountField("Put in last year", typed.getOrPut("before") { if (last > 0) plain(last) else "" }) { typed["before"] = it } },
                { "Next" },
                act = { take("before", 0) { c -> know { t -> t.copy(room = t.room?.let { it - c }) } } },
                skip = "Nothing, or it's counted already",
                // Without a new number from the CRA there is nothing to take it off.
                notNeeded = { fresh || changing || today.monthValue > 4 },
                wordsFirst = true,
                help = Help("Banks tell the CRA about a year only after it is over.", "Not sure whether it's counted? Type what you put in. Then the app's number is a little too low, which is the safe side."),
            ),
            Step(
                "target",
                Block.IN,
                { "Is there an amount you'd like it to reach?" },
                { "A first one can be small." },
                { AmountField("To reach", typed.getOrPut("target") { if (draft().target == 0L) "" else plain(draft().target) }) { typed["target"] = it } },
                { "Next" },
                act = {
                    take("target", 1_00) { c ->
                        set { it.copy(target = c) }
                        propose()
                    }
                },
                skip = "No, just keep track",
                onSkip = {
                    set { it.copy(target = 0) }
                    propose()
                },
                wordsFirst = true,
                help = Help("Something to aim for, with a bar that fills up.", "Not sure? Press No, just keep track. You can add one later."),
            ),
            Step(
                "each",
                Block.IN,
                { "Set a bit aside for it each payday?" },
                { "It's held back from your daily number. Moving it to the TFSA stays in your hands: the app never moves money." },
                {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        AmountField("Each payday", typed["each"] ?: plain(draft().each).takeIf { it != "0" }.orEmpty()) { t ->
                            typed["each"] = t
                            readTyped(t)?.takeIf { it >= 0 }?.let { c -> set { it.copy(each = c) } }
                        }
                        GoalEffect(money.data, draft(), today)
                    }
                },
                { if (changing) "Save" else "Start saving" },
                act = {
                    if (typed["each"] == null) typed["each"] = plain(draft().each)
                    take("each", 1_00) { c ->
                        set { it.copy(each = c) }
                        money.change { it.withDraft(today) }
                    }
                },
                skip = "Not now",
                onSkip = {
                    set { it.copy(each = 0) }
                    money.change { it.withDraft(today) }
                },
                wordsFirst = true,
                help = Help("A little each time adds up, and it stops by itself when the room is used up.", "Press Not now to only keep track of it."),
            ),
        ),
    )
}

/** The CRA's page opens on top of the guide, and its X leads back to the same question. */
@Composable
private fun CraButton() {
    val ctx = LocalContext.current
    QuietButton("Open my CRA account", {
        try {
            CustomTabsIntent.Builder().setShareState(CustomTabsIntent.SHARE_STATE_OFF).build().launchUrl(ctx, CRA.toUri())
        } catch (_: ActivityNotFoundException) {
            // No browser at all: the question can still be answered from paper.
        }
    }, Modifier.fillMaxWidth())
}

private const val CRA = "https://www.canada.ca/en/revenue-agency/services/e-services/cra-login-services.html"

@Composable
private fun Born(onBorn: (String) -> Unit, onCame: (String?) -> Unit) {
    var born by remember { mutableStateOf("") }
    var moved by remember { mutableStateOf(false) }
    var came by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WordField("Year you were born", born, "Year, like 1990", digits = true) {
            born = it.filter(Char::isDigit).take(4)
            onBorn(born)
        }
        Group {
            SwitchRow("I moved to Canada after I turned 18", "Room starts in the year you came", moved) {
                moved = it
                onCame(if (it) came else null)
            }
        }
        if (moved) WordField("Year you moved to Canada", came, "Year you came", digits = true) {
            came = it.filter(Char::isDigit).take(4)
            onCame(came)
        }
    }
}
