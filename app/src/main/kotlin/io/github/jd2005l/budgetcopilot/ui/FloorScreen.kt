package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.cardFirst
import io.github.jd2005l.budgetcopilot.bank.floorIs
import io.github.jd2005l.budgetcopilot.bank.floorTo
import io.github.jd2005l.budgetcopilot.bank.goalPay
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.doneBy
import io.github.jd2005l.budgetcopilot.money.paydays
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val date = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val CHOICES = listOf(0L, 500_00L, 1_000_00L, 1_500_00L, 2_000_00L)

/** How far the floor should grow. Something else that was chosen before stays on the list. */
@Composable
fun FloorPick(money: Money, today: LocalDate) {
    val now = money.data.plan.floorTo
    Pick((CHOICES + now).distinct().sorted(), now, { if (it == 0L) "No floor" else Cents(it).asDollars() }) { c -> money.change { it.floorIs(c, today) } }
}

/** The money that is treated as zero: how much it is now, how it grows, and where it stops. */
@Composable
fun FloorScreen(money: Money, today: LocalDate) {
    val p = money.data.plan
    val to = p.floorTo
    val pay = remember(money.data.accounts, money.data.plan.said) { money.data.goalPay(today) }
    val left = Cents(to - p.cushion)
    val done = doneBy(left, Cents(p.floorStep), pay, today)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BlockCard(Look.colors.main, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(22.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Kept safe right now", style = Type.strong, color = Look.colors.main.soft)
                Text(Cents(p.cushion).asDollars(), style = Type.say, color = Look.colors.main.on)
                Text("It's in your chequing, and the app treats it as zero. Your number never spends it.", style = Type.body, color = Look.colors.main.soft)
            }
        }
        if (p.floorBuilt > p.cushion) Text("It was ${Cents(p.floorBuilt).asDollars()}. Some of it is helping out while money is tight, which is what it's for. It comes back once there's room.", Modifier.padding(horizontal = 6.dp), style = Type.body)
        if (p.floorStep > 0 && left > Cents.ZERO) Group {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("About ${Cents(p.floorStep).asDollars()} more every payday", style = Type.name)
                val ahead = remember(money.data, today) { paydays(pay, today, today.plusYears(1)) }
                val bars = listOf<Pair<LocalDate?, Long>>(null to p.cushion) + ahead.take(minOf(7L, (to - p.cushion + p.floorStep - 1) / p.floorStep).toInt()).mapIndexed { i, d -> d to minOf(to, p.cushion + p.floorStep * (i + 1)) }
                Row(
                    Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = bars.joinToString(". ") { (d, v) -> "${d?.format(date) ?: "Now"}: ${Cents(v).asDollars()}" } },
                    horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom,
                ) {
                    bars.forEachIndexed { i, (_, v) ->
                        Box(Modifier.weight(1f).height((8 + 104 * v / to).toInt().dp).clip(RoundedCornerShape(9.dp)).background(if (i == 0) Look.colors.main.fill else if (v == to) Look.colors.income.fill else Look.colors.chosen))
                    }
                }
                Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Now", style = Type.small, color = Look.colors.quiet)
                    bars.last().let { (d, v) -> if (d != null) Text("${Cents(v).asDollars()} on ${d.format(date)}", style = Type.small, color = Look.colors.quiet) }
                }
                Text("${if (done == null) "It gets to ${Cents(to).asDollars()} bit by bit." else "At this pace it's ${Cents(to).asDollars()} around ${done.format(DateTimeFormatter.ofPattern(if (done.year == today.year) "MMMM d" else "MMMM yyyy", Locale.ENGLISH))}."} A tight month slows it down, and a good one speeds it up.", style = Type.body, color = Look.colors.quiet)
            }
        } else Text(
            when {
                to == 0L -> "Nothing is kept back. A surprise could empty your account."
                left <= Cents.ZERO -> "It's all there. From here, extra money is free for other things."
                money.data.cardFirst -> "Your card comes first, because it costs interest. The floor grows again once that's clear."
                pay == null -> "It grows with each payday, once your regular pay is known."
                else -> "Pay has nothing to spare for it right now, so it waits. It starts growing by itself when there is."
            },
            Modifier.padding(horizontal = 6.dp), style = Type.body,
        )
        Text("Where should it stop?", style = Type.name)
        FloorPick(money, today)
        BlockCard(Look.colors.bill, Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("What comes first", style = Type.strong, color = Look.colors.bill.on)
                Text("Bills and cards in full, then your goals, then your floor. Extra savings are only suggested after that.", style = Type.body, color = Look.colors.bill.soft)
            }
        }
    }
}
