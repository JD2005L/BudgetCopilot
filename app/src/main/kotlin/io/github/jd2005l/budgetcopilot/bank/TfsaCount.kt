package io.github.jd2005l.budgetcopilot.bank

import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.TfsaMove
import io.github.jd2005l.budgetcopilot.money.TfsaMoves
import io.github.jd2005l.budgetcopilot.money.Fund
import io.github.jd2005l.budgetcopilot.money.tfsaMoves
import java.time.LocalDate
import kotlin.math.abs

/** An account that is a TFSA itself, going by the name someone gave it. */
val Account.isTfsa get() = fund == Fund.TFSA

/** What it is, when it has rules of its own. The bank's name goes first. */
val Account.fund: Fund? get() = Fund.entries.find { it.says(name) } ?: Fund.entries.find { it.says(nick.orEmpty()) }

/** Money in the imported transactions that went into the TFSA, or the education plan, or came out, and what might have. */
fun MoneyData.tfsaMoves(always: Set<String> = emptySet(), of: Fund = Fund.TFSA): TfsaMoves {
    val open = accounts.filter { !it.kind.owed }
    val own = open.filter { it.fund == of }
    val others = open.filter { it.fund == null }
    return tfsaMoves(own.map { a -> a.entries.map { it.open() } }, others.map { a -> a.entries.map { it.open() } }, always, of)
}

/** What was found for [g]. With a plan for more than one child, nobody but the family knows which one it was for, so it gets asked. */
fun MoneyData.movesFor(g: Goal): TfsaMoves {
    val t = g.tfsa ?: return TfsaMoves(emptyList(), emptyList())
    val all = tfsaMoves(t.always, t.fund)
    val others = goals.filter { it.id != g.id && it.tfsa?.fund == t.fund }
    if (others.isEmpty()) return all
    val theirs = others.flatMap { it.tfsa!!.puts }.flatMap { it.from }.toSet()
    val (mine, open) = all.sure.partition { it.like in t.always && !t.fund.says(it.name) }
    return TfsaMoves(mine, (all.maybe + open).filter { it.key !in theirs }.sortedBy { it.day })
}

private fun inside(key: String) = key.startsWith("in ")

/**
 * Counts one that was found. When someone typed it in already, or it was seen from the other account, that one is it.
 * If it had happened before they last said what the TFSA is worth, that worth has it in it.
 */
fun Goal.count(m: TfsaMove): Goal {
    val t = tfsa ?: return this
    if (t.puts.any { m.key in it.from }) return this
    val day = m.day.toEpochDay()
    val twin = t.puts.indexOfFirst { p ->
        p.amount == m.amount.value && abs(p.day - day) <= SAME_DAYS && (if (p.from.isEmpty()) !p.within else p.from.none { inside(it) == m.inside })
    }
    if (twin >= 0) {
        val p = t.puts[twin]
        // The bank's day is the one that counts for the CRA.
        return copy(tfsa = t.copy(no = t.no - m.key, puts = t.puts.toMutableList().also { it[twin] = p.copy(day = if (p.from.isEmpty()) day else p.day, from = p.from + m.key) }))
    }
    val within = t.seen != null && day <= t.seen
    val held = if (m.amount > Cents.ZERO) minOf(kept, m.amount.value) else 0
    return copy(
        kept = kept - held,
        moved = if (within) moved else maxOf(0, moved + m.amount.value),
        tfsa = t.copy(
            no = t.no - m.key,
            puts = t.puts + Put(day, m.amount.value, listOf(m.key), within, held),
            grown = if (t.wasGrowth(within, day)) t.grown - m.amount.value else t.grown,
        ),
    )
}

/** Money nobody knew about looked like growth when the worth was typed, unless that was the first time. */
private fun Tfsa.wasGrowth(within: Boolean, day: Long) = within && day > (first ?: since ?: Long.MAX_VALUE)

/** Taken back: it was a mistake, or it wasn't for the TFSA. It isn't counted by itself again. */
fun Goal.without(at: Int): Goal {
    val t = tfsa ?: return this
    val p = t.puts[at]
    return copy(
        kept = kept + p.held,
        moved = if (p.within) moved else maxOf(0, moved - p.amount),
        tfsa = t.copy(
            puts = t.puts.filterIndexed { i, _ -> i != at },
            no = t.no + p.from,
            grown = if (p.from.isNotEmpty() && t.wasGrowth(p.within, p.day)) t.grown + p.amount else t.grown,
        ),
    )
}

fun Goal.without(m: TfsaMove): Goal = tfsa?.puts?.indexOfFirst { m.key in it.from }?.takeIf { it >= 0 }?.let(::without) ?: this

/** Transfers since the start that might have been for the TFSA. */
fun Goal.maybe(found: TfsaMoves, today: LocalDate): List<TfsaMove> {
    val t = tfsa ?: return emptyList()
    val picked = t.puts.flatMap { it.from }.toSet()
    // One that was picked stays on the list, so that it can be taken off again.
    return (found.maybe + found.sure.filter { it.like in t.always && !t.fund.says(it.name) }).filter { it.day.toEpochDay() >= (t.since ?: 0) && it.day <= today }
        .sortedByDescending { it.day }.let { all -> all.filter { it.key in picked || it.key !in t.no } + all.filter { it.key !in picked && it.key in t.no } }
}

/** The ones nobody has said yes or no to. */
fun Goal.unsaid(maybe: List<TfsaMove>): List<TfsaMove> = tfsa?.let { t -> maybe.filter { m -> m.key !in t.no && t.puts.none { m.key in it.from } } }.orEmpty()

/** Everything found since the start, counted, and what the TFSA's own account says it is worth. */
fun MoneyData.tfsaCounted(today: LocalDate): MoneyData {
    if (goals.none { it.tfsa != null }) return this
    return copy(goals = goals.map { g ->
        val t = g.tfsa ?: return@map g
        // Before 0.9.0 there was no start: everything up to when they last looked had been typed in.
        val since = t.since ?: t.seen ?: g.counted
        val counted = movesFor(g).sure
            .filter { it.day.toEpochDay() > since && it.day <= today && it.key !in t.no }
            .fold(g.copy(tfsa = t.copy(since = since))) { was, m -> was.count(m) }
        val own = if (goals.count { it.tfsa?.fund == t.fund } > 1) emptyList() else accounts.filter { it.fund == t.fund && !it.kind.owed }
        val on = own.minOfOrNull { it.balanceDay ?: 0 } ?: 0
        if (own.isEmpty() || own.any { it.balance == null } || on <= (t.seen ?: 0) || on > today.toEpochDay()) counted
        else counted.worth(own.sumOf { it.balance ?: 0 }, LocalDate.ofEpochDay(on))
    })
}

/** What went in during a year, and each time some came out, as far as the transactions show. */
class TfsaYear(val put: Long, val took: List<Put>)

fun MoneyData.tfsaYear(year: Int, today: LocalDate, of: Fund = Fund.TFSA): TfsaYear {
    val puts = tfsaMoves(of = of).sure.filter { it.day.year == year && it.day <= today }.fold(Goal(tfsa = Tfsa())) { g, m -> g.count(m) }.tfsa!!.puts
    return TfsaYear(puts.filter { it.amount > 0 }.sumOf { it.amount }, puts.filter { it.amount < 0 }.map { it.copy(within = true) })
}

/** Money went into a TFSA or an education plan, or there is an account for one, and nothing keeps count of it yet. */
fun MoneyData.uncounted(): Fund? = Fund.entries.find { f ->
    goals.none { it.tfsa?.fund == f } && (accounts.any { it.fund == f && it.linked } || tfsaMoves(of = f).sure.isNotEmpty())
}

/** The same education plan, with its amounts from before this year instead of before an earlier one. */
fun Goal.restated(today: LocalDate): Goal {
    val t = tfsa ?: return this
    val r = t.resp ?: return this
    if (t.year == today.year) return this
    val earlier = t.puts.filter { it.amount > 0 && LocalDate.ofEpochDay(it.day).year in t.year until today.year }.sumOf { it.amount }
    return copy(tfsa = t.copy(year = today.year, resp = r.copy(put = r.put?.plus(earlier), grant = r.grant?.let { grant(today)?.before?.value })))
}

private const val SAME_DAYS = 7
