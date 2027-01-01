package io.github.jd2005l.budgetcopilot.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.counted
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.notSpending
import io.github.jd2005l.budgetcopilot.bank.pots
import io.github.jd2005l.budgetcopilot.bank.say
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Expected
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.lastWeek
import io.github.jd2005l.budgetcopilot.money.nearestDollars
import io.github.jd2005l.budgetcopilot.money.subscriptions
import io.github.jd2005l.budgetcopilot.ui.Group
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.Paint
import io.github.jd2005l.budgetcopilot.ui.SwitchRow
import io.github.jd2005l.budgetcopilot.ui.Type
import io.github.jd2005l.budgetcopilot.ui.about
import io.github.jd2005l.budgetcopilot.ui.near
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

const val WEEK = "week"

private val date = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

/** A look back and a look ahead are waiting from Sunday on, until they are done. Missed weeks don't add up. */
fun weekIsDue(data: MoneyData, today: LocalDate): Boolean {
    val last = data.weekDone ?: return false
    return data.plan.ready && data.hasEntries && today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)).toEpochDay() > last
}

/** About two minutes: how the week went, what is coming, and the number. It states what happened and leaves it at that. */
fun weekGuide(money: Money, onNewer: () -> Unit): Guide {
    val today = LocalDate.now()
    fun data() = money.data
    fun regulars() = data().counted(data().figures(today).found)
    fun week() = lastWeek(data().pots(), regulars(), data().notSpending())
    fun coming(): List<Expected> = data().figures(today).outlook?.let { o -> (o.bills + o.pay).filter { it.day <= today.plusDays(6) }.sortedBy { it.day } }.orEmpty()
    return Guide(
        WEEK,
        "your week",
        listOf(
            Step(
                "newer",
                Block.PRESS,
                { "Bring in the latest first?" },
                { "What the app knows stops at ${week()?.to?.format(date)}. With newer transactions the week is complete." },
                { BigIcon(Icons.down, Look.colors.press) },
                { "Get them" },
                act = {
                    onNewer()
                    Done.Stay
                },
                skip = "Use what's here",
                notNeeded = { week()?.let { it.to >= today.minusDays(2) } != false },
                help = Help("The look back uses the last seven days the app knows about.", "In a hurry? Choose Use what's here."),
            ),
            Step(
                "back",
                Block.MAIN,
                { week()?.let { "You spent about ${it.spent.nearestDollars()} in the week to ${it.to.format(date)}." } ?: "There isn't a full week to look back on yet." },
                {
                    val w = week()
                    val before = w?.before
                    when {
                        w == null -> "It shows up here once your transactions are in."
                        before == null -> "Bills and moves between your accounts aren't in that."
                        else -> {
                            val off = w.spent - before
                            val how = when {
                                Math.abs(off.value) < 10_00 -> "About the same as the week before."
                                off > Cents.ZERO -> "The week before it was ${before.nearestDollars()}."
                                else -> "That's ${Cents(-off.value).nearestDollars()} less than the week before."
                            }
                            "$how Bills and moves between your accounts aren't in that."
                        }
                    }
                },
                { Big(week()?.spent?.nearestDollars() ?: "$0", "last week", Look.colors.main) },
                { "Next" },
                help = Help("One look back, so you know where you are. There's nothing to fix here.", "Does it look off? Newer transactions usually explain it."),
            ),
            Step(
                "ahead",
                Block.BILL,
                { if (coming().any { !it.regular.income }) "This is coming in the next seven days." else "No bills in the next seven days." },
                { if (coming().any { !it.regular.income }) "Your number already leaves room for the bills." else "Nothing to do." },
                { if (coming().isEmpty()) BigIcon(Icons.check, Look.colors.bill) else Coming(coming(), today) },
                { "Next" },
                wordsFirst = true,
                help = Help("So that nothing this week is a surprise.", "Is one wrong? You can correct it under Bills afterwards."),
            ),
            Step(
                "using",
                Block.IN,
                { "Are you still using these?" },
                { "Turn off what you don't use. You'll get a reminder to cancel it before it renews." },
                {
                    Group {
                        subscriptions(regulars()).forEach { r ->
                            SwitchRow(r.name, "${r.about()}. Next: ${data().figures(today).outlook?.bills?.find { it.regular.key == r.key }?.day?.near(today) ?: "soon"}.", data().plan.said[r.key]?.unused != true) { on ->
                                money.change { it.say(r.key) { s -> s.copy(unused = !on) } }
                            }
                        }
                    }
                },
                { "Next" },
                // Once a month is often enough to ask.
                notNeeded = { today.dayOfMonth > 7 || subscriptions(regulars()).isEmpty() },
                wordsFirst = true,
                help = Help("Small things that renew by themselves are easy to forget.", "Not sure? Leave it on. It's asked again next month."),
            ),
            Step(
                "number",
                Block.MAIN,
                { data().figures(today).outlook?.let { o -> "You can spend ${o.perDay.asDollars()} a day" + (o.payday?.day?.takeIf { it > today }?.let { " until ${it.near(today)}." } ?: ".") } ?: "That's your week." },
                { data().goals.filter { it.kept + it.moved > 0 }.maxByOrNull { it.saved }?.let { "And ${Cents(it.saved).asDollars()} is saved for ${it.name}. That's it for this week." } ?: "That's it for this week." },
                { data().figures(today).outlook?.let { Big(it.perDay.asDollars(), "a day", Look.colors.main) } ?: BigIcon(Icons.check, Look.colors.main) },
                { "Done" },
                act = {
                    money.change { it.copy(weekDone = today.toEpochDay()) }
                    Done.Next
                },
                help = Help("This is the only number to remember.", "Press Done. The next one is on Sunday."),
            ),
        ),
    )
}

@Composable
internal fun Big(figure: String, under: String, paint: Paint) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    // A long amount gets smaller instead of running on to a second line.
    Text(
        figure, style = Type.figure.copy(lineHeight = Type.say.fontSize * 2.8f), color = paint.on, maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = Type.name.fontSize, maxFontSize = Type.say.fontSize * 2.6f),
    )
    Text(under, style = Type.lead, color = paint.on)
}

@Composable
private fun Coming(list: List<Expected>, today: LocalDate) {
    Group {
        Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            list.forEach { e ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (e.regular.income) "Payday" else e.regular.name, style = Type.strong)
                        Text(if (e.day < today) "Was due ${e.day.format(date)}" else e.day.near(today).replaceFirstChar { it.uppercase() }, style = Type.small, color = Look.colors.quiet)
                    }
                    Text(e.amount.asDollars(), style = Type.strong)
                }
            }
        }
    }
}
