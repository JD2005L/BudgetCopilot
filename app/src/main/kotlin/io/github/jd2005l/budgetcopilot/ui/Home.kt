package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import io.github.jd2005l.budgetcopilot.demo.Demo
import io.github.jd2005l.budgetcopilot.money.Bill
import io.github.jd2005l.budgetcopilot.money.SafeToSpend
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.billsBeforePayday
import io.github.jd2005l.budgetcopilot.money.safeToSpend

/** The one card at the foot of home, when something needs her. */
class HomeAction(val title: String, val text: String, val button: String, val onClick: () -> Unit)

fun LocalDate.weekday(): String = dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

@Composable
fun HomeScreen(demo: Boolean, today: LocalDate, action: HomeAction?, bank: BankCard, onSettings: () -> Unit, onLook: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("BudgetCopilot", style = Type.name)
            if (demo) {
                Text(
                    "Practice",
                    style = Type.small,
                    color = Look.colors.onChosen,
                    modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(10.dp)).background(Look.colors.chosen).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(Icons.settings, "Settings", onSettings)
        }
        // On top of the made-up numbers: getting real ones in is the thing to do next.
        if (demo && !bank.has) ImportCard(bank)
        if (demo) {
            val p = Demo.position(today)
            Hero(safeToSpend(p, today), p.nextPayday)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                billsBeforePayday(p.bills, today, p.nextPayday).firstOrNull()?.let { BillBlock(it, Modifier.weight(1f)) }
                FactBlock(Icons.up, Demo.pay.asDollars(), "Payday", "${p.nextPayday.weekday()}. About this much.", Look.colors.income, Modifier.weight(1f))
            }
        } else {
            NothingYet(onLook, bank)
        }
        if (demo && bank.has) ImportCard(bank)
        action?.let { ActionCard(it.title, it.text, it.button, it.onClick) }
    }
}

@Composable
fun Hero(s: SafeToSpend, payday: LocalDate) {
    val c = Look.colors.main
    val spoken = "You can spend ${s.perDay.asDollars()} a day until payday on ${payday.weekday()}. ${s.total.asDollars()} safe to spend in total. On track."
    BlockCard(c, Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken }, corner = 32, padding = PaddingValues(24.dp, 24.dp, 24.dp, 20.dp)) {
        Column(Modifier.clearAndSetSemantics { }) {
            Text("You can spend", style = Type.strong, color = c.soft)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BasicText(
                    s.perDay.asDollars(),
                    Modifier.weight(1f, fill = false),
                    style = Type.figure.copy(color = c.on, letterSpacing = (-4).sp, fontWeight = FontWeight(800)),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 40.sp, maxFontSize = 118.sp, stepSize = 2.sp),
                )
                Text("a day", style = Type.lead, color = c.on, modifier = Modifier.padding(bottom = 22.dp))
            }
            Text("until payday on ${payday.weekday()}", style = Type.lead, color = c.on)
            Box(Modifier.padding(top = 18.dp, bottom = 16.dp).fillMaxWidth().height(1.dp).background(c.on.copy(alpha = 0.35f)))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(s.total.asDollars(), style = Type.total, color = c.on)
                    Text("safe to spend in total", style = Type.small, color = c.soft)
                }
                Row(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(c.on).padding(start = 12.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.check, null, Modifier.size(18.dp), tint = c.fill)
                    Text("On track", style = Type.strong, color = c.fill)
                }
            }
        }
    }
}

@Composable
private fun BillBlock(b: Bill, modifier: Modifier) =
    FactBlock(Icons.phone, b.amount.asDollars(), b.name, "${b.due.weekday()}. Set aside.", Look.colors.bill, modifier)

@Composable
fun FactBlock(icon: ImageVector, figure: String, name: String, text: String, paint: Paint, modifier: Modifier = Modifier) {
    BlockCard(paint, modifier.fillMaxHeight().semantics(mergeDescendants = true) { }) {
        Column(Modifier.heightIn(min = 120.dp).fillMaxHeight()) {
            Icon(icon, null, Modifier.size(26.dp), tint = paint.on)
            Spacer(Modifier.weight(1f).heightIn(min = 14.dp))
            Text(figure, style = Type.figure, color = paint.on)
            Text(name, style = Type.strong, color = paint.on)
            Text(text, style = Type.small, color = paint.soft)
        }
    }
}

/** Scotiabank on the home screen: what is in, and the way to get it in. */
class BankCard(val has: Boolean, val started: Boolean, val newest: String?, val onImport: () -> Unit, val onSee: () -> Unit) {
    val button get() = if (started) "Carry on with Scotiabank" else if (has) "Get newer transactions" else "Import from Scotiabank"
}

@Composable
private fun ImportCard(b: BankCard) {
    val c = Look.colors.dark
    BlockCard(c, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                when {
                    b.started -> "Your import is partway"
                    b.has -> "Your Scotiabank transactions are in"
                    else -> "Bring in your own transactions"
                },
                style = Type.name, color = c.on,
            )
            Text(
                when {
                    b.started -> "It carries on where you stopped."
                    b.has -> b.newest ?: "Tap below for newer ones."
                    else -> "A guide does it with you, one tap at a time."
                },
                style = Type.body, color = c.soft,
            )
            BigButton(b.button, b.onImport, Modifier.padding(top = 8.dp))
            if (b.has) SmallButton("See your transactions", b.onSee, Paint(c.fill, c.on, c.soft))
        }
    }
}

@Composable
private fun NothingYet(onLook: () -> Unit, b: BankCard) {
    val c = Look.colors.main
    BlockCard(c, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (b.has) "Your Scotiabank transactions are in" else "Start with your Scotiabank transactions", style = Type.say, color = c.on)
            Text(
                when {
                    b.has -> listOfNotNull(b.newest, "Working out what's safe to spend comes in a later version.").joinToString(" ")
                    b.started -> "Your import is partway. It carries on where you stopped."
                    else -> "A guide does it with you, one tap at a time. After that, your number goes here."
                },
                style = Type.body, color = c.soft,
            )
            BigButton(b.button, b.onImport, Modifier.padding(top = 8.dp))
            if (b.has) SmallButton("See your transactions", b.onSee, Paint(c.fill, c.on, c.soft))
            else SmallButton("Look around with made-up numbers", onLook, Paint(c.fill, c.on, c.soft))
        }
    }
}
