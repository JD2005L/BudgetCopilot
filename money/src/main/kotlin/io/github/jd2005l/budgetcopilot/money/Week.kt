package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate

/** Seven days of spending, without bills, card payments or money moved between accounts. */
class Week(val to: LocalDate, val spent: Cents, /** The seven days before it. Null when not all of them are known. */ val before: Cents?)

/** The last seven days that are known for every account that is spent from. */
fun lastWeek(pots: List<Pot>, regulars: List<Regular>): Week? {
    val used = pots.filter { (it.kind == Kind.CHEQUING || it.kind == Kind.CARD) && it.entries.isNotEmpty() }
    if (used.isEmpty()) return null
    val to = used.minOf { it.knownTo }
    val first = used.maxOf { p -> p.entries.minOf { it.date } }
    val bills = regulars.map { it.key }.toSet()
    val all = candidates(pots).flatMap { it.second.entries }.filter { (key, _) -> key[0] == '-' && key !in bills }.flatMap { it.value }
    fun spent(last: LocalDate) = Cents(-all.filter { it.date > last.minusDays(7) && it.date <= last }.map { it.amount }.total().value)
    return Week(to, spent(to), spent(to.minusDays(7)).takeIf { first <= to.minusDays(13) })
}

private val SMALL = Cents.dollars(75)

/** Small bills that are the same each time: the kind that is easy to forget about. */
fun subscriptions(regulars: List<Regular>): List<Regular> = regulars.filter { r ->
    val last = r.seen.takeLast(3).map { Math.abs(it.amount.value) }
    // A price that went up a little is still the same subscription.
    !r.income && last.max() <= SMALL.value && (last.max() - last.min()) * 5 <= last.max()
}.sortedByDescending { it.aYear().value }

/** What it comes to in a year at its latest price. */
fun Regular.aYear() = Cents(
    Math.abs(seen.last().amount.value) * when (rhythm) {
        Rhythm.WEEKLY -> 52
        Rhythm.TWO_WEEKS -> 26
        Rhythm.TWICE_A_MONTH -> 24
        Rhythm.MONTHLY -> 12
    },
)

/** When a card has to be paid next, and whether something has been paid toward it. */
class Due(val on: LocalDate, val paid: LocalDate?)

/** Money onto a card can also be a refund, which pays nothing. When it isn't clear, one reminder too many is better than none. */
private val PAYMENT = Regex("payment|pymt|pmt|paiement|thank you|merci", RegexOption.IGNORE_CASE)

/** [day] of the month, or the last day of a shorter one. A statement comes about three weeks before it. */
fun cardDue(day: Int, entries: List<Entry>, moved: Set<Entry>, today: LocalDate): Due {
    fun on(month: LocalDate) = month.withDayOfMonth(minOf(day, month.lengthOfMonth()))
    val on = on(today).takeIf { it >= today } ?: on(today.withDayOfMonth(1).plusMonths(1))
    return Due(on, entries.filter { it.amount > Cents.ZERO && (it in moved || PAYMENT in it.name) && it.date > on.minusDays(24) && it.date <= on }.maxOfOrNull { it.date })
}
