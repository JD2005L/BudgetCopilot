package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Figures
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.PlannedBill
import io.github.jd2005l.budgetcopilot.bank.counted
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.forBills
import io.github.jd2005l.budgetcopilot.guide.plain
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Rhythm
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.days
import io.github.jd2005l.budgetcopilot.money.next
import io.github.jd2005l.budgetcopilot.money.overdue
import io.github.jd2005l.budgetcopilot.money.plannedKey
import java.time.LocalDate

private val OFTEN = listOf(Rhythm.MONTHLY, Rhythm.TWO_MONTHS, Rhythm.THREE_MONTHS, Rhythm.SIX_MONTHS, Rhythm.YEARLY, null, Rhythm.WEEKLY, Rhythm.TWO_WEEKS, Rhythm.TWICE_A_MONTH)

/** A bill to type in, or to change. [start] has what is known already; without an id it is a new one. [onSaved] gets its key. */
@Composable
fun BillForm(money: Money, today: LocalDate, start: PlannedBill?, onSaved: (String) -> Unit) {
    var name by remember(start) { mutableStateOf(start?.name.orEmpty()) }
    var amount by remember(start) { mutableStateOf(start?.cents?.takeIf { it > 0 }?.let(::plain).orEmpty()) }
    var on by remember(start) { mutableStateOf(start?.first?.takeIf { it > 0 }?.let(LocalDate::ofEpochDay)) }
    var often by remember(start) { mutableStateOf(if (start == null) Rhythm.MONTHLY else start.rhythm) }
    var choosing by remember(start) { mutableStateOf(false) }
    var wrong by remember(start) { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        WordField("Name", name, "Name, such as Rent") { name = it }
        AmountField("How much", amount) { amount = it }
        Text("How often does it come?", style = Type.name)
        if (choosing) Pick(OFTEN, often, { it?.label ?: "One time only" }) { often = it; choosing = false }
        else Group { OpenRow(often?.label ?: "One time only", "Tap to change") { choosing = true } }
        Text("When is the next one?", style = Type.name)
        MonthDay(on, today) { on = it }
        on?.let { Text(it.format(withYear), Modifier.padding(horizontal = 6.dp), style = Type.strong) }
        wrong?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong) }
        BigButton("Save", {
            val cents = readTyped(amount)
            val day = on
            when {
                name.isBlank() -> wrong = "Give it a name, like Rent."
                cents == null || cents < 1_00 -> wrong = "Type an amount, like 900."
                day == null -> wrong = "Tap the month and the day it's due next."
                else -> {
                    val id = start?.id?.ifEmpty { null } ?: generateSequence(1) { it + 1 }.map { "bill-$it" }.first { n -> money.data.planned.none { it.id == n } }
                    val bill = PlannedBill(id, name.trim(), cents, day.toEpochDay(), often)
                    money.change { d -> d.copy(planned = d.planned.filter { it.id != id } + bill) }
                    onSaved(plannedKey(id))
                }
            }
        })
    }
}

/** One that was typed in: what it is, what is put aside for it, and the ways to change it. */
@Composable
fun PlannedScreen(money: Money, key: String, f: Figures, today: LocalDate, onDone: () -> Unit) {
    val p = money.data.planned.find { plannedKey(it.id) == key } ?: return
    val r = f.found.find { it.key == key }
    var changing by remember(key) { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    Sure(ask) { ask = null }
    fun change(how: (PlannedBill) -> PlannedBill) = money.change { d -> d.copy(planned = d.planned.map { if (it.id == p.id) how(it) else it }) }
    fun remove() {
        onDone()
        money.change { d -> d.copy(planned = d.planned.filter { it.id != p.id }) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val paint = Look.colors.bill
        BlockCard(paint, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(p.name, style = Type.name, color = paint.on)
                Text(Cents(p.cents).asDollars(), style = Type.figure, color = paint.on)
                Text((p.rhythm?.label ?: "One time only") + ". " + if (r == null) "It's paid." else "Next: ${r.next().let { if (it.year == today.year) it.near(today) else it.format(withYear) }}.", style = Type.strong, color = paint.on)
                val put = remember(money.data, today) { money.data.forBills(money.data.counted(f.found), today).find { it.first.key == key }?.second }
                Text(if (put != null && put.held.value <= 0) "Setting money aside for it starts next payday. All of it is there by then." else if (put != null) "${put.held.asDollars()} is set aside for it so far. The rest is there by then." else if (r != null) "It's near enough to be counted whole in your number." else "Nothing is set aside for it any more.", style = Type.small, color = paint.soft)
            }
        }
        val late = r?.overdue()
        if (late != null) {
            Text("It was due ${late.format(withYear)}, and your downloads don't show it. Its money stays set aside until it does.", style = Type.strong)
            Group {
                OpenRow("It still has to be paid", "Keep the money aside", onDone)
                if (p.rhythm == null) OpenRow("It's paid", "Take it off the list") { remove() }
                else OpenRow("I paid it another way, or it's skipped", "Counts again from ${r.days().first { it > late }.near(today)}") { change { it.copy(skipped = late.toEpochDay()) } }
            }
        }
        Text("The app looks for it in your downloads. When it finds the payment, it counts it once and moves on to the next.", Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet)
        if (changing) BillForm(money, today, p.copy(first = (r?.next() ?: today).toEpochDay())) { changing = false }
        else {
            Group {
                OpenRow("Change it", "The name, the amount, the day or how often") { changing = true }
                OpenRow("Remove it", "Your number stops setting money aside for it") { ask = Ask("Remove ${p.name}?", "No money is set aside for it after this.", "Remove it", "Keep it", ::remove) }
            }
            BigButton("Done", onDone)
        }
    }
}

private val BIG = listOf("Rent or mortgage", "Insurance", "Phone", "Internet", "Power, heat and water", "Car payment", "Property tax", "Something else")

/** What is set aside already, and the big ones people have. Tap what's missing, and type it. */
@Composable
fun BigBills(money: Money, today: LocalDate, typing: MutableState<String?>) {
    var adding by typing
    val have = remember(money.data, today) { money.data.figures(today).let { f -> money.data.counted(f.found).filter { !it.income } } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        adding?.let { b ->
            Text(if (b == BIG.last()) "A bill or cost" else b, style = Type.name)
            BillForm(money, today, remember(b) { PlannedBill("", if (b == BIG.last()) "" else b, 0, 0, if (b == "Insurance" || b == "Property tax") Rhythm.YEARLY else Rhythm.MONTHLY) }) { adding = null }
            Group { OpenRow("Not this one", "Back to the list") { adding = null } }
            return@Column
        }
        if (have.isNotEmpty()) BlockCard(Look.colors.income, Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Here already", style = Type.strong, color = Look.colors.income.on)
                have.forEach { Text("${it.name}, ${it.about().replaceFirstChar(Char::lowercase)}, ${it.rhythm.takeIf { _ -> !it.once }?.label?.lowercase() ?: "one time"}", style = Type.small, color = Look.colors.income.soft) }
            }
        }
        Text("Tap one that's missing", style = Type.name)
        Group {
            BIG.forEach { b -> OpenRow(b, null) { adding = b } }
        }
    }
}
