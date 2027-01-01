package io.github.jd2005l.budgetcopilot.ui

import io.github.jd2005l.budgetcopilot.money.nearestDollars
import io.github.jd2005l.budgetcopilot.bank.usual
import io.github.jd2005l.budgetcopilot.bank.STAYS
import io.github.jd2005l.budgetcopilot.bank.free
import io.github.jd2005l.budgetcopilot.bank.goalsIn
import io.github.jd2005l.budgetcopilot.bank.homeless
import io.github.jd2005l.budgetcopilot.bank.movedTo
import io.github.jd2005l.budgetcopilot.bank.now
import io.github.jd2005l.budgetcopilot.bank.savingPlaces
import io.github.jd2005l.budgetcopilot.bank.tidy
import io.github.jd2005l.budgetcopilot.bank.wentTo
import io.github.jd2005l.budgetcopilot.bank.whereTo
import io.github.jd2005l.budgetcopilot.money.asExact
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Sort
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.goal
import io.github.jd2005l.budgetcopilot.bank.goalPay
import io.github.jd2005l.budgetcopilot.bank.rests
import io.github.jd2005l.budgetcopilot.bank.savingsIdea
import io.github.jd2005l.budgetcopilot.bank.spent
import io.github.jd2005l.budgetcopilot.bank.withDraft
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.doneBy
import io.github.jd2005l.budgetcopilot.money.paydays
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val monthDay = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)
private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

private fun LocalDate.about(today: LocalDate) = format(if (this < today.plusMonths(6)) monthDay else monthYear)

private fun Goal.paydayWord(data: MoneyData, today: LocalDate) = if (data.goalPay(today) == null) "month" else "payday"

/** "Friday", or "March 4, in 63 days". */
private fun dayWords(on: LocalDate, today: LocalDate) =
    ChronoUnit.DAYS.between(today, on).let { n -> if (n < 7) on.near(today).replaceFirstChar { it.uppercase() } else "${on.format(monthDay)}, in $n days" }

/** What will be missing on the day, if nothing changes. */
private fun Goal.short(data: MoneyData, today: LocalDate): Long =
    if (paused) left(today) else maxOf(0, left(today) - each * paydays(data.goalPay(today), today, LocalDate.ofEpochDay(by!!)).size)

internal fun Goal.plan(data: MoneyData, today: LocalDate): String = planned(data, today) + changed(today)?.let { " $it" }.orEmpty()

/** What the app changed by itself in the last two weeks. */
private fun Goal.changed(today: LocalDate): String? {
    fun lately(day: Long) = day > today.toEpochDay() - 14
    return listOfNotNull(
        if (lost > 0 && lately(lostDay)) "${Cents(lost).asDollars()} came off, because there is less in the account." else null,
        if (was > 0 && lately(wasDay) && was != each && !paused && left(today) > 0) "Each payday went from ${Cents(was).asDollars()} to ${Cents(each).asDollars()} to ${if (each > was) "still get there" else "fit what's left"}." else null,
    ).takeIf { it.isNotEmpty() }?.joinToString(" ")
}

private fun Goal.planned(data: MoneyData, today: LocalDate): String = when {
    tfsa != null -> when {
        paused -> "Paused. Nothing is added for now."
        target > 0 && saved >= target -> "You've reached it."
        left(today) == 0L -> if (isTfsa) "This year's room is used up. January 1 brings more." else "All that may go in is in. Well done."
        each == 0L -> "Nothing is set aside by itself."
        data.rests(this) -> "Waits until your card is clear, then goes on by itself."
        else -> "${Cents(each).asDollars()} each ${paydayWord(data, today)}." +
            (if (target > 0) doneBy(Cents(target - saved), Cents(each), data.goalPay(today), today)?.let { " At that pace, around ${it.about(today)}." } ?: "" else "")
    }
    (sort == Sort.DAY || sort == Sort.EVENT) && by != null -> {
        val on = LocalDate.ofEpochDay(by)
        if (on < today) "The day has passed. Tap to clear it away."
        else dayWords(on, today) + ". " + when {
            left(today) == 0L -> "You have all of it."
            short(data, today) > 0 -> (if (paused) "Paused. " else "") + "About ${Cents(short(data, today)).asDollars()} short by then. Tap to set some aside now."
            else -> "${Cents(each).asDollars()} each ${paydayWord(data, today)} gets you there."
        }
    }
    left(today) == 0L -> "You have all of it."
    each == 0L -> "Nothing is added by itself. Put some in whenever you can."
    data.rests(this) && !paused -> "Waits until your card is clear, then goes on by itself."
    paused -> "Paused. Nothing is added for now."
    else -> "${Cents(each).asDollars()} each ${paydayWord(data, today)}." +
        (doneBy(Cents(left(today)), Cents(each), data.goalPay(today), today)?.let { " Done around ${it.about(today)}." } ?: "")
}

@Composable
private fun Bar(of: Float, paint: Paint) {
    Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(paint.on.copy(alpha = 0.18f))) {
        if (of > 0f) Box(Modifier.fillMaxWidth(of.coerceIn(0.04f, 1f)).height(14.dp).clip(RoundedCornerShape(7.dp)).background(paint.on))
    }
}

@Composable
fun GoalBlock(g: Goal, plan: String, modifier: Modifier = Modifier) {
    val paint = if (g.target > 0 && g.saved >= g.target) Look.colors.main else Look.colors.income
    BlockCard(paint, modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, corner = 32, padding = PaddingValues(24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(g.name, style = Type.name, color = paint.on)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (g.tfsa != null && g.tfsa.seen == null && g.saved == 0L) "Not known yet" else Cents(g.saved).asDollars(), style = Type.figure, color = paint.on)
                if (g.target > 0) Text("of ${Cents(g.target).asDollars()}", style = Type.strong, color = paint.soft, modifier = Modifier.padding(bottom = 4.dp))
            }
            if (g.target > 0) Bar(g.saved.toFloat() / maxOf(1, g.target), paint)
            Text(plan, style = Type.small, color = paint.soft)
        }
    }
}

@Composable
fun GoalsScreen(money: Money, today: LocalDate, spare: Cents, onSpare: () -> Unit, onFit: () -> Unit, onAdd: () -> Unit, onKeep: () -> Unit, onOpen: (String) -> Unit) {
    val data = money.data
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenTitle("Goals")
        if (spare >= Cents.dollars(50)) ActionCard("About ${spare.asDollars()} to spare", "After bills, goals and what you usually spend.", "See where", onSpare)
        if (spare >= Cents.dollars(50)) FitLink("It's the same money as the amount on Home, not extra.", onFit)
        if (data.goals.isEmpty()) {
            BlockCard(Look.colors.income, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Save for something, a little each payday", style = Type.say, color = Look.colors.income.on)
                    Text("Say what it's for and how much. The app holds a bit back when your pay comes in, so your daily number is still yours to spend.", style = Type.body, color = Look.colors.income.soft)
                }
            }
            BigButton("Start a goal", onAdd)
            return@Column
        }
        if (data.homeless().isNotEmpty()) ActionCard("Where do you keep your savings?", "Then the app can follow the account, and keep your goals right.", "Say", onKeep)
        WhereTo(money, today)
        val (long, soon) = data.goals.partition { it.sort == Sort.LONG || it.tfsa != null }
        @Composable
        fun part(title: String, list: List<Goal>) {
            if (list.isEmpty()) return
            if (long.isNotEmpty() && soon.isNotEmpty()) Text(title, style = Type.name)
            list.forEach { g ->
                // Only kept track of: then its room says more than that nothing is set aside.
                val room = g.room(today)?.left?.takeIf { g.each == 0L && it > Cents.ZERO }
                GoalBlock(g, room?.let { "You can still put in ${it.asDollars()} this year." } ?: g.plan(data, today), Modifier.clip(RoundedCornerShape(32.dp)).clickable(role = Role.Button) { onOpen(g.id) })
            }
        }
        // What comes first is on top; what has no day comes last.
        part("Coming up", soon.sortedBy { it.by ?: Long.MAX_VALUE })
        part("Long term", long)
        Places(money, today, onKeep)
        val kept = data.goals.sumOf { it.kept }
        if (kept > 0) Text("${Cents(kept).asDollars()} of this is in your chequing account. Your number leaves it alone.", Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet)
        data.savingsIdea(today)?.let { (title, text) ->
            BlockCard(Look.colors.bill, Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = Type.strong, color = Look.colors.bill.on)
                    Text(text, style = Type.small, color = Look.colors.bill.soft)
                }
            }
        }
        BigButton("Add a goal", onAdd)
    }
}

@Composable
fun GoalScreen(money: Money, id: String, today: LocalDate, onChange: () -> Unit, onGone: () -> Unit) {
    val g = money.data.goals.find { it.id == id } ?: return
    if (g.tfsa != null) return TfsaScreen(money, g, today, onChange, onGone)
    var words by remember { mutableStateOf("") }
    var said by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableIntStateOf(0) }
    var sure by remember { mutableStateOf(false) }
    fun move(way: Int) {
        val cents = readTyped(words)?.takeIf { it > 0 }
        val most = if (way > 0) g.left(today) else g.saved
        said = when {
            cents == null -> "Type an amount first, like 20."
            most == 0L -> if (way > 0) "You have all of it already." else "There is nothing in it to take back yet."
            else -> {
                val c = minOf(cents, most)
                // What is in chequing goes first: that is where it can be spent from.
                money.change { d -> d.goal(id) { if (way > 0) it.copy(kept = it.kept + c) else { val k = minOf(c, it.kept); it.copy(kept = it.kept - k, moved = it.moved - (c - k)) } } }
                words = ""
                round++
                "${Cents(c).asDollars()} ${if (way > 0) "set aside" else "is yours to spend again"}."
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GoalBlock(g, g.plan(money.data, today))
        Text("Put some in, or take some back", style = Type.name)
        androidx.compose.runtime.key(round) { AmountField("Amount", words) { words = it; said = null } }
        said?.let { Text(it, Modifier.padding(horizontal = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong, color = Look.colors.onChosen) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Set aside", { move(1) }, Modifier.weight(1f))
            BigButton("Take back", { move(-1) }, Modifier.weight(1f), paint = Look.colors.dark)
        }
        Group {
            val place = g.into?.let(money.data::account)
            if (g.kept > 0 && g.into != STAYS) OpenRow("I moved it to ${place?.called ?: "my savings account"}", "${Cents(g.kept).asDollars()} is still in chequing. Tap once you've moved it.") {
                money.change { d -> if (place != null) d.movedTo(place.id, g.kept, today, only = id) else d.goal(id) { it.copy(kept = 0, moved = it.moved + it.kept) } }
            }
            if ((g.sort == Sort.DAY || g.sort == Sort.EVENT) && g.saved > 0) OpenRow(
                "It's bought and paid for",
                if (g.sort == Sort.DAY) "Tap once it shows in your transactions. Saving for next year starts by itself." else "Tap once it shows in your transactions, so that it isn't held back twice",
            ) { money.change { d -> d.goal(id) { it.spent(today, d.goalPay(today)) } } }
            if (g.left(today) > 0) SwitchRow("Pause", "Add nothing for now. What's in it stays.", g.paused) { on -> money.change { d -> d.goal(id) { it.copy(paused = on) } } }
            OpenRow("Change this goal", "Its name, amount, date or how much each payday", onChange)
            OpenRow(
                if (sure) "Tap again to remove it" else if (g.left(today) == 0L || (g.sort == Sort.EVENT && g.by != null && g.by < today.toEpochDay())) "It's done, clear it away" else "Remove this goal",
                if (g.kept > 0) "The ${Cents(g.kept).asDollars()} in chequing goes back into your number" else "Nothing else changes",
            ) {
                if (!sure) sure = true else {
                    onGone()
                    money.change { d -> d.copy(goals = d.goals.filter { it.id != id }) }
                }
            }
        }
    }
}

/** Money that left chequing without saying where to. Which account it went to can't be told from here, so it's asked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhereTo(money: Money, today: LocalDate) {
    val (moves, places) = remember(money.data, today) { money.data.whereTo(today) } ?: return
    val m = moves.last()
    BlockCard(Look.colors.bill, Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${m.amount.asExact()} left chequing on ${m.day.format(monthDay)}. Where did it go?", style = Type.strong, color = Look.colors.bill.on)
            Text("The bank calls it ${tidy(m.name)}." + if (moves.size > 1) " ${moves.size - 1} more after this." else "", style = Type.small, color = Look.colors.bill.soft)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                places.forEach { a -> SmallButton(a.called, { money.change { it.wentTo(m, a.id, today) } }, Look.colors.dark) }
                SmallButton("Somewhere else", { money.change { it.wentTo(m, STAYS, today) } }, Look.colors.dark)
            }
        }
    }
}

/** The accounts goals are in: how much of it is for them, and what is free. */
@Composable
private fun Places(money: Money, today: LocalDate, onKeep: () -> Unit) {
    val data = money.data
    val places = data.savingPlaces().filter { data.goalsIn(it.id).isNotEmpty() }
    if (places.isEmpty()) return
    Text("Where it is", style = Type.name)
    Group {
        places.forEach { a ->
            val goals = data.goalsIn(a.id)
            val free = data.free(a)
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).semantics(mergeDescendants = true) { }) {
                Text(a.called + (a.now?.let { ", ${Cents(it).asDollars()}" } ?: ""), style = Type.strong)
                Text(
                    if (free == null) "Its balance isn't known yet, so what's in it can't be counted."
                    else (if (goals.sumOf { it.moved } == 0L) "None of it is for ${goals.joinToString { it.name }} yet." else "${Cents(goals.sumOf { it.moved }).asDollars()} of it is for ${goals.joinToString { it.name }}.") + if (free > 0) " ${Cents(free).asDollars()} is free." else "",
                    style = Type.small, color = Look.colors.quiet,
                )
            }
            // An account with nothing to download is only as right as the last balance typed.
            if (a.entries.isEmpty()) OpenRow(if (a.balance == null) "Type its balance" else "Update its balance", a.balanceDay?.let { "Last on ${LocalDate.ofEpochDay(it).format(monthDay)}" } ?: "Then the app follows it", onKeep)
            val next = goals.filter { it.left(today) > 0 }.minByOrNull { it.by ?: Long.MAX_VALUE }
            if (free != null && free >= 5_00 && next != null) minOf(free, next.left(today)).let { c ->
                OpenRow("Count ${Cents(c).asDollars()} toward ${next.name}", "It's in ${a.called} already, and not for a goal yet") { money.change { d -> d.goal(next.id) { it.copy(moved = it.moved + c) } } }
            }
        }
    }
}

/** When a goal that is being set up will be reached, and what it does to the daily amount. */
@Composable
fun GoalEffect(data: MoneyData, draft: Goal, today: LocalDate) {
    val paint = Look.colors.income
    val pay = remember(data.accounts, data.plan) { data.goalPay(today) }
    val lines = remember(data, draft) {
        val before = data.figures(today).outlook?.takeIf { data.plan.ready }
        val usual = data.usual(data.figures(today).found)
        val after = data.copy(draft = draft).withDraft(today).figures(today).outlook
        listOfNotNull(
            if (draft.target == 0L) null else doneBy(Cents(maxOf(0, draft.target - draft.saved)), Cents(draft.each), pay, today)?.let {
                if (draft.sort != Sort.LONG && draft.tfsa == null && draft.by != null && it.toEpochDay() > draft.by) "That's not all of it by ${LocalDate.ofEpochDay(draft.by).about(today)}. You can also set some aside right away, on its page."
                else "You'll have ${Cents(draft.target).asDollars()} around ${it.about(today)}."
            },
            if (before == null || after == null) null
            else if (after.isShort && !before.isShort) "That's more than your bills leave room for. Try less."
            else if (after.perDay.asDollars() == before.perDay.asDollars()) "Your number stays at ${before.perDay.asDollars()} a day for now."
            else "Your number goes from ${before.perDay.asDollars()} to ${after.perDay.asDollars()} a day.",
            if (before != null && after != null && usual != null && !after.isShort && after.perDay < usual && after.perDay < before.perDay) "You usually spend about ${usual.nearestDollars()} a day." else null,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { lines.forEach { Text(it, style = Type.strong, color = paint.on) } }
}

@Composable
fun WordField(label: String, value: String, hint: String, digits: Boolean = false, fill: Color = Look.colors.card, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(fill).padding(horizontal = 18.dp, vertical = 18.dp)) {
        if (value.isEmpty()) Text(hint, style = Type.strong, color = Look.colors.quiet)
        BasicTextField(
            value, { onChange(it.replace("\n", "").take(40)) },
            Modifier.fillMaxWidth().semantics { contentDescription = label },
            textStyle = Type.strong.copy(color = Look.colors.ink), cursorBrush = SolidColor(Look.colors.onChosen), singleLine = true,
            keyboardOptions = if (digits) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        )
    }
}
