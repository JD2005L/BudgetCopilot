package io.github.jd2005l.budgetcopilot.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.Put
import io.github.jd2005l.budgetcopilot.bank.Tfsa
import io.github.jd2005l.budgetcopilot.bank.goalPay
import io.github.jd2005l.budgetcopilot.bank.Resp
import io.github.jd2005l.budgetcopilot.bank.fund
import io.github.jd2005l.budgetcopilot.bank.restated
import io.github.jd2005l.budgetcopilot.bank.tfsaYear
import io.github.jd2005l.budgetcopilot.bank.withDraft
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Fund
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.easyAmount
import io.github.jd2005l.budgetcopilot.ui.AmountField
import io.github.jd2005l.budgetcopilot.ui.GoalEffect
import io.github.jd2005l.budgetcopilot.ui.WordField
import io.github.jd2005l.budgetcopilot.ui.readTyped
import java.time.LocalDate

/** An education savings plan for one child: what went in, what the government added, and a bit each payday. */
internal fun respGuide(money: Money): Guide {
    fun draft() = money.data.draft ?: Goal()
    fun tfsa() = draft().tfsa ?: Tfsa(resp = Resp())
    fun set(how: (Goal) -> Goal) = money.change { it.copy(draft = how(it.draft ?: Goal())) }
    fun know(how: (Resp) -> Resp) = set { g -> g.copy(tfsa = (g.tfsa ?: Tfsa()).let { it.copy(resp = how(it.resp ?: Resp())) }) }
    val today = LocalDate.now()
    val year = today.year
    val changing = draft().id.isNotEmpty()
    // Several children can share one account, and then the bank's lists can't say whose is whose.
    val alone = money.data.goals.none { it.resp != null && it.id != draft().id }
    val typed = mutableMapOf<String, String>()
    val found = if (alone) money.data.tfsaYear(year, today, Fund.RESP) else null
    val shown = money.data.accounts.filter { it.fund == Fund.RESP }.mapNotNull { it.balance }.takeIf { it.isNotEmpty() && alone }?.sum()
    fun thisYear() = tfsa().puts.filter { it.amount > 0 && LocalDate.ofEpochDay(it.day).year == year }.sumOf { it.amount }
    fun take(id: String, least: Long, use: (Long) -> Unit): Done {
        val cents = readTyped(typed[id].orEmpty())
        return if (cents == null || cents < least) Done.Problem("Type an amount, like 420.") else {
            use(cents)
            Done.Next
        }
    }
    fun began(put: Long) = set { g ->
        g.copy(tfsa = tfsa().copy(year = year, puts = listOf(Put(LocalDate.of(year, 1, 1).toEpochDay(), put, within = true)).filter { put > 0 } + found?.took.orEmpty(), since = today.toEpochDay()))
    }
    fun propose() {
        if (!changing) set { g -> g.copy(each = easyAmount(Cents(minOf(g.left(today), g.grant(today)?.put?.value?.takeIf { it > 0 } ?: Long.MAX_VALUE)), money.data.goalPay(today)).value) }
        typed["each"] = if (draft().each == 0L) "" else plain(draft().each)
    }
    return Guide(
        GOAL,
        "setting up your RESP",
        listOf(
            Step(
                "child",
                Block.IN,
                { "Which year was the child born?" },
                { "The government's grant builds up from that year. One plan here is for one child." },
                { Child(typed.getOrPut("born") { tfsa().resp?.born?.takeIf { it > 0 }?.toString().orEmpty() }, draft().name, { typed["born"] = it }) { n -> set { it.copy(name = n) } } },
                { "Next" },
                act = {
                    val b = typed["born"]?.toIntOrNull()
                    when {
                        b == null || b !in 1950..year -> Done.Problem("Type the year with four digits, like ${year - 8}.")
                        else -> {
                            know { it.copy(born = b) }
                            set { it.copy(name = it.name.trim().ifEmpty { "RESP" }) }
                            Done.Next
                        }
                    }
                },
                wordsFirst = true,
                help = Help("The year decides how much grant can still come, and until when.", "A plan for more than one child? Add one here for each of them."),
            ),
            Step(
                "now",
                Block.IN,
                { "How much did you put in since January 1?" },
                { if ((found?.put ?: 0) > 0) "The app found ${Cents(found!!.put).asDollars()} in your transactions. Change it if there was more." else "Only what your family put in, not what the government added." },
                { AmountField("Put in this year", typed.getOrPut("now") { found?.put?.takeIf { it > 0 }?.let(::plain).orEmpty() }) { typed["now"] = it } },
                { "Next" },
                act = { take("now", 0) { began(it) } },
                skip = "Nothing yet",
                onSkip = { began(0) },
                notNeeded = { changing },
                wordsFirst = true,
                help = Help("The grant goes by what is put in each calendar year.", "It's on the plan's statement as contributions. From tomorrow on, the app finds what goes in by itself."),
            ),
            Step(
                "all",
                Block.IN,
                { "And how much over all the years?" },
                { "Everything your family put in so far, this year included. Leave out grants and growth." },
                { AmountField("Put in, all years", typed.getOrPut("all") { "" }) { typed["all"] = it } },
                { "Next" },
                act = {
                    val c = readTyped(typed["all"].orEmpty())
                    when {
                        c == null || c < 0 -> Done.Problem("Type an amount, like 420.")
                        c < thisYear() -> Done.Problem("That's less than what went in this year alone. Type both together.")
                        else -> {
                            set { it.restated(today) }
                            know { it.copy(put = c - thisYear()) }
                            Done.Next
                        }
                    }
                },
                skip = if (changing) "Keep what's there" else "I don't know",
                wordsFirst = true,
                help = Help("There is a limit of $50,000 for one child, in every plan together. Going over it costs 1% a month.", "The statement calls it total or net contributions. Can't find it now? Skip it, and add it later with Change this."),
            ),
            Step(
                "grants",
                Block.IN,
                { "How much did the government add so far?" },
                { "Over all the years. The statement calls it grants, or CESG." },
                { AmountField("Grants so far", typed.getOrPut("grants") { "" }) { typed["grants"] = it } },
                { "Next" },
                act = {
                    take("grants", 0) { c ->
                        set { it.restated(today) }
                        // What this year's money brings is worked out, so it comes off what was there before.
                        know { it.copy(grant = c) }
                        val coming = draft().copy(tfsa = tfsa().copy(resp = tfsa().resp?.copy(grant = null))).grant(today)?.coming?.value ?: 0
                        know { it.copy(grant = maxOf(0, c - coming)) }
                        if (changing) propose()
                    }
                },
                skip = if (changing) "Keep what's there" else "I don't know",
                onSkip = { if (changing) propose() },
                wordsFirst = true,
                help = Help("With it, the app can tell how much was missed and can still be caught up.", "Don't know? The bank or company that holds the plan can tell you. Until then the app counts only this year's grant."),
            ),
            Step(
                "worth",
                Block.IN,
                { "How much is in the plan right now?" },
                { "Everything together: yours, the grants and what it earned." },
                { AmountField("In it now", typed.getOrPut("worth") { shown?.let(::plain).orEmpty() }) { typed["worth"] = it } },
                { "Next" },
                act = {
                    take("worth", 0) { c ->
                        set { it.copy(moved = c, tfsa = tfsa().copy(seen = today.toEpochDay(), first = today.toEpochDay())) }
                        propose()
                    }
                },
                skip = "Later",
                onSkip = { propose() },
                notNeeded = { changing },
                wordsFirst = true,
                help = Help("Then you can see it grow.", "It's on the statement, or in the app of whoever holds the plan. Press Later to go on without it."),
            ),
            Step(
                "each",
                Block.IN,
                { "Set a bit aside for it each payday?" },
                {
                    val more = draft().grant(today)
                    (if (more != null && more.more > Cents.ZERO && !more.depends) "The government adds a fifth: up to about ${more.more.asDollars()} this year if ${more.put.asDollars()} more goes in. " else "") +
                        "It's held back from your daily number. Moving it stays in your hands."
                },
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
                help = Help("A little each time still brings the grant.", "Press Not now to only keep track of it."),
            ),
        ),
    )
}

@Composable
private fun Child(born: String, name: String, onBorn: (String) -> Unit, onName: (String) -> Unit) {
    var year by remember { mutableStateOf(born) }
    var called by remember { mutableStateOf(name) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WordField("Year the child was born", year, "Year, like ${LocalDate.now().year - 8}", digits = true) {
            year = it.filter(Char::isDigit).take(4)
            onBorn(year)
        }
        WordField("What to call the plan", called, "What to call it, like RESP") {
            called = it
            onName(it)
        }
    }
}
