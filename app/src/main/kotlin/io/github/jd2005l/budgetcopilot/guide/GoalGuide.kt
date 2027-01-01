package io.github.jd2005l.budgetcopilot.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.Sort
import io.github.jd2005l.budgetcopilot.bank.goalPay
import io.github.jd2005l.budgetcopilot.bank.knownDay
import io.github.jd2005l.budgetcopilot.bank.withDraft
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.bank.easy
import io.github.jd2005l.budgetcopilot.money.eachPayday
import io.github.jd2005l.budgetcopilot.ui.AmountField
import io.github.jd2005l.budgetcopilot.ui.GoalEffect
import io.github.jd2005l.budgetcopilot.ui.MonthDay
import io.github.jd2005l.budgetcopilot.ui.Pick
import io.github.jd2005l.budgetcopilot.ui.WordField
import io.github.jd2005l.budgetcopilot.ui.readTyped
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

const val GOAL = "goal"

private fun ideas(sort: Sort) = when (sort) {
    Sort.DAY -> listOf("A birthday", "Christmas", "Mother's Day", "Father's Day", "An anniversary")
    Sort.EVENT -> listOf("A trip", "A weekend away", "A wedding", "A concert")
    Sort.LONG -> listOf("Just in case", "A home", "A car", "School", "Retirement")
    else -> listOf("Something for home", "Clothes", "A phone", "Gifts")
}

private val month = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

/** One question a page: what for, how much, how much already, by when. The app then works out the rest. */
fun goalGuide(money: Money): Guide {
    fun draft() = money.data.draft ?: Goal()
    val sort = draft().sort
    if (sort == Sort.TFSA) return tfsaGuide(money)
    if (sort == Sort.RESP) return respGuide(money)
    val dated = sort == Sort.DAY || sort == Sort.EVENT
    fun set(how: (Goal) -> Goal) = money.change { it.copy(draft = how(it.draft ?: Goal())) }
    fun today() = LocalDate.now()
    val changing = draft().id.isNotEmpty()
    fun propose() = set { g ->
        val pay = money.data.goalPay(today())
        val by = g.by
        g.copy(each = (if (by == null) money.data.easy(Cents(g.left(today())), today()) else eachPayday(Cents(g.left(today())), pay, today(), LocalDate.ofEpochDay(by))).value)
    }
    fun needed() = draft().let { g -> g.by?.let { eachPayday(Cents(g.left(today())), money.data.goalPay(today()), today(), LocalDate.ofEpochDay(it)).value } }
    val typed = mutableMapOf<String, String>()
    fun start(id: String, cents: Long) = typed.getOrPut(id) { if (cents == 0L) "" else plain(cents) }
    /** An amount from the page, once it is one. */
    fun take(id: String, least: Long, use: (Long) -> Unit): Done {
        val cents = readTyped(typed[id].orEmpty())
        return if (cents == null || cents < least) Done.Problem("Type an amount, like 420.") else {
            use(cents)
            Done.Next
        }
    }
    return Guide(
        GOAL,
        "setting up a goal",
        listOf(
            Step(
                "what",
                Block.IN,
                {
                    when (sort) {
                        Sort.DAY -> "Whose day, or which one?"
                        Sort.EVENT -> "What's coming up?"
                        else -> "What are you saving for?"
                    }
                },
                { "Tap one, or type your own." },
                { What(draft().name, ideas(sort)) { n -> set { it.copy(name = n, by = if (dated) knownDay(n, today())?.toEpochDay() ?: it.by else it.by) } } },
                { "Next" },
                act = { if (draft().name.isBlank()) Done.Problem("Give it a name first. Anything works.") else Done.Next },
                wordsFirst = true,
                help = Help("A name makes it easy to see what the money is for.", "Tap any of them. You can change it later."),
            ),
            Step(
                "day",
                Block.IN,
                { "Which day is it?" },
                { "Tap the month, then the day." + if (sort == Sort.DAY) " It comes back by itself every year." else "" },
                { MonthDay(draft().by?.let(LocalDate::ofEpochDay), today()) { d -> set { it.copy(by = d.toEpochDay()) } } },
                { "Next" },
                act = { if (draft().by == null) Done.Problem("Tap a month and a day first. Close is good enough.") else Done.Next },
                notNeeded = { !dated },
                wordsFirst = true,
                help = Help("The app has it ready by then.", "Not sure of the day? Pick one a little before it. More than a year away? Choose Something bigger instead."),
            ),
            Step(
                "much",
                Block.IN,
                { if (dated) "How much would you like to spend on it?" else "How much do you want to have?" },
                { "A guess is fine." },
                { AmountField("How much", start("much", draft().target), focus = true) { typed["much"] = it } },
                { "Next" },
                act = {
                    take("much", 1_00) { c ->
                        set { it.copy(target = c) }
                        if (dated) {
                            propose()
                            typed.remove("each")
                        }
                    }
                },
                wordsFirst = true,
                help = Help("The app splits this into small amounts.", "Not sure? Type something small, like 200. You can change it later."),
            ),
            Step(
                "where",
                Block.IN,
                { "Where will you keep it?" },
                { "The app follows what's in that account. Several goals can share one." },
                { KeepIn(money, draft().into) { to -> set { it.copy(into = to, intoDay = today().toEpochDay()) } } },
                { "Next" },
                act = { if (draft().into == null) Done.Problem("Tap one first. You can change it later.") else Done.Next },
                wordsFirst = true,
                help = Help("When money is taken out, or a transfer is missed, the app sees it and changes what each payday adds.", "Not sure yet? Leave it in chequing. It's kept out of your number all the same."),
            ),
            Step(
                "have",
                Block.IN,
                { "Have you put some away for it already?" },
                { "Only count what isn't in your chequing account." },
                { AmountField("Put away already", start("have", draft().moved)) { typed["have"] = it } },
                { "Next" },
                act = { take("have", 0) { c -> set { it.copy(moved = c) } } },
                skip = "Not yet",
                onSkip = { set { it.copy(moved = 0) } },
                notNeeded = { changing || dated },
                wordsFirst = true,
                help = Help("What you have already is taken off what is left to save.", "Press Not yet to start from zero."),
            ),
            Step(
                "when",
                Block.IN,
                { "When would you like to have it?" },
                null,
                { When(draft().by, sort == Sort.LONG) { by -> set { it.copy(by = by) } } },
                { "Next" },
                act = {
                    propose()
                    typed.remove("each")
                    Done.Next
                },
                notNeeded = { dated },
                wordsFirst = true,
                help = Help("The app works out how much each payday needs to add.", "Choose No rush, and it adds a small amount each time."),
            ),
            Step(
                "each",
                Block.IN,
                { "This much each payday gets you there." },
                { "Make it smaller or bigger if you like. It is held back by itself when your pay comes in." },
                {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        AmountField("Each payday", start("each", draft().each)) { t ->
                            typed["each"] = t
                            readTyped(t)?.takeIf { it >= 0 }?.let { c -> set { it.copy(each = c) } }
                        }
                        GoalEffect(money.data, draft(), today())
                    }
                },
                { if (changing) "Save" else "Start saving" },
                act = {
                    take("each", 1_00) { c ->
                        // More than it takes is kept to; otherwise the app keeps it right by itself.
                        set { g -> g.copy(each = c, chosen = c.takeIf { g.by == null || it != needed() } ?: 0, was = 0, lost = 0) }
                        money.change { it.withDraft(today()) }
                    }
                },
                wordsFirst = true,
                help = Help("The app keeps this out of your daily number, so you don't have to remember it.", "Too much? Type less. It only takes a little longer."),
            ),
        ),
    )
}

/** "420" or "420.50", ready to be changed. */
internal fun plain(cents: Long) = if (cents % 100 == 0L) "${cents / 100}" else "${cents / 100}.${"%02d".format(cents % 100)}"

@Composable
private fun What(now: String, ideas: List<String>, onName: (String) -> Unit) {
    var name by remember { mutableStateOf(now) }
    fun put(n: String) {
        name = n
        onName(n.trim())
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WordField("Name", name, "Or type it here", onChange = ::put)
        Pick(ideas, name.takeIf { it in ideas }, { it }, onPick = ::put)
    }
}

@Composable
private fun When(now: Long?, long: Boolean, onPick: (Long?) -> Unit) {
    val today = LocalDate.now()
    // The end of a month, so that it reads as a month.
    val ends = (if (long) listOf(12L, 24L, 36L, 60L, 120L) else listOf(3L, 6L, 9L, 12L, 18L)).map { n -> today.plusMonths(n).let { it.withDayOfMonth(it.lengthOfMonth()) }.toEpochDay() }
    val all = (ends + listOfNotNull(now)).distinct().sorted()
    Pick<Long?>(listOf(null) + all, now, { if (it == null) "No rush" else "By the end of ${LocalDate.ofEpochDay(it).format(month)}" }, onPick = onPick)
}
