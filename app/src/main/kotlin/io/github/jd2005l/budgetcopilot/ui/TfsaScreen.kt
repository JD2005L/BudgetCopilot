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
import io.github.jd2005l.budgetcopilot.bank.movesFor
import io.github.jd2005l.budgetcopilot.bank.Resp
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
fun AddGoalScreen(hasTfsa: Boolean, hasResp: Boolean, onPick: (Sort, Tfsa?) -> Unit) {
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
            OpenRow(if (hasResp) "Another RESP" else "An RESP", if (hasResp) "One for each child" else "For a child's education. The government adds a fifth.") { onPick(Sort.RESP, Tfsa(resp = Resp())) }
        }
    }
}

/** The grant that can still come this year, and what may still go in. */
@Composable
private fun GrantBlock(g: Goal, today: LocalDate) {
    val r = g.grant(today) ?: return
    val left = g.room(today)?.left
    val over = left != null && left < Cents.ZERO
    val paint = if (over) Look.colors.press else Look.colors.bill
    BlockCard(paint, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                when {
                    over -> "${Cents(-left.value).asDollars()} too much went in"
                    r.over -> "No more grant"
                    r.depends -> "The grant depends on earlier years"
                    r.more > Cents.ZERO -> "Up to about ${r.more.asDollars()} more grant can come this year"
                    g.resp?.grant != null && r.before + r.coming >= Cents.dollars(7_200) -> "All of the grant has come"
                    else -> "This year's grant is complete"
                },
                style = Type.name, color = paint.on,
            )
            Text(
                when {
                    over -> "One child can have $50,000 put in, in every plan together. Above it, 1% is charged for each month it stays in. Ask whoever holds the plan how to take it out."
                    r.over -> "It stops after the year a child turns 17. What's in the plan can keep growing."
                    r.depends -> "In the year a child turns 16 or 17 it only comes if enough went in before. Whoever holds the plan can tell you."
                    else -> listOfNotNull(
                        if (r.coming > Cents.ZERO) "About ${r.coming.asDollars()} comes for what went in this year." else null,
                        if (r.more > Cents.ZERO) "Every dollar you put in by December 31 brings 20 cents, until ${r.put.asDollars()} more has gone in." else null,
                        if (g.resp?.grant == null) "Earlier years may have more to catch up. Add what came so far with Change this." else null,
                    ).joinToString(" ")
                },
                style = Type.small, color = paint.soft,
            )
            if (!over && left != null) Text("${left.asDollars()} may still go in, over all the years.", style = Type.small, color = paint.soft)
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
        OpenRow(if (unsaid == 1) "Was this transfer for ${g.name}?" else "Were any of these for ${g.name}?", if (unsaid == 1) "One doesn't say where it went. Tap to look." else "$unsaid transfers don't say where they went. Tap to look.") { onOpen(true) }
    }
    val picked = shown.filter { m -> t.puts.any { m.key in it.from } }
    Text("Turn on the ones for ${g.name}", style = Type.name)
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
    val label = t.fund.label
    val resp = t.resp != null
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
            cents < 0 -> if (resp) "Noted. Taking out what you put in can mean that grants go back." else "Noted. That room comes back on January 1."
            room != null && cents > room.value -> "Noted, and that's more than ${if (resp) "may go in" else "your room"}. See above."
            resp -> "Noted. The grant is updated."
            else -> "Noted. Your room is updated."
        }
    }
    @Composable
    fun Said(aboutWorth: Boolean) = said?.takeIf { it.first == aboutWorth }?.let {
        Text(it.second, Modifier.padding(horizontal = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong, color = Look.colors.onChosen)
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GoalBlock(g, g.plan(money.data, today))
        if (resp) GrantBlock(g, today) else RoomBlock(g.room(today), today)
        val found = remember(money.data.accounts, money.data.goals) { money.data.movesFor(g) }
        val maybe = g.maybe(found, today)
        val unsaid = g.unsaid(maybe).size
        if (unsaid > 0 || picking) Which(money, g, maybe, picking, { picking = it }, unsaid)
        if (g.kept > 0) Group {
            OpenRow("I moved ${Cents(g.kept).asDollars()} to my $label", "It's set aside in chequing. Tap once you've moved it.") { put(g.kept) }
        }
        Text("Money in or out", style = Type.name)
        Text((if (resp && money.data.goals.count { it.resp != null } > 1) "With more than one plan, the app asks which one a transfer was for." else "Transfers that say $label are counted by themselves when you bring in transactions.") + " Type here what the app can't see.", Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet)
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
                if (t.grown > 0) " So far it has ${if (resp) "gained ${Cents(t.grown).asDollars()}, grants included" else "made ${Cents(t.grown).asDollars()} by itself"}." else "",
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
            OpenRow("Change this", if (resp) "What went in, the grants, or how much each payday" else "Your room, what it should reach, or how much each payday", onChange)
            OpenRow(if (sure == -1) "Tap again to remove it" else "Stop tracking this", "Only in this app. Your $label stays as it is.") {
                if (sure != -1) sure = -1 else {
                    onGone()
                    money.change { d -> d.copy(goals = d.goals.filter { it.id != g.id }) }
                }
            }
        }
        Text(
            if (resp) "This is worked out from your transactions, what you type here and the government's basic grant. Families with a lower income can get more. Count every plan the child has, also one from someone else: they share the same limits."
            else "This is worked out from your transactions, what you type here and the CRA's yearly limits. Count every TFSA you have, at any bank: they share one room.",
            Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet,
        )
    }
}
