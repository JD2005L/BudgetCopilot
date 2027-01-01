package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS

/** What is treated as zero: [now], and [step] more each payday until it is [most]. */
class Floor(val now: Cents, val step: Cents, val most: Cents) {
    /** After that many more paydays. */
    fun after(paydays: Int) = maxOf(now, minOf(most, Cents(now.value + step.value * paydays)))
}

/** A card that has to be paid: [owed] on the day [on], or at once when that day isn't known. */
class CardBill(val name: String, val owed: Cents, val on: LocalDate?)

enum class What { PAY, BILL, CARD, GOAL }

/** Something on a day of the calendar. [amount] has a minus when it goes out. */
class Happening(val name: String, val amount: Cents, val what: What, /** An estimate, because it isn't the same every time. */ val about: Boolean = false)

/** One day of the calendar: what comes and goes, and about what is [left] at the end of it. */
class AheadDay(val day: LocalDate, val left: Cents, val floor: Cents, val happens: List<Happening>)

/** Fine, into the safety floor, or next to nothing left. */
enum class Mood { FINE, DIPS, EMPTY }

/** Less than this left is as good as nothing. */
private val NOTHING = Cents.dollars(100)

/** What buying something on a day leads to. */
class Outcome(val mood: Mood, /** The day it gets closest to the floor, or furthest below. */ val low: AheadDay, val left: Cents, /** It would be just as bad without buying it. */ val anyway: Boolean)

/** Every day from today on, with pay, bills, cards, goals and usual spending on it. */
class Ahead(val days: List<AheadDay>, /** What is spent on a usual day. */ val everyday: Cents, /** False when no regular pay is known, so that it can't look further than a month. */ val pay: Boolean) {
    /** What is left on a day when something for [price] is bought on [on]. */
    fun left(d: AheadDay, price: Cents, on: LocalDate) = if (d.day >= on) d.left - price else d.left

    fun mood(left: Cents, floor: Cents) = if (left < NOTHING) Mood.EMPTY else if (left < floor) Mood.DIPS else Mood.FINE

    fun outcome(price: Cents, on: LocalDate): Outcome {
        val after = days.filter { it.day >= on }.ifEmpty { days.takeLast(1) }
        val low = after.minBy { it.left.value - it.floor.value }
        // The least there is says more than the distance to the floor once it is next to nothing.
        val least = after.minBy { it.left.value }
        val worst = if (least.left - price < NOTHING) least else low
        fun of(p: Cents) = after.maxOf { mood(it.left - p, it.floor) }
        val mood = of(price)
        return Outcome(mood, worst, worst.left - price, mood != Mood.FINE && of(Cents.ZERO) == mood)
    }

    /** The first day it can be bought and everything after it stays above the floor. Far enough from the end that a month after it is known. */
    fun best(price: Cents): LocalDate? = days.dropLast(MONTH).ifEmpty { days.take(1) }.find { outcome(price, it.day).mood == Mood.FINE }?.day

    private companion object { const val MONTH = 28 }
}

/**
 * The days ahead, one by one. It starts from the same money as [outlook], only here a card is paid on its own day and
 * [everyday] is what someone usually spends, not the most they could. What is set aside for goals isn't counted as left.
 */
fun ahead(pots: List<Pot>, regulars: List<Regular>, savings: List<Saving>, cards: List<CardBill>, everyday: Cents, floor: Floor, today: LocalDate, until: LocalDate, taps: List<Tap> = emptyList()): Ahead? {
    val chequing = pots.filter { it.kind == Kind.CHEQUING }
    if (chequing.isEmpty() || missingBalance(pots) != null) return null
    val knownTo = chequing.minOf { it.knownTo }
    val first = minOf(today, knownTo.plusDays(1))
    val known = regulars.any { it.income }
    val end = if (known) until else minOf(until, today.plusDays(LASTS))
    val all = regulars.flatMap { it.expected(end) }.groupBy { maxOf(today, it.moment(knownTo)) }
    val main = mainPay(regulars)
    val months = if (known) emptySet() else paydays(null, today, end).toSet()

    var left = chequing.map { it.balance!! }.total() - savings.map { it.held }.total() -
        taps.filter { it.day < first }.map { it.amount }.total() - maxOf(Cents(everyday.value * DAYS.between(first, today)), taps.filter { it.day >= first && it.day < today }.map { it.amount }.total())
    val now = taps.filter { it.day >= today }.map { it.amount }.total()
    val togo = savings.map { it.left.value }.toLongArray()
    var times = 0
    val days = generateSequence(today) { it.plusDays(1) }.takeWhile { it <= end }.map { day ->
        val here = mutableListOf<Happening>()
        val due = all[day].orEmpty()
        due.filter { it.regular.income }.forEach { here += Happening(it.regular.name, it.amount, What.PAY, it.regular.varies) }
        due.filter { !it.regular.income }.forEach { here += Happening(it.regular.name, Cents(-it.amount.value), What.BILL, it.regular.varies) }
        cards.filter { maxOf(today, it.on ?: today) == day && it.owed > Cents.ZERO }.forEach { here += Happening(it.name, Cents(-it.owed.value), What.CARD) }
        val pays = if (known) due.count { it.regular.key == main?.key } else if (day in months) 1 else 0
        repeat(pays) {
            times++
            val put = savings.mapIndexed { i, s -> minOf(s.each.value, togo[i]).also { togo[i] -= it } to s }
            fun add(name: String, which: (Saving) -> Boolean) = put.filter { which(it.second) }.sumOf { it.first }.let { if (it > 0) here += Happening(name, Cents(-it), What.GOAL) }
            add("Goals") { it.goal }
            add("Bills further ahead") { it.bill }
            add("Clearing a card") { !it.goal && !it.bill }
        }
        left = left + here.map { it.amount }.total() - if (day == today) maxOf(everyday, now) else everyday
        AheadDay(day, left, floor.after(times), here)
    }.toList()
    return Ahead(days, everyday, known)
}
