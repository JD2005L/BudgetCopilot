package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Change
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.main
import io.github.jd2005l.budgetcopilot.bank.months
import io.github.jd2005l.budgetcopilot.bank.nameFor
import io.github.jd2005l.budgetcopilot.bank.saved
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Month
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.asExact
import io.github.jd2005l.budgetcopilot.money.mostMoved
import io.github.jd2005l.budgetcopilot.money.nearestDollars
import io.github.jd2005l.budgetcopilot.money.out
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val name = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
private val nameYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val monthDay = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

internal fun Month.called(today: LocalDate): String = from.format(if (from.year == today.year || from > today.minusMonths(6)) name else nameYear)

/** One sentence that says how it compares. It states what happened and leaves it at that. */
internal fun Month.how(before: Month?, today: LocalDate): String {
    if (!whole) return if (to.plusDays(1).dayOfMonth == 1) "The app knows it from ${from.format(monthDay)} on." else "That's through ${to.format(monthDay)}."
    if (before == null || !before.whole) return "There's no whole month before it to compare with yet."
    val off = spent - before.spent
    val first = if (Math.abs(off.value) < 20_00) "About the same as ${before.called(today)}." else "About ${Cents(Math.abs(off.value)).nearestDollars()} ${if (off > Cents.ZERO) "more" else "less"} than ${before.called(today)}."
    return first + (mostMoved(this, before)?.let { (g, by) -> " ${g.label} changed the most: about ${Cents(Math.abs(by.value)).nearestDollars()} ${if (by > Cents.ZERO) "more" else "less"}." } ?: "")
}

/** A look back at each month: what came in, the bills, and what the rest went to. [start] is the month to open on. */
@Composable
fun MonthsScreen(data: MoneyData, today: LocalDate, start: LocalDate?) {
    val all = remember(data, today) { data.months(today) }
    if (all.isEmpty()) {
        Text("It shows up here once your transactions are in.", style = Type.body, color = Look.colors.quiet)
        return
    }
    var at by rememberSaveable { mutableIntStateOf((all.find { start != null && it.to.withDayOfMonth(1) == start } ?: all.main()).let(all::indexOf).coerceAtLeast(0)) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val i = at.coerceIn(all.indices)
    val m = all[i]
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BlockCard(Look.colors.main, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(22.dp)) {
            val c = Look.colors.main
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(m.called(today), style = Type.say, color = c.on)
                Text("About ${m.spent.nearestDollars()} on things besides bills", style = Type.title, color = c.on)
                Text(m.how(all.getOrNull(i + 1), today), style = Type.body, color = c.soft)
            }
        }
        if (all.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            all.getOrNull(i + 1)?.let { SmallButton(it.called(today), { at = i + 1; open = null }) }
            Spacer(Modifier.weight(1f))
            all.getOrNull(i - 1)?.let { SmallButton(it.called(today), { at = i - 1; open = null }) }
        }
        if (m.went.isNotEmpty()) Group {
            val most = m.went.first().second.out().value.coerceAtLeast(1)
            m.went.forEach { (g, l) ->
                val sum = l.out()
                val here = open == g.name
                Column(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (here) "Close" else "Show what's in it") { open = if (here) null else g.name }
                        .semantics(mergeDescendants = true) { stateDescription = if (here) "Open" else "Closed" }.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(g.label, Modifier.weight(1f), style = Type.strong)
                        Text(sum.nearestDollars(), style = Type.strong)
                    }
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Look.colors.ground)) {
                        Box(Modifier.fillMaxWidth((sum.value.toFloat() / most).coerceIn(0.02f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Look.colors.main.fill))
                    }
                }
                if (here) Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    l.take(MOST).forEach { e ->
                        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(data.nameFor(e.saved()) ?: e.name.ifBlank { "No description" }, style = Type.body)
                                Text(e.date.format(monthDay), style = Type.small, color = Look.colors.quiet)
                            }
                            Text(Cents(-e.amount.value).asExact(), style = Type.body)
                        }
                    }
                    if (l.size > MOST) Text("And ${l.size - MOST} more.", style = Type.small, color = Look.colors.quiet)
                }
            }
        }
        if (m.pay > Cents.ZERO || m.bills > Cents.ZERO) Group {
            @Composable fun Fact(what: String, c: Cents) = Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text(what, Modifier.weight(1f), style = Type.strong)
                Text(c.asDollars(), style = Type.strong)
            }
            Fact("Pay", m.pay)
            Fact("Regular bills", m.bills)
        }
        Text("The app sorts these by the bank's own words, so some land in the wrong place. Nothing depends on it: your number doesn't use them. Money between your own accounts isn't in here, and refunds aren't taken off.", style = Type.small, color = Look.colors.quiet)
    }
}

private const val MOST = 40

/** What the last download brought, and what it did to the number. */
@Composable
fun ChangeCard(c: Change, now: Cents, onSeen: () -> Unit) {
    val p = Look.colors.income
    BlockCard(p, Modifier.fillMaxWidth(), padding = PaddingValues(start = 20.dp, top = 16.dp, end = 16.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(if (c.count == 1) "1 new transaction" else "${c.count} new transactions", style = Type.strong, color = p.on)
                Text(c.words(now), style = Type.small, color = p.soft)
            }
            SmallButton("Got it", onSeen)
        }
    }
}

internal fun Change.words(now: Cents): String {
    val flows = listOfNotNull("${Cents(spent).nearestDollars()} spent besides bills".takeIf { spent > 0 }, "${Cents(came).nearestDollars()} came in".takeIf { came > 0 }).joinToString(" and ")
    val number = was?.let { w -> if (Cents(w).asDollars() == now.asDollars()) "Your number is still ${now.asDollars()} a day." else "Your number was ${Cents(w).asDollars()} a day, and now it's ${now.asDollars()}." }
    return listOfNotNull(flows.takeIf { it.isNotEmpty() }?.let { "$it." }, number).joinToString(" ")
}
