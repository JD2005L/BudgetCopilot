package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Goal
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.Sort
import io.github.jd2005l.budgetcopilot.bank.Tfsa
import io.github.jd2005l.budgetcopilot.bank.count
import io.github.jd2005l.budgetcopilot.bank.goal
import io.github.jd2005l.budgetcopilot.bank.maybe
import io.github.jd2005l.budgetcopilot.bank.put
import io.github.jd2005l.budgetcopilot.bank.tfsaMoves
import io.github.jd2005l.budgetcopilot.bank.tidy
import io.github.jd2005l.budgetcopilot.bank.unsaid
import io.github.jd2005l.budgetcopilot.bank.without
import io.github.jd2005l.budgetcopilot.bank.worth
import io.github.jd2005l.budgetcopilot.guide.NEW_TFSA
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Room
import io.github.jd2005l.budgetcopilot.money.TfsaMove
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.asExact
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayYear = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)

/** What someone wants to save for, soonest first. Each opens the questions that fit it. */
@Composable
fun AddGoalScreen(hasTfsa: Boolean, onPick: (Sort, Tfsa?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Coming up", style = Type.name)
        Group {
            OpenRow("A birthday or holiday", "Comes back every year, and is ready each time") { onPick(Sort.DAY, null) }
            OpenRow("An event or a trip", "Something with a day, in the next year") { onPick(Sort.EVENT, null) }
            OpenRow("Something to buy", "With or without a date") { onPick(Sort.THING, null) }
        }
        Text("Long term", style = Type.name)
        Group {
            OpenRow("Something bigger", "Just in case, a home, a car, retirement") { onPick(Sort.LONG, null) }
            if (!hasTfsa) {
                OpenRow("My TFSA", "Type its room and what's in it once. The app keeps count from there.") { onPick(Sort.TFSA, Tfsa()) }
                OpenRow("A first TFSA", "I've never put money in one. See how much I could.") { onPick(Sort.TFSA, NEW_TFSA) }
            }
        }
    }
}

@Composable
private fun RoomBlock(r: Room?, today: LocalDate) {
    val over = r != null && r.left < Cents.ZERO
    val paint = if (over) Look.colors.press else Look.colors.bill
    BlockCard(paint, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                r == null -> {
                    Text("Room not known", style = Type.name, color = paint.on)
                    Text("Without it, the app can't warn you before too much goes in. Add it with Change this, below.", style = Type.small, color = paint.soft)
                }
                over -> {
                    Text("${Cents(-r.left.value).asDollars()} too much went in", style = Type.name, color = paint.on)
                    Text("The CRA charges 1% of that for each month it stays in. Taking it out soon keeps that small. If it looks wrong, check what you put in, below.", style = Type.small, color = paint.soft)
                }
                else -> {
                    Text("You can still put in ${r.left.asDollars()} this year", style = Type.name, color = paint.on)
                    Text(
                        when {
                            !r.upToDate -> "The limit for ${today.year} isn't known to the app yet, so this may be too low. It looks for it by itself."
                            r.januaryKnown -> "January 1 adds ${r.january.asDollars()}."
                            r.january > Cents.ZERO -> "January 1 gives back the ${r.january.asDollars()} you took out, plus the new year's limit."
                            else -> "January 1 adds the new year's limit."
                        },
                        style = Type.small, color = paint.soft,
                    )
                }
            }
        }
    }
}

/** Transfers that don't say where they went. A tap says so, and it can be for every one with that name. */
@Composable
private fun Which(money: Money, g: Goal, maybe: List<TfsaMove>, open: Boolean, onOpen: (Boolean) -> Unit, unsaid: Int) {
    val t = g.tfsa ?: return
    val shown = maybe.take(12)
    if (!open) return Group {
        OpenRow(if (unsaid == 1) "Was this transfer for your TFSA?" else "Were any of these for your TFSA?", if (unsaid == 1) "One doesn't say where it went. Tap to look." else "$unsaid transfers don't say where they went. Tap to look.") { onOpen(true) }
    }
    val picked = shown.filter { m -> t.puts.any { m.key in it.from } }
    Text("Turn on the ones for your TFSA", style = Type.name)
    Group {
        shown.forEach { m ->
            SwitchRow("${Cents(Math.abs(m.amount.value)).asExact()} ${if (m.amount > Cents.ZERO) "out of" else "into"} your account", "${tidy(m.name)}, ${m.day.format(dayYear)}", m in picked) { on ->
                money.change { d -> d.goal(g.id) { if (on) it.count(m) else it.without(m) } }
            }
        }
        picked.distinctBy { it.like }.forEach { m ->
            SwitchRow("Always count \"${tidy(m.name)}\"", "Every one with this name, now and later", m.like in t.always) { on ->
                money.change { d -> d.goal(g.id) { it.copy(tfsa = it.tfsa?.copy(always = if (on) t.always + m.like else t.always - m.like)) } }
            }
        }
    }
    BigButton(if (picked.isEmpty()) "None of these" else "That's all of them", {
        money.change { d -> d.goal(g.id) { now -> now.copy(tfsa = now.tfsa?.copy(no = now.tfsa.no + now.unsaid(maybe).map { it.key })) } }
        onOpen(false)
    })
}

@Composable
internal fun TfsaScreen(money: Money, g: Goal, today: LocalDate, onChange: () -> Unit, onGone: () -> Unit) {
    val t = g.tfsa ?: return
    var words by remember { mutableStateOf("") }
    var worth by remember { mutableStateOf("") }
    var said by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var round by remember { mutableIntStateOf(0) }
    var sure by remember { mutableStateOf<Int?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    fun put(cents: Long) {
        val room = g.room(today)?.left
        money.change { d -> d.goal(g.id) { it.put(cents, today) } }
        words = ""
        round++
        said = false to when {
            cents < 0 -> "Noted. That room comes back on January 1."
            room != null && cents > room.value -> "Noted, and that's more than your room. See above."
            else -> "Noted. Your room is updated."
        }
    }
    @Composable
    fun Said(aboutWorth: Boolean) = said?.takeIf { it.first == aboutWorth }?.let {
        Text(it.second, Modifier.padding(horizontal = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong, color = Look.colors.onChosen)
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GoalBlock(g, g.plan(money.data, today))
        RoomBlock(g.room(today), today)
        val found = remember(money.data.accounts, t.always) { money.data.tfsaMoves(t.always) }
        val maybe = g.maybe(found, today)
        val unsaid = g.unsaid(maybe).size
        if (unsaid > 0 || picking) Which(money, g, maybe, picking, { picking = it }, unsaid)
        if (g.kept > 0) Group {
            OpenRow("I moved ${Cents(g.kept).asDollars()} to my TFSA", "It's set aside in chequing. Tap once you've moved it.") { put(g.kept) }
        }
        Text("Money in or out", style = Type.name)
        Text("Transfers that say TFSA are counted by themselves when you bring in transactions. Type here what the app can't see.", Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet)
        key(round) { AmountField("Amount", words) { words = it; said = null } }
        Said(false)
        fun typed(way: Int) {
            val c = readTyped(words)?.takeIf { it > 0 }
            if (c == null) said = false to "Type an amount first, like 20."
            else if (way < 0 && t.seen != null && c > g.moved) said = false to "That's more than is in it. Update what it's worth first."
            else put(way * c)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("I put in", { typed(1) }, Modifier.weight(1f))
            BigButton("I took out", { typed(-1) }, Modifier.weight(1f), paint = Look.colors.dark)
        }
        Text("What it's worth now", style = Type.name)
        Text(
            (if (t.seen == null) "Type what your bank shows." else "Last updated ${LocalDate.ofEpochDay(t.seen).format(dayYear)}.") +
                if (t.grown > 0) " So far it has made ${Cents(t.grown).asDollars()} by itself." else "",
            Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet,
        )
        key(round) { AmountField("Worth now", worth) { worth = it; said = null } }
        Said(true)
        QuietButton("Save what it's worth", {
            val c = readTyped(worth)?.takeIf { it >= 0 }
            if (c == null) said = true to "Type an amount first, like 1250." else {
                money.change { d -> d.goal(g.id) { it.worth(c, today) } }
                worth = ""
                round++
                said = true to "Saved."
            }
        }, Modifier.fillMaxWidth())
        if (t.puts.isNotEmpty()) {
            Text("What went in and out", style = Type.name)
            Group {
                t.puts.withIndex().sortedByDescending { it.value.day }.take(12).forEach { (i, p) ->
                    val on = LocalDate.ofEpochDay(p.day)
                    OpenRow(
                        "${Cents(Math.abs(p.amount)).asDollars()} ${if (p.amount > 0) "in" else "out"}",
                        if (sure == i) "Tap again to take this off the list" else if (p.from.isEmpty() && p.within) "Earlier in ${on.year}, from you" else on.format(dayYear) + if (p.from.isEmpty()) ", from you" else ", from your transactions",
                    ) {
                        if (sure != i) sure = i else {
                            sure = null
                            money.change { d -> d.goal(g.id) { it.without(i) } }
                        }
                    }
                }
            }
        }
        Group {
            if (g.each > 0) SwitchRow("Pause", "Set nothing aside for now", g.paused) { on -> money.change { d -> d.goal(g.id) { it.copy(paused = on) } } }
            if (maybe.isNotEmpty() && unsaid == 0 && !picking) OpenRow("Which transfers were for it", "Look at them again") { picking = true }
            OpenRow("Change this", "Your room, what it should reach, or how much each payday", onChange)
            OpenRow(if (sure == -1) "Tap again to remove it" else "Stop tracking this", "Only in this app. Your TFSA stays as it is.") {
                if (sure != -1) sure = -1 else {
                    onGone()
                    money.change { d -> d.copy(goals = d.goals.filter { it.id != g.id }) }
                }
            }
        }
        Text(
            "This is worked out from your transactions, what you type here and the CRA's yearly limits. Count every TFSA you have, at any bank: they share one room.",
            Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet,
        )
    }
}
