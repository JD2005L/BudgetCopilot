package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS

/** Seven days of spending, without bills, card payments or money moved between accounts. */
class Week(val to: LocalDate, val spent: Cents, /** The seven days before it. Null when not all of them are known. */ val before: Cents?)

/** Everything that was bought: no bills, nothing paid to a card, nothing moved between accounts or into savings. [not] are keys that aren't spending either. */
fun spending(pots: List<Pot>, regulars: List<Regular>, not: Set<String> = emptySet()): List<Entry> {
    val bills = regulars.map { it.key }.toSet() + not
    val moved = moves(pots, all = true)
    val paid = regulars.filter { it.due != null }.flatMap { it.seen }.toSet()
    return candidates(pots).flatMap { it.second.entries }.filter { (key, _) -> key[0] == '-' && key !in bills }.flatMap { it.value }
        .filter { e -> e !in paid }.filter { it !in moved && !saysTfsa(it.name) && !saysResp(it.name) && !(TO_A_CARD in it.name && WITH_A_CARD !in it.name) }
}

/** What was spent after [after], through [to]. */
fun List<Entry>.between(after: LocalDate, to: LocalDate) = Cents(-filter { it.date > after && it.date <= to }.map { it.amount }.total().value)

/** Spending is known up to this day in every account it happens in. */
fun spendingKnownTo(pots: List<Pot>): LocalDate? = pots.filter { (it.kind == Kind.CHEQUING || it.kind == Kind.CARD) && it.entries.isNotEmpty() }.minOfOrNull { it.knownTo }

private const val USUAL = 28L

/** A usual day of spending, from the last four weeks without a single dear one. With less than that known, from the two or three whole weeks there are. Null before that. */
fun usualDay(pots: List<Pot>, regulars: List<Regular>, not: Set<String> = emptySet()): Cents? {
    val to = spendingKnownTo(pots) ?: return null
    // A card with next to nothing on it is little used, rather than not known for long enough.
    val first = pots.filter { (it.kind == Kind.CHEQUING && it.entries.isNotEmpty()) || (it.kind == Kind.CARD && it.entries.size >= 5) }.maxOfOrNull { p -> p.entries.minOf { it.date } }
    val known = if (first == null) 0 else minOf(USUAL, DAYS.between(first, to) + 1) / 7
    if (known < 2) return null
    val all = spending(pots, regulars, not)
    val weeks = (0L until known).map { all.between(to.minusDays(7 * it + 7), to.minusDays(7 * it)).value }.sorted()
    // One week with something big in it isn't usual.
    val calm = weeks.dropLast(1)
    return Cents(if (known > 2 && weeks.last() > 2 * calm.max() && calm.sum() > 0) calm.sum() / (7 * calm.size) else weeks.sum() / (known * 7))
}

/** The last seven days that are known for every account that is spent from. */
fun lastWeek(pots: List<Pot>, regulars: List<Regular>, not: Set<String> = emptySet()): Week? {
    val used = pots.filter { (it.kind == Kind.CHEQUING || it.kind == Kind.CARD) && it.entries.isNotEmpty() }
    if (used.isEmpty()) return null
    val to = used.minOf { it.knownTo }
    val first = used.maxOf { p -> p.entries.minOf { it.date } }
    val all = spending(pots, regulars, not)
    fun spent(last: LocalDate) = all.between(last.minusDays(7), last)
    return Week(to, spent(to), spent(to.minusDays(7)).takeIf { first <= to.minusDays(13) })
}

private val SMALL = Cents.dollars(75)

/** Small bills that are the same each time: the kind that is easy to forget about. */
fun subscriptions(regulars: List<Regular>): List<Regular> = regulars.filter { r ->
    if (r.once) return@filter false
    val last = r.seen.takeLast(3).map { Math.abs(it.amount.value) }
    // A price that went up a little is still the same subscription.
    !r.income && last.max() <= SMALL.value && (last.max() - last.min()) * 5 <= last.max()
}.sortedByDescending { it.aYear().value }

/** What it comes to in a year at its latest price. */
fun Regular.aYear() = Cents(
    (typed?.value ?: Math.abs(seen.last().amount.value)) * rhythm.perYear,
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
