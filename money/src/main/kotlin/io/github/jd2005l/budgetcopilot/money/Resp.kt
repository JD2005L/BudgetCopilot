package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate

/*
 * The rules for a registered education savings plan, for one child, as the government publishes them (read December 2026):
 * https://www.canada.ca/en/revenue-agency/services/tax/individuals/topics/registered-education-savings-plans-resps/resp-contributions.html
 * https://www.canada.ca/en/revenue-agency/services/tax/individuals/topics/registered-education-savings-plans-resps/canada-education-savings-programs-cesp/canada-education-savings-grant-cesg.html
 */

/** All that may ever go in for one child, in every plan together. Grants don't count. Going over costs 1% a month. */
val RESP_MOST = Cents.dollars(50_000)
/** The basic grant is a fifth of what goes in. */
private const val SHARE = 5
/** Room for the grant that every year adds, from the year of birth through the year the child turns 17. */
private val A_YEAR = Cents.dollars(500)
/** With room left over from earlier years, this much can come in one year. */
private val IN_ONE_YEAR = Cents.dollars(1_000)
/** The most one child can get of it. */
private val GRANT_MOST = Cents.dollars(7_200)
const val LAST_AGE = 17

class Grant(
    /** What should come for what went in this year. */
    val coming: Cents,
    /** What could still come this year on top of that. */
    val more: Cents,
    /** What would have to go in this year for all of [more]. */
    val put: Cents,
    /** The child is past the age for it. */
    val over: Boolean,
    /** What had come before this year. */
    val before: Cents,
    /** In the year someone turns 16 or 17 it only comes if enough went in before that. */
    val depends: Boolean,
)

/**
 * The basic grant for this year. [had] is what had come before January 1 of [year], null when nobody knows: then only this year's own
 * room is counted, which is on the safe side. [moves] are what went in since that day; taking out gives nothing back.
 * What families with a lower income get on top isn't in here.
 */
fun respGrant(born: Int, had: Cents?, year: Int, moves: List<Pair<LocalDate, Cents>>, today: LocalDate): Grant {
    var used = had?.value ?: 0
    var coming = 0L
    var before = used
    var cap = 0L
    for (y in year..today.year) {
        before = used
        val room = if (y > born + LAST_AGE) 0 else if (had == null) A_YEAR.value else (y - maxOf(born, 2007) + 1) * A_YEAR.value - used
        cap = maxOf(0, minOf(room, IN_ONE_YEAR.value, GRANT_MOST.value - used))
        coming = minOf(cap, moves.filter { it.first.year == y && it.first <= today && it.second > Cents.ZERO }.sumOf { it.second.value } / SHARE)
        used += coming
    }
    return Grant(Cents(coming), Cents(cap - coming), Cents((cap - coming) * SHARE), today.year > born + LAST_AGE, Cents(before), today.year in born + 16..born + LAST_AGE)
}

/** What may still go in, ever. [before] is what went in before the [moves]. */
fun respLeft(before: Cents, moves: List<Pair<LocalDate, Cents>>, today: LocalDate): Cents =
    RESP_MOST - before - moves.filter { it.first <= today && it.second > Cents.ZERO }.map { it.second }.total()
