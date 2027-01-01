package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.ahead
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Outlook
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.nearestDollars
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthDay = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

/** The three amounts the app shows, each for its own question, and the sum behind the first. */
@Composable
fun FitScreen(data: MoneyData, o: Outlook, spare: Cents, today: LocalDate) {
    val sum = o.sum ?: return
    val until = o.through.format(monthDay)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Three amounts, for three different questions. They all start from the same money.", style = Type.body)
        Part("What can I spend a day?", "On Home", Look.colors.main) { p ->
            Line("In chequing", sum.chequing, p)
            Line("Owed on your cards", -sum.cards, p)
            Line("Pay before $until", sum.pay, p)
            Line("Bills before $until", -sum.bills, p)
            Line("Set aside for goals and later bills", -sum.aside, p)
            Line("Your safety floor", -sum.floor, p)
            Line("Spent since your last download, about", -sum.spent, p)
            Text(
                if (o.isShort) "That leaves too little to cover every bill, so there is nothing to spend for now."
                else "That leaves about ${sum.left.nearestDollars()} for ${sum.days} ${if (sum.days == 1L) "day" else "days"}, so ${o.most.asDollars()} a day." +
                    (if (o.pull != null) " You're catching up, so it's ${o.perDay.asDollars()} for now." else ""),
                Modifier.padding(top = 6.dp), style = Type.strong, color = p.on,
            )
            if (!o.isShort) Text("\"Safe to spend in total\" is that amount for the days until payday: ${o.total.asDollars()}.", style = Type.small, color = p.soft)
        }
        val a = remember(data, today) { data.ahead(today) }
        if (a != null) Part("What would be left in my account?", "On Afford", Look.colors.income) { p ->
            val low = a.days.minBy { it.left.value }
            Text("The least ahead is about ${low.left.nearestDollars()}, on ${low.day.format(monthDay)}.", style = Type.strong, color = p.on)
            Text("It goes by what you usually spend, about ${a.everyday.nearestDollars()} a day, not by the most you could. Your floor is still in it. That's why it isn't the same as the amount on Home.", style = Type.small, color = p.soft)
        }
        Part("What could I put away?", "On Goals", Look.colors.bill) { p ->
            Text(if (spare >= Cents.dollars(50)) "About ${spare.asDollars()} to spare." else "Nothing to spare right now.", style = Type.strong, color = p.on)
            Text("It's what you can do without, even if you spend a quarter more than usual in the weeks ahead. It's the same money as the amount on Home, so it can only be used one time.", style = Type.small, color = p.soft)
        }
    }
}

@Composable
private fun Part(question: String, where: String, paint: Paint, content: @Composable (Paint) -> Unit) {
    BlockCard(paint, Modifier.fillMaxWidth(), corner = 30, padding = PaddingValues(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(question, style = Type.title, color = paint.on)
            Text(where, Modifier.padding(bottom = 4.dp), style = Type.small, color = paint.soft)
            content(paint)
        }
    }
}

/** Nothing of it is no line. */
@Composable
private fun Line(name: String, amount: Cents, paint: Paint) {
    if (amount == Cents.ZERO) return
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, Modifier.weight(1f), style = Type.body, color = paint.on)
        Text(amount.asDollars(), style = Type.strong, color = paint.on)
    }
}
