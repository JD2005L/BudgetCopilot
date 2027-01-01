package io.github.jd2005l.budgetcopilot.bank

import io.github.jd2005l.budgetcopilot.money.next
import io.github.jd2005l.budgetcopilot.money.Ahead
import io.github.jd2005l.budgetcopilot.money.CardBill
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Floor
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Regular
import io.github.jd2005l.budgetcopilot.money.aYear
import io.github.jd2005l.budgetcopilot.money.ahead
import io.github.jd2005l.budgetcopilot.money.easyAmount
import io.github.jd2005l.budgetcopilot.money.mainPay
import io.github.jd2005l.budgetcopilot.money.room
import io.github.jd2005l.budgetcopilot.money.total
import io.github.jd2005l.budgetcopilot.money.usualDay
import java.time.LocalDate

/*
 * The safety floor: an amount in chequing that the app treats as zero. Nobody has all of it on the first day, so it
 * starts at what can be kept back now and grows each payday by part of what that pay can spare. Bills, cards and goals
 * come first. When money is tight it gives way, because that is what it is for, and comes back once there is room.
 */

const val FLOOR = 1_000_00L
private const val STEP = 5_00L
private val LEAST = Cents.dollars(5)
private val ENOUGH = Cents.dollars(10)

/** What it grows to. Someone who wanted nothing kept back before there was a floor still gets nothing. */
val Plan.floorTo get() = floor ?: if (cushion == 0L) 0 else maxOf(FLOOR, cushion)

fun MoneyData.floor() = Floor(Cents(plan.cushion), Cents(plan.floorStep), Cents(maxOf(plan.floorTo, plan.cushion)))

/** What stays on a card costs interest, so clearing it comes before the floor. */
val MoneyData.cardFirst get() = accounts.any { it.kind == Kind.CARD && (it.carried ?: 0) > 0 }

/** Someone said how far it should grow. Further than before, it gets a new start from what can be kept back now. */
fun MoneyData.floorIs(cents: Long, today: LocalDate) = copy(
    plan = plan.copy(floor = cents, cushion = minOf(maxOf(plan.cushion, minOf(cents, 100_00)), cents), floorBuilt = minOf(maxOf(plan.floorBuilt, plan.cushion), cents), floorBase = minOf(100_00, cents),
        floorCounted = if (cents > plan.floorTo) 0 else plan.floorCounted),
).let { if (it.plan.ready) it.withFloor(today) else it }

/** What is spent on a usual day, or three quarters of the number while that isn't known. */
private fun MoneyData.everyday(counted: List<Regular>, most: Cents): Cents = usualDay(pots(), counted, notSpending())?.let { maxOf(Cents.ZERO, it) } ?: Cents(most.value * 3 / 4)

/** What someone usually spends a day besides bills, on debit and cards together. Null while too little is known. */
fun MoneyData.usual(found: List<Regular>): Cents? = usualDay(pots(), counted(found), notSpending())?.takeIf { it > Cents.ZERO }

/** What a payday has over after bills, usual spending and what goals take already. Null while usual spending isn't known. */
fun MoneyData.overEachPayday(today: LocalDate): Cents? {
    val found = figures(today).found
    val counted = counted(found)
    val pay = mainPay(counted) ?: return null
    val usual = usual(found) ?: return null
    return Cents(over(counted, usual) / pay.rhythm.perYear - goals.filter { !rests(it) && it.left(today) > 0 }.sumOf { it.each } - accounts.filter { it.plans }.sumOf { it.each } - plan.floorStep)
}

private fun over(counted: List<Regular>, usual: Cents) = counted.filter { it.income }.map { it.aYear() }.total().value - counted.filter { !it.income }.map { it.aYear() }.total().value - usual.value * 365

/** An easy start for something without a date: a little of each pay, and less when usual spending doesn't leave that. */
fun MoneyData.easy(left: Cents, today: LocalDate): Cents =
    easyAmount(left, goalPay(today)).let { e -> overEachPayday(today)?.let { minOf(e, maxOf(Cents.dollars(5), Cents(Math.floorDiv(it.value / 2, 5_00L) * 5_00))) } ?: e }.let { minOf(it, left) }

/** Paydays make it grow, and a tight time takes some of it. What was in the app before there was a floor counts as its start. */
internal fun MoneyData.withFloor(today: LocalDate): MoneyData {
    if (!plan.ready) return this
    val f = figures(today, alerts = false)
    val o = f.outlook ?: return this
    val counted = counted(f.found)
    val pay = mainPay(counted)
    val usual = maxOf(ENOUGH, everyday(counted, o.most))
    val calm = !o.isShort && o.pull == null && slip == null && !cardFirst
    val to = plan.floorTo
    val first = plan.floorCounted == 0L
    val base = minOf(to, if (first && plan.floorBase == 0L) plan.cushion else plan.floorBase)
    fun whole(c: Long) = Math.floorDiv(c, STEP) * STEP
    val since = if (first) 0 else pay?.seen.orEmpty().count { it.date.toEpochDay() > plan.floorCounted }
    val built = minOf(to, when {
        first && calm -> plan.cushion + whole(maxOf(0, o.room(Cents(usual.value * 5 / 4), today).value))
        else -> maxOf(plan.floorBuilt, plan.cushion, plan.cushion + plan.floorStep * since)
    })
    val now = when {
        o.most < LEAST -> maxOf(base, minOf(plan.cushion, whole(plan.cushion + o.room(ENOUGH, today).value)))
        built > plan.cushion && calm -> minOf(built, plan.cushion + whole(maxOf(0, o.room(usual, today).value)))
        else -> minOf(to, plan.cushion)
    }
    val last = (pay?.seen?.last()?.date ?: today).toEpochDay()
    val next = copy(plan = plan.copy(floor = to, floorBase = base, floorBuilt = maxOf(built, now), cushion = now, floorCounted = if (first) last else maxOf(plan.floorCounted, last)))
    return next.copy(plan = next.plan.copy(floorStep = next.floorStep(counted, pay, usual, today)))
}

/** Half of what a payday has over, after bills, cards, goals and usual spending. Never so much that the number drops below that. */
private fun MoneyData.floorStep(counted: List<Regular>, pay: Regular?, usual: Cents, today: LocalDate): Long {
    val left = plan.floorTo - plan.cushion
    if (left <= 0 || pay == null || cardFirst) return 0
    val times = pay.rhythm.perYear
    val over = over(counted, usual)
    val goals = goals.filter { !rests(it) && it.left(today) > 0 }.sumOf { it.each }
    val most = minOf(left, if (usualDay(pots(), counted, notSpending()) == null) easyAmount(Cents(left), pay).value else (over / times - goals) / 2)
    fun number(step: Long) = copy(plan = plan.copy(floorStep = step)).figures(today, alerts = false).outlook!!.most
    val without = number(0)
    return generateSequence(most / STEP * STEP) { it / 2 / STEP * STEP }.takeWhile { it > 0 }.find { number(it) >= minOf(without, usual) } ?: 0
}

/** The days ahead with everything on them: this month and the two after it. */
fun MoneyData.ahead(today: LocalDate): Ahead? = figures(today).let { withPayments().aheadOf(it, today) }

private fun MoneyData.aheadOf(f: Figures, today: LocalDate): Ahead? {
    val most = f.outlook?.most ?: return null
    val counted = counted(f.found)
    val cards = accounts.filter { it.kind == Kind.CARD && it.balance != null && (it.linked || !plan.ready) }.map { a ->
        val due = due(a, today)
        // Paid already: what is on it now is for the next time.
        val on = due?.let { if (it.paid == null) it.on else a.dueDay!!.let { d -> it.on.withDayOfMonth(1).plusMonths(1).let { m -> m.withDayOfMonth(minOf(d, m.lengthOfMonth())) } } }
        CardBill(a.called, Cents(maxOf(0, Math.abs(a.balance!!) - (a.carried ?: 0))), on)
    }
    val until = today.withDayOfMonth(1).plusMonths(3).plusDays(6)
    // One that falls within these days is on its own day. For later ones, what is put aside isn't there to spend.
    val later = forBills(counted, today).filter { it.first.next() > until }.map { it.second }
    return ahead(pots(), counted, savings(today) + later, cards, everyday(counted, most), floor(), today, until, f.outlook.taps)
}
