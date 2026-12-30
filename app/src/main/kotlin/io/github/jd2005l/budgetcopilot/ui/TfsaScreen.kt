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
import io.github.jd2005l.budgetcopilot.bank.goal
import io.github.jd2005l.budgetcopilot.bank.put
import io.github.jd2005l.budgetcopilot.bank.without
import io.github.jd2005l.budgetcopilot.bank.worth
import io.github.jd2005l.budgetcopilot.guide.NEW_TFSA
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Room
import io.github.jd2005l.budgetcopilot.money.asDollars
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
                OpenRow("My TFSA", "I have one already. Keep track of it and its room.") { onPick(Sort.TFSA, Tfsa()) }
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
                            !r.upToDate -> "The limit for ${today.year} isn't in this version of the app yet, so this may be too low."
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

@Composable
internal fun TfsaScreen(money: Money, g: Goal, today: LocalDate, onChange: () -> Unit, onGone: () -> Unit) {
    val t = g.tfsa ?: return
    var words by remember { mutableStateOf("") }
    var worth by remember { mutableStateOf("") }
    var said by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var round by remember { mutableIntStateOf(0) }
    var sure by remember { mutableStateOf<Int?>(null) }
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
        if (g.kept > 0) Group {
            OpenRow("I moved ${Cents(g.kept).asDollars()} to my TFSA", "It's set aside in chequing. Tap once you've moved it.") { put(g.kept) }
        }
        Text("Money in or out", style = Type.name)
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
                        if (sure == i) "Tap again to take this off the list" else if (on.dayOfYear == 1) "Earlier in ${on.year}" else on.format(dayYear),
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
            OpenRow("Change this", "Your room, what it should reach, or how much each payday", onChange)
            OpenRow(if (sure == -1) "Tap again to remove it" else "Stop tracking this", "Only in this app. Your TFSA stays as it is.") {
                if (sure != -1) sure = -1 else {
                    onGone()
                    money.change { d -> d.copy(goals = d.goals.filter { it.id != g.id }) }
                }
            }
        }
        Text(
            "This is worked out from what you type here, with the CRA's yearly limits. Count every TFSA you have, at any bank: they share one room.",
            Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet,
        )
    }
}
