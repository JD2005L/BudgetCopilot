package io.github.jd2005l.budgetcopilot.bank

import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Saving
import io.github.jd2005l.budgetcopilot.money.doneBy
import io.github.jd2005l.budgetcopilot.money.paydays
import java.time.LocalDate

/*
 * Credit cards. The aim is that every card is paid in full every month, so everything owed on one comes off the number.
 * A card that already has more on it than that can take gets a plan: each payday sets something aside for it until it is clear.
 */

/** Being cleared: with a plan, and something left. */
val Account.plans get() = kind == Kind.CARD && each > 0 && (carried ?: 0) > 0

internal fun Account.saving() = Saving(Cents(aside), Cents(each), Cents(maxOf(0, (carried ?: 0) - aside)), goal = false)

/** What to pay to it now: all of it, or with a plan what was bought on it since plus what is set aside. */
fun Account.toPay(): Cents? = balance?.let(Math::abs)?.let { owed ->
    when {
        carried == null -> Cents(owed)
        plans -> Cents(minOf(owed, maxOf(0, owed - carried) + aside))
        else -> null
    }
}

/** What is still carried. What was paid off came out of what was set aside. */
internal fun Account.carrying(now: Long?) = copy(carried = now, aside = maxOf(0, aside - maxOf(0, (carried ?: 0) - (now ?: 0))))

/** The least that was owed on any day since the last time, so that buying something after a payment doesn't look like old debt. */
internal fun lowest(owed: Long, old: Account, all: List<Entry>): Long {
    val since = all.filter { old.balanceDay == null || it.date.toEpochDay() >= old.balanceDay }
    return since.map { it.date }.distinct().minOfOrNull { day -> owed + since.filter { it.date > day }.sumOf { it.amount.value } }?.coerceIn(0, owed) ?: owed
}

/** Nothing goes into it now: paused, or a card comes first. */
fun MoneyData.rests(g: Goal) = g.paused || (g.waits && accounts.any { it.plans })

/** Paydays add to what is set aside for a card. One that is clear is paid in full from then on. */
internal fun MoneyData.withCards(today: LocalDate): MoneyData {
    if (accounts.none { it.carried != null }) return this
    val pay = goalPay(today)
    val next = accounts.map { a ->
        when {
            a.carried == null -> a
            a.carried <= 0 -> a.copy(carried = null, each = 0, aside = 0)
            !a.plans -> a
            else -> {
                val since = if (pay != null) pay.seen.map { it.date.toEpochDay() }.filter { it > a.counted } else paydays(null, LocalDate.ofEpochDay(a.counted), today).map { it.toEpochDay() }
                if (since.isEmpty()) a else a.copy(aside = minOf(a.carried, a.aside + a.each * since.size), counted = minOf(today.toEpochDay(), since.max()))
            }
        }
    }
    val waiting = next.any { it.plans }
    return if (next == accounts) this else copy(accounts = next, goals = if (waiting) goals else goals.map { it.copy(waits = false) })
}

fun MoneyData.card(id: String, how: (Account) -> Account) = copy(accounts = accounts.map { if (it.id == id) how(it) else it })

/** The next card to clear: the smallest first, because that is done soonest. */
fun MoneyData.toClear(): Account? = accounts.filter { it.kind == Kind.CARD && (it.carried ?: 0) > 0 && !it.plans }.minByOrNull { it.carried!! }.takeIf { accounts.none { it.plans } }

/** [each] payday for it from now on. What is owed today is what has to go. */
fun MoneyData.clear(id: String, each: Long, today: LocalDate): MoneyData {
    val from = (goalPay(today)?.seen?.last()?.date ?: today).toEpochDay()
    return card(id) { it.copy(carried = it.carried ?: Math.abs(it.balance ?: 0), each = each, counted = if (it.plans) it.counted else from) }
}

/** Goals that can wait for a card: those without a day to be ready by. */
fun MoneyData.canWait(): List<Goal> = goals.filter { it.sort != Sort.DAY && it.sort != Sort.EVENT && it.each > 0 && !it.paused }

/** One speed to clear a card at, and what it does. */
class Clearing(val each: Cents, val done: LocalDate?, val perDay: Cents)

private const val STEP = 5_00L
private const val LEAST_A_DAY = 10_00L

/** The most each payday that still leaves [keep] percent of the number, and never less than $10 a day. Null when there is no room for anything. */
fun MoneyData.clearing(id: String, keep: Int, today: LocalDate): Clearing? {
    fun with(each: Long) = clear(id, each, today).figures(today).outlook
    val most = with(1)?.takeIf { !it.isShort }?.most ?: return null
    val floor = maxOf(LEAST_A_DAY, most.value * keep / 100)
    fun fits(n: Long) = with(n * STEP)!!.let { !it.isShort && it.most.value >= floor }
    val a = clear(id, 1, today).account(id)!!
    val left = a.carried!! - a.aside
    var low = 0L
    var high = maxOf(1, (left + STEP - 1) / STEP)
    while (low < high) {
        val middle = (low + high + 1) / 2
        if (fits(middle)) low = middle else high = middle - 1
    }
    if (low == 0L) return null
    return Clearing(Cents(low * STEP), doneBy(Cents(left), Cents(low * STEP), goalPay(today), today), with(low * STEP)!!.most)
}
