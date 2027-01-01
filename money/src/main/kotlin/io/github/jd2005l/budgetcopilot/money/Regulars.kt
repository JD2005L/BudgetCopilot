package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

/** How often something comes back. */
enum class Rhythm(val label: String, val days: Int, internal val slack: Int, val perYear: Int, /** For the ones that go by the month. */ internal val months: Long = 0) {
    WEEKLY("Every week", 7, 2, 52),
    TWO_WEEKS("Every two weeks", 14, 2, 26),
    TWICE_A_MONTH("Twice a month", 15, 4, 24),
    MONTHLY("Every month", 30, 6, 12, 1),
    TWO_MONTHS("Every two months", 61, 8, 6, 2),
    THREE_MONTHS("Every three months", 91, 10, 4, 3),
    SIX_MONTHS("Every six months", 182, 15, 2, 6),
    YEARLY("Once a year", 365, 20, 1, 12);

    /** Too far apart for one payday to cover: money for it is set aside bit by bit. */
    val seldom get() = days > 45

    companion object {
        /** What pay can be. Something that comes less often is a nice surprise, not pay to count on. */
        val OF_PAY = entries.filter { !it.seldom }
    }
}

/** An account the way the sums need it. */
class Pot(
    val entries: List<Entry>,
    /** Null when nobody knows yet. */
    val balance: Cents?,
    /** Everything up to this day is known. */
    val knownTo: LocalDate,
    val kind: Kind = Kind.CHEQUING,
    /** For a card that isn't paid off each month: what was already owed. Only what goes above it counts. Null: all of it does. */
    val carried: Cents? = null,
    /** For a card with something [carried]: money is set aside to clear it, so a payment to it isn't a bill as well. */
    val planned: Boolean = false,
) {
    internal val settled get() = carried == null || planned
}

/** Pay or a bill that comes back, and what is expected of it next time. Amounts are without a sign. */
data class Regular(
    val key: String,
    val name: String,
    val income: Boolean,
    val rhythm: Rhythm,
    /** Every time it has come in, oldest first. */
    val seen: List<Entry>,
    val knownTo: LocalDate,
    /** It started with the first of [seen]. */
    val fresh: Boolean = false,
    /** The ones up to this day that never came won't come any more: someone said so. */
    val skipped: LocalDate? = null,
    /** Typed in by someone: the amount, and the first day it isn't paid for yet. */
    val typed: Cents? = null,
    val due: LocalDate? = null,
    /** It comes one time only. */
    val once: Boolean = false,
) {
    /** The first pay of a new job is often for a few days only, which says nothing about the next one. */
    private val typical = seen.map { it.amount.size() }.let { a -> if (fresh && a.size > 1 && a[0].value * 10 < a.drop(1).minOf { it.value } * 6) a.drop(1) else a }

    val estimate: Cents = typed ?: guess(typical, income)

    /** False for a bill that has been the same every time. */
    val varies: Boolean = typed == null && typical.takeLast(LOOK_BACK).distinct().size > 1

    /** What was expected of the last one before it came. Null when there was nothing to go on. */
    val lastGuess: Cents? = if (typed != null || typical.size < 2) null else guess(typical.dropLast(1), income)
}

/** One that hasn't come in yet. */
data class Expected(val regular: Regular, val day: LocalDate) {
    val amount get() = regular.estimate
}

/** What someone has said about one: not regular after all, or how often it really comes. */
class Choice(val off: Boolean = false, val rhythm: Rhythm? = null, /** Only what came from this day on counts: it is new, or started again. */ val since: LocalDate? = null,
    /** See [Regular.skipped]. */ val skipped: LocalDate? = null, /** Someone looked at it and said it is right. */ val sure: Boolean = false)

private const val LOOK_BACK = 6
private const val GRACE = 5L
/** A bill someone said is right isn't let go before they had every chance to say what became of it. */
private const val SURE = 100L
private const val LEAST_PAY = 5_000L

private fun Cents.size() = Cents(abs(value))

/** The same payer or shop reads the same each time once dates and reference numbers are gone. */
fun keyOf(e: Entry): String = e.from ?: bankKeyOf(e)

/** The same, going by the bank's words only: this is the payee. */
fun bankKeyOf(e: Entry): String = (if (e.amount > Cents.ZERO) "+" else "-") + PAYEE[e.name]

private val PAYEE = ByName { lettersOf(withoutReferences(it)) }

/** The name without what is another one each time, such as "A7F3K2". */
fun withoutReferences(name: String): String = name.replace(WORD) { if (reference(it.value)) " " else it.value }.takeIf { it.any(Char::isLetter) } ?: name

/** What [bankKeyOf] gave until 0.19.0. What was said under it is moved over. */
fun olderKeyOf(e: Entry): String = (if (e.amount > Cents.ZERO) "+" else "-") + lettersOf(e.name)

private val OTHERS = Regex("[^\\p{L}]+")
private fun lettersOf(name: String) = name.lowercase().replace(OTHERS, " ").trim()

private val WORD = Regex("[\\p{L}\\p{N}]+")

/** "A7F3K2" is another one each time, while "SHOP1234" still says who it is. */
private fun reference(word: String) = word.count(Char::isDigit) > 1 && word.any(Char::isLetter) && word.split(Regex("\\P{L}+")).maxOf { it.length } <= 3

/**
 * Pay is guessed low and a bill high, from the last few, so that a surprise is more often a good one.
 * Whole dollars: a guess shouldn't look exact.
 */
internal fun guess(amounts: List<Cents>, income: Boolean): Cents {
    val a = amounts.takeLast(LOOK_BACK).map { it.value }.sorted()
    return if (income) Cents(a[(a.size - 1) / 4] / 100 * 100)
    else Cents((a[ceil((a.size - 1) * 0.75).toInt()] + 99) / 100 * 100)
}

/** Money moved between someone's own accounts, or paid to a card whose whole balance is counted already. With [all], also into savings or to a loan. */
fun moves(pots: List<Pot>, all: Boolean = false): Set<Entry> = MOVES.of(*pots.flatMap { listOf(it.entries, it.kind, it.settled) }.toTypedArray(), all) { findMoves(pots, all) }

private val MOVES = Remembered<Set<Entry>>(8)

private fun findMoves(pots: List<Pot>, all: Boolean): Set<Entry> {
    val out = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Entry, Boolean>())
    val arrived = pots.flatMap { to -> to.entries.filter { it.amount > Cents.ZERO }.map { to to it } }.groupBy { it.second.amount.value }
    val used = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Entry, Boolean>())
    // Amounts repeat, so the nearest days find each other first, and nothing is half of two transfers.
    pots.flatMap { from -> from.entries.filter { it.amount < Cents.ZERO }.flatMap { e ->
        arrived[-e.amount.value].orEmpty().filter { (to, other) -> to !== from && abs(DAYS.between(other.date, e.date)) <= 5 }.map { (to, other) -> Triple(e, to, other) }
    } }.sortedBy { (e, _, other) -> abs(DAYS.between(other.date, e.date)) }.forEach { (e, to, other) ->
        if (e in used || other in used) return@forEach
        used += e
        used += other
        out += other
        if (all || to.kind == Kind.CHEQUING || (to.kind == Kind.CARD && to.settled)) out += e
    }
    return out
}

internal val TO_A_CARD = Regex("visa|mastercard|master card|credit card", RegexOption.IGNORE_CASE)
internal val WITH_A_CARD = Regex("debit|purchase|point of sale", RegexOption.IGNORE_CASE)

internal val PAYS_CARD = ByName { TO_A_CARD in it && WITH_A_CARD !in it }

/**
 * What could be pay or a bill, by its key, for each account. Only chequing and cards: that is where
 * they are paid from. A payment to a card isn't one while everything on that card is counted.
 */
fun candidates(pots: List<Pot>): List<Pair<Pot, Map<String, List<Entry>>>> = pots.filter { it.kind == Kind.CHEQUING || it.kind == Kind.CARD }.zip(
    CANDIDATES.of(*pots.flatMap { listOf(it.entries, it.kind, it.settled) }.toTypedArray()) { findCandidates(pots) },
)

private val CANDIDATES = Remembered<List<Map<String, List<Entry>>>>(8)

private fun findCandidates(pots: List<Pot>): List<Map<String, List<Entry>>> {
    val moved = moves(pots)
    val cardsCounted = pots.any { it.kind == Kind.CARD && it.settled }
    return pots.filter { it.kind == Kind.CHEQUING || it.kind == Kind.CARD }.map { pot ->
        pot.entries
            .filter { it !in moved && it.amount != Cents.ZERO }
            .filter { it.amount < Cents.ZERO || pot.kind == Kind.CHEQUING }
            .filterNot { cardsCounted && pot.kind == Kind.CHEQUING && it.amount < Cents.ZERO && PAYS_CARD[it.name] }
            .groupBy(::keyOf)
    }
}

/** Pay and bills that come back, found from what has happened. */
fun regulars(pots: List<Pot>, choices: Map<String, Choice> = emptyMap()): List<Regular> =
    candidates(pots).flatMap { (pot, byKey) ->
        byKey.mapNotNull { (key, list) ->
                val choice = choices[key]
                val seen = list.filter { choice?.since == null || it.date >= choice.since }.groupBy { it.date }.map { (_, same) -> same.first().copy(amount = same.map { it.amount }.total()) }.sortedBy { it.date }
                val income = key[0] == '+'
                val rhythm = choice?.rhythm ?: rhythmOf(seen, income) ?: return@mapNotNull null
                if (seen.isEmpty()) return@mapNotNull null
                Regular(key, seen.last().name, income, rhythm, seen, pot.knownTo, fresh = choice?.since != null, skipped = choice?.skipped)
                    // One that stopped coming is let go, later if someone said themselves how often it comes.
                .takeIf { choice?.off != true && pot.knownTo <= seen.last().date.plusDays(maxOf(rhythm.days * 2L + GRACE, if (income) 0L else if (choice?.sure == true) SURE else if (choice?.rhythm != null) 75L else 0L)) }
            }
    }.sortedBy { it.next() }

/** The rhythm the dates keep, or null if they keep none or the amounts are too far apart to be a bill. */
internal fun rhythmOf(seen: List<Entry>, income: Boolean): Rhythm? {
    if (seen.size < 2) return null
    val gaps = seen.zipWithNext { a, b -> DAYS.between(a.date, b.date).toInt() }.takeLast(8)
    val sizes = seen.takeLast(LOOK_BACK).map { it.amount.size().value }.sorted()
    val middle = sizes[sizes.size / 2]
    val spread = (sizes.last() - sizes.first()).toDouble() / middle
    if (income && middle < LEAST_PAY) return null
    // One that didn't come leaves a gap twice as long, which still keeps the rhythm.
    fun keeps(r: Rhythm) = gaps.count { g -> abs(g - r.days) <= r.slack || (gaps.size > 2 && abs(g - 2 * r.days) <= r.slack) } >= gaps.size * 0.75
    val typical = gaps.sorted()[gaps.size / 2]
    val rhythm = when {
        typical <= 9 -> Rhythm.WEEKLY
        // Every two weeks keeps to a weekday; twice a month doesn't.
        typical <= 19 -> if (gaps.all { it % 7 == 0 } || seen.map { it.date.dayOfWeek }.groupingBy { it }.eachCount().values.max() > seen.size * 0.7) Rhythm.TWO_WEEKS else Rhythm.TWICE_A_MONTH
        typical <= 45 -> Rhythm.MONTHLY
        typical <= 75 -> Rhythm.TWO_MONTHS
        typical <= 136 -> Rhythm.THREE_MONTHS
        typical <= 270 -> Rhythm.SIX_MONTHS
        else -> Rhythm.YEARLY
    }
    if (!keeps(rhythm)) return null
    if (income) return rhythm.takeIf { !it.seldom }
    // Two visits to the same shop, months apart, say nothing. Two payments to an insurer do.
    if (rhythm.seldom && seen.size == 2 && seen.none { BY_BILL in it.name }) return null
    val most = when {
        seen.size == 2 -> 0.15
        rhythm.days >= 30 -> 0.8
        else -> 0.3
    }
    // Two of a kind a week apart is a habit, not a bill.
    return rhythm.takeIf { spread <= most && (seen.size > 2 || rhythm.days >= 30) }
}

private val BY_BILL = Regex("insur|assur|hydro|energy|electric|utilit|water|\\btax|taxes|pre-?auth|\\bpad\\b|bill pay|mutual|membership|licen[cs]e|regist|condo|strata", RegexOption.IGNORE_CASE)

private fun LocalDate.on(day: Int) = withDayOfMonth(minOf(day, lengthOfMonth()))

/** The day of the month these keep to, 31 for the last one. The end of a short month could mean either, so the others say which, or else [unsure]. */
private fun usualDay(dates: List<LocalDate>, unsure: Int): Int =
    dates.filter { it.dayOfMonth < it.lengthOfMonth() || it.lengthOfMonth() == 31 }.map { it.dayOfMonth }.sorted().let { it.getOrNull(it.size / 2) ?: unsure }

/** Every day it could come after the last time, without end. */
fun Regular.days(): Sequence<LocalDate> {
    if (due != null) return when {
        once -> sequenceOf(due)
        rhythm.months > 0 -> generateSequence(0L) { it + 1 }.map { due.plusMonths(it * rhythm.months) }
        rhythm == Rhythm.TWICE_A_MONTH -> generateSequence(0L) { it + 1 }.flatMap { sequenceOf(due.plusMonths(it), due.plusMonths(it).plusDays(15)) }
        else -> generateSequence(0L) { it + 1 }.map { due.plusDays(it * rhythm.days) }
    }
    val last = seen.last().date
    return when (rhythm) {
        Rhythm.WEEKLY, Rhythm.TWO_WEEKS -> {
            // Moved for a holiday, it goes back to its usual weekday.
            val (weekday, times) = seen.takeLast(LOOK_BACK).groupingBy { it.date.dayOfWeek }.eachCount().maxBy { it.value }
            val from = if (times * 2 > minOf(seen.size, LOOK_BACK)) (-3L..3L).map(last::plusDays).first { it.dayOfWeek == weekday } else last
            generateSequence(1L) { it + 1 }.map { from.plusDays(it * rhythm.days) }
        }
        Rhythm.TWICE_A_MONTH -> {
            val before = seen.dropLast(1).lastOrNull()?.date?.takeIf { DAYS.between(it, last) in 9..21 } ?: last.minusDays(15)
            // Each of the two days of the month on its own: every second one going back.
            fun every(first: LocalDate) = seen.map { it.date }.filter { d -> DAYS.between(d, first).let { it >= 0 && (it + 5) % 30.44 <= 10 } }.ifEmpty { listOf(first) }
            val days = listOf(every(before), every(last)).map { usualDay(it.takeLast(4), 31) }
            generateSequence(last.withDayOfMonth(1)) { it.plusMonths(1) }.flatMap { m -> days.map(m::on).sorted() }.filter { it > last.plusDays(7) }
        }
        else -> {
            // One that came a few days early or late goes back to its usual day.
            val usual = usualDay(seen.takeLast(3).map { it.date }, last.dayOfMonth)
            fun on(month: LocalDate) = month.on(usual)
            val aim = last.plusMonths(rhythm.months)
            val first = listOf(aim.minusMonths(1), aim, aim.plusMonths(1)).map { on(it.withDayOfMonth(1)) }.filter { it > last }.minBy { abs(DAYS.between(it, aim)) }
            generateSequence(0L) { it + 1 }.map { on(first.withDayOfMonth(1).plusMonths(it * rhythm.months)) }
        }
    }
}

/**
 * The ones still to come, through [until]. Pay that is a few days late is still waited for; after that it is let go. A bill that
 * didn't show up may still have to be paid, so the last of those stays, until it comes or someone says it won't.
 */
fun Regular.expected(until: LocalDate): List<Expected> {
    val late = overdue()
    return days().dropWhile { it.plusDays(GRACE) <= knownTo && it != late }.takeWhile { it <= until }.map { Expected(this, it) }.toList()
}

/** The day of a bill that should have been here by now, and that nobody has said anything about. */
fun Regular.overdue(): LocalDate? = if (income) null else days().takeWhile { it.plusDays(GRACE) <= knownTo }.lastOrNull { skipped == null || it > skipped }

fun Regular.next(): LocalDate = days().firstOrNull { it.plusDays(GRACE) > knownTo } ?: due!!

/** Whole dollars, for a sentence that starts with "about". */
fun Cents.nearestDollars(): String = Cents((value / 100.0).roundToLong() * 100).asDollars()
