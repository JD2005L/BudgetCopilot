package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.usual
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.aYear
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.asExact
import io.github.jd2005l.budgetcopilot.money.nearestDollars
import io.github.jd2005l.budgetcopilot.money.next
import io.github.jd2005l.budgetcopilot.money.total
import java.time.LocalDate

/** Balances, pay, bills and usual spending, a line each. A tap opens what puts it right, under it. */
@Composable
fun RightList(money: Money, today: LocalDate, open: MutableState<String?>) {
    val data = money.data
    val f = remember(data, today) { data.figures(today) }
    val out = { key: String -> data.plan.said[key]?.out == true }
    fun tap(what: String) { open.value = if (open.value == what) null else what }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        data.accounts.filter { (it.kind == Kind.CHEQUING || it.kind == Kind.CARD) && it.balance != null }.forEach { a ->
            val card = a.kind == Kind.CARD
            Group {
                OpenRow(
                    "${(if (card) Cents(Math.abs(a.balance!!)) else Cents(a.balance!!)).asExact()} ${if (a.credit) "the bank owes you on" else if (card) "owed on" else "in"} ${a.called}",
                    if (open.value == a.id) null else "Does your bank show that?",
                ) { tap(a.id) }
            }
            if (open.value == a.id) Column(Modifier.clip(RoundedCornerShape(26.dp)).background(Look.colors.ground).padding(14.dp)) {
                BalanceScreen(money, a.id, today) { open.value = null }
            }
        }
        val (pay, bills) = f.found.partition { it.income }
        val (pays, costs) = pay.filterNot { out(it.key) } to bills.filterNot { out(it.key) }
        Group {
            OpenRow(
                if (pays.isEmpty()) "No regular pay" else "Pay: " + pays.joinToString { it.name },
                if (pays.isEmpty()) "Some shows up once it has come a few times." else pays.joinToString(" ") { "${it.about()}, next ${it.next().near(today)}." },
            ) { if (pay.isNotEmpty()) tap("pay") }
        }
        if (open.value == "pay") PickRegulars(money, pay, today)
        Group {
            OpenRow(
                if (costs.isEmpty()) "No regular bills" else "${costs.size} regular ${if (costs.size == 1) "bill" else "bills"}, about ${Cents(costs.filter { !it.once }.map { it.aYear() }.total().value / 12).nearestDollars()} a month",
                if (costs.isEmpty()) "They show up once the same one has come a few times." else costs.joinToString { it.name },
            ) { if (bills.isNotEmpty()) tap("bills") }
        }
        if (open.value == "bills") PickRegulars(money, bills, today)
        val usual = remember(data, today) { data.usual(f.found) }
        Group {
            Text(
                (if (usual == null) "" else "Besides bills, you usually spend about ${usual.nearestDollars()} a day. ") + "Your safety floor is ${Cents(data.plan.cushion).asDollars()}.",
                Modifier.padding(horizontal = 20.dp, vertical = 10.dp), style = Type.small, color = Look.colors.quiet,
            )
        }
    }
}
