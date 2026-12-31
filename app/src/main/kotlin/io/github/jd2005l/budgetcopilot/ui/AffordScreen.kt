package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.guide.plain
import io.github.jd2005l.budgetcopilot.money.Answer
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Outlook
import io.github.jd2005l.budgetcopilot.money.afford
import io.github.jd2005l.budgetcopilot.money.asDollars
import java.time.LocalDate

private fun Outlook.until(today: LocalDate) = " until ${if (through == payday?.day) "payday, " else ""}${through.near(today)}"

/** Type a price and the answer is there: what it does to the daily amount, or when it would fit. */
@Composable
fun AffordScreen(data: MoneyData, number: Outlook, today: LocalDate, onSave: (Long) -> Unit) {
    var price by rememberSaveable { mutableLongStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("How much is it?", style = Type.say)
        AmountField("Price", if (price == 0L) "" else plain(price), focus = true) { price = readTyped(it)?.coerceAtLeast(0) ?: 0 }
        if (price == 0L) {
            Text("Cash, debit or card, it works the same.", Modifier.padding(horizontal = 6.dp), style = Type.body, color = Look.colors.quiet)
            return@Column
        }
        val a = remember(price, data, today) { afford(number, today) { on -> data.figures(today, Cents(price), on).outlook!! } }
        val was = number.most.asDollars()
        val now = a.after.most.asDollars()
        val (paint, title, text) = when (a.answer) {
            Answer.YES -> Triple(
                Look.colors.income, "Yes, you can",
                if (now == was) "Your number stays at $was a day. Every bill is still covered."
                else "It leaves $now a day${a.after.until(today)}, instead of $was. Every bill is still covered.",
            )
            Answer.TIGHT -> Triple(Look.colors.bill, "Yes, but it gets tight", "It leaves $now a day${a.after.until(today)}, instead of $was. Every bill is still covered.")
            Answer.LATER -> Triple(Look.colors.bill, "Better to wait a little", "Keep to your number, and it fits from ${a.on!!.near(today)}. Buying it today would use money your bills need.")
            Answer.NO -> Triple(
                Look.colors.press, "Not just now",
                if (number.isShort) "Money is short already, so this would add to it." else "It would use money your bills need in the next few weeks.",
            )
        }
        BlockCard(paint, Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, corner = 32, padding = PaddingValues(24.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = Type.say, color = paint.on)
                Text(if (number.pull != null && (a.answer == Answer.YES || a.answer == Answer.TIGHT)) "Every bill is still covered. You're catching up for now, so this would make that take longer." else text, style = Type.body, color = paint.soft)
            }
        }
        if (a.answer == Answer.NO || a.answer == Answer.LATER) BigButton("Save for it instead", { onSave(price) }, paint = Look.colors.dark)
    }
}
