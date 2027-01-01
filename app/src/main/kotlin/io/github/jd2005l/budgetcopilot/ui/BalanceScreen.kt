package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.balanceIs
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.asExact
import java.time.LocalDate

/** "Does your bank show this?" A yes, or what it really shows. */
@Composable
fun BalanceScreen(money: Money, id: String, today: LocalDate, onDone: () -> Unit) {
    val a = money.data.account(id) ?: return
    val have = a.balance ?: return
    val card = a.kind.owed
    var typed by remember(id) { mutableStateOf("") }
    var credit by remember(id) { mutableStateOf(a.credit) }
    var wrong by remember(id) { mutableStateOf<String?>(null) }
    val paint = if (card && !a.credit) Look.colors.bill else Look.colors.income
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BlockCard(paint, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(a.called, style = Type.name, color = paint.on)
                Text((if (card) Cents(Math.abs(have)) else Cents(have)).asExact(), style = Type.figure, color = paint.on)
                Text(if (a.credit) "The bank owes you this" else if (card) "Owed" else "Balance", style = Type.strong, color = paint.on)
            }
        }
        Text("Look at ${a.called} in the Scotiabank app, and compare.", style = Type.body)
        BigButton("Yes, it shows that", {
            money.change { it.balanceIs(id, have, today, a.credit) }
            onDone()
        })
        Text("It shows something else", style = Type.name)
        AmountField("What the bank shows", typed) { typed = it }
        if (card) Group { SwitchRow("The bank owes me this", "After a refund, or paying more than was owed", credit) { credit = it } }
        wrong?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong) }
        BigButton("Save what it shows", {
            val cents = readTyped(typed) ?: if (card && credit != a.credit && typed.isBlank()) Math.abs(have) else null
            if (cents == null) wrong = "Type the amount the bank shows, like 412.50."
            else {
                money.change { it.balanceIs(id, cents, today, card && credit) }
                onDone()
            }
        }, paint = Look.colors.dark)
    }
}
