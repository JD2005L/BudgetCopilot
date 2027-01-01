package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.WidgetWords
import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.counted
import io.github.jd2005l.budgetcopilot.bank.due
import io.github.jd2005l.budgetcopilot.bank.plans
import io.github.jd2005l.budgetcopilot.bank.toPay
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Regular
import io.github.jd2005l.budgetcopilot.money.aYear
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.asExact
import io.github.jd2005l.budgetcopilot.money.next
import io.github.jd2005l.budgetcopilot.money.subscriptions
import io.github.jd2005l.budgetcopilot.money.total
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val monthDay = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

/** Small things that renew, dearest first, and the ones to cancel on top. */
@Composable
fun SubscriptionsScreen(data: MoneyData, found: List<Regular>, today: LocalDate, onOpen: (String) -> Unit) {
    val all = subscriptions(data.counted(found))
    val (unused, used) = all.partition { data.plan.said[it.key]?.unused == true }
    val paint = Look.colors.bill
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BlockCard(paint, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("About ${Cents(all.map { it.aYear() }.total().value / 12).asDollars()} a month", style = Type.say, color = paint.on)
                Text(
                    if (all.isEmpty()) "Nothing small that renews has been found yet. It takes about three months of transactions to spot one."
                    else "Small bills that stay the same. Your number already leaves room for them.",
                    style = Type.body, color = paint.soft,
                )
            }
        }
        @Composable
        fun rows(title: String, list: List<Regular>) {
            if (list.isEmpty()) return
            Text(title, style = Type.name)
            Group { list.forEach { r -> OpenRow(r.name, "${Cents(Math.abs(r.seen.last().amount.value)).asExact()}, or ${r.aYear().asDollars()} a year. Next: ${r.next().near(today)}.") { onOpen(r.key) } } }
        }
        rows("To cancel", unused)
        rows(if (unused.isEmpty()) "What renews" else "The others", used)
        if (used.isNotEmpty()) Text("Don't use one? Tap it and say so. You'll get a reminder before it renews.", Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet)
    }
}

/** On the page of one bill. */
@Composable
fun UnusedRow(unused: Boolean, onChange: (Boolean) -> Unit) {
    Group { SwitchRow("I don't use this", if (unused) "You'll get a reminder a few days before it renews" else "Get a reminder to cancel it before it renews", unused, onChange) }
    if (unused) Text(
        "Only the company can cancel it, usually in its app or on its website under Account. Once it stops coming, it leaves your bills by itself.",
        Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet,
    )
}

fun MoneyData.dueLine(a: Account, today: LocalDate): String {
    val way = when {
        a.plans -> "${Cents(a.carried!!).asDollars()} to clear, ${Cents(a.each).asDollars()} each payday. "
        a.carried != null -> "${Cents(a.carried).asDollars()} stays on it. Tap to make a plan. "
        else -> "Paid in full. "
    }
    return way + dueWords(a, today)
}

private fun MoneyData.dueWords(a: Account, today: LocalDate): String {
    val d = due(a, today) ?: return "When does it have to be paid? Tap to say."
    return "Due ${d.on.near(today)}." + d.paid?.let { " A payment came in on ${it.format(monthDay)}." }.orEmpty()
}

@Composable
fun CardRows(data: MoneyData, today: LocalDate, onCard: (String) -> Unit) {
    val cards = data.accounts.filter { it.kind == Kind.CARD }
    if (cards.isEmpty()) return
    Text(if (cards.size == 1) "Card payment" else "Card payments", style = Type.name, modifier = Modifier.padding(top = 4.dp))
    Group { cards.forEach { a -> OpenRow(a.called, data.dueLine(a, today)) { onCard(a.id) } } }
}

/** The days of a month, to tap one. */
@Composable
fun DayGrid(now: Int?, last: Int, onPick: (Int) -> Unit) = Tiles((1..last).toList(), 7, now, { "$it" }, onPick)

/** Choices side by side in one card. */
@Composable
fun <T> Tiles(all: List<T>, across: Int, now: T?, label: (T) -> String, onPick: (T) -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Look.colors.card).padding(10.dp).selectableGroup(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    all.chunked(across).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { d ->
                val on = d == now
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Look.colors.press.fill else Look.colors.card)
                        .selectable(on, role = Role.RadioButton) { onPick(d) },
                    contentAlignment = Alignment.Center,
                ) { Text(label(d), style = Type.strong, color = if (on) Look.colors.press.on else Look.colors.ink) }
            }
            repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** A month and a day in the year ahead. */
@Composable
fun MonthDay(start: LocalDate?, today: LocalDate, onPick: (LocalDate) -> Unit) {
    var month by remember(start) { mutableStateOf(start?.month) }
    var day by remember(start) { mutableStateOf(start?.dayOfMonth) }
    fun picked() {
        val m = month ?: return
        val d = day ?: return
        fun on(year: Int) = LocalDate.of(year, m, 1).let { it.withDayOfMonth(minOf(d, it.lengthOfMonth())) }
        onPick(on(today.year).takeIf { it > today } ?: on(today.year + 1))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Tiles(Month.entries.toList(), 4, month, { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }) { month = it; picked() }
        month?.let { m -> DayGrid(day, m.maxLength()) { day = it; picked() } }
    }
}

/** A month to tap a day in. */
@Composable
fun CardScreen(money: Money, id: String, today: LocalDate, onClear: () -> Unit, onDone: () -> Unit) {
    val a = money.data.account(id) ?: return
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val c = Look.colors.bill
        val pay = a.toPay()
        BlockCard(c, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (pay == null) "${Cents(a.carried ?: 0).asDollars()} stays on ${a.called}" else if (a.plans && pay == Cents.ZERO) "${Cents(a.carried!!).asDollars()} to clear on ${a.called}" else "Pay ${pay.asExact()} to ${a.called}", style = Type.say, color = c.on)
                Text(
                    when {
                        a.plans && pay == Cents.ZERO -> "${Cents(a.each).asDollars()} is set aside for it each payday. If its due date comes first, pay at least the minimum."
                        a.plans -> "That's what is set aside, with what you bought on it since. ${Cents(a.carried!!).asDollars()} is still to clear, ${Cents(a.each).asDollars()} each payday. It has to be at least the card's minimum."
                        a.carried != null -> "It costs interest for as long as it's there. A plan clears it a bit each payday."
                        pay == Cents.ZERO -> "Nothing is owed on it."
                        else -> "That's all of it, so it costs no interest. It's left out of your number already."
                    },
                    style = Type.body, color = c.soft,
                )
            }
        }
        if (a.carried != null && !a.plans) BigButton("Make a plan", onClear)
        else if (a.plans || pay != Cents.ZERO) Group { OpenRow(if (a.plans) "Change the plan" else "Can't pay all of it this month?", if (a.plans) "Go faster, or a little slower" else "Make a plan to clear it", onClear) }
        Text("Which day of the month is it due?", style = Type.title)
        Text("It's on the card's statement, as the payment due date. If it moves by a day or two, pick the earliest.", style = Type.body, color = Look.colors.quiet)
        DayGrid(a.dueDay, 31) { set(money, id, it) }
        if (a.dueDay != null) {
            Text(money.data.dueWords(a, today) + " You'll get a reminder a few days before, unless a payment has come in.", Modifier.padding(horizontal = 6.dp), style = Type.body)
            QuietButton("Don't remind me about this card", { set(money, id, null) }, Modifier.fillMaxWidth())
        }
        BigButton("Done", onDone)
    }
}

private fun set(money: Money, id: String, day: Int?) = money.change { d -> d.copy(accounts = d.accounts.map { if (it.id == id) it.copy(dueDay = day) else it }) }

@Composable
fun WidgetScreen(words: WidgetWords, there: Boolean, canAdd: Boolean, lock: Boolean, shows: Boolean, onAdd: () -> Unit, onShows: (Boolean) -> Unit) {
    val c = Look.colors.main
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Look.colors.line).padding(28.dp), contentAlignment = Alignment.Center) {
            BlockCard(c, corner = 26, padding = PaddingValues(20.dp)) {
                Column {
                    Text(words.top, style = Type.small, color = c.on)
                    Text(words.big, style = Type.figure.copy(fontSize = Type.figure.fontSize * 2, lineHeight = Type.figure.fontSize * 2.1f), color = c.on)
                    Text(words.under, style = Type.small, color = c.on)
                }
            }
        }
        Text(if (there) "Your number is on your home screen." else "See your number without opening the app.", style = Type.say)
        Text(
            if (there) "It changes by itself. To take it away, hold it and drag it to Remove."
            else if (canAdd) "Your phone asks once more, then puts it there. It keeps your colours."
            else "On your home screen, hold an empty spot, tap Widgets, then BudgetCopilot.",
            style = Type.body, color = Look.colors.quiet,
        )
        if (canAdd && !there) BigButton("Put it on my home screen", onAdd)
        if (lock) Group { SwitchRow("Show it while the app is locked", "Off: the widget says only that there is a number", shows, onShows) }
    }
}
