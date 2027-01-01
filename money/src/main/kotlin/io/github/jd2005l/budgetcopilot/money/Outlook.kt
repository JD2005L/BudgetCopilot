package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS

/** The daily amount and what it is made of. */
class Outlook(
    /** The most that can be spent each day with every bill still covered. */
    val most: Cents,
    /** Days from today until [payday]. */
    private val left: Long,
    /** The next pay that is expected. Null when no regular pay is known; the amount then has to last [LASTS] days. */
    val payday: Expected?,
    /** Bills to come, soonest first. */
    val bills: List<Expected>,
    val pay: List<Expected>,
    /** Kept out of the amount now, because of [heldFor] after payday. */
    val held: Cents,
    val heldFor: Expected?,
    /** What is missing at the tightest moment, or zero. */
    val short: Cents,
    val shortBy: LocalDate?,
    /** Regular ones that have just come in as something else than expected, newest first. */
    val news: List<Regular>,
    val knownTo: LocalDate,
    /** Set aside for goals and still in chequing. It isn't part of the amount. */
    val saved: Cents = Cents.ZERO,
    /** The day the amount has to last until: the tightest payday ahead, or the end of what is looked at. */
    val through: LocalDate = knownTo,
    /** The money there would be just before each payday ahead, with nothing spent from [start]. */
    internal val points: List<Pair<LocalDate, Cents>> = emptyList(),
    internal val start: LocalDate = knownTo.plusDays(1),
    pull: Pull? = null,
    /** What bank alerts said went out since the last download, newest first. It is off the amount already. */
    val taps: List<Tap> = emptyList(),
    /** The part of it from today. */
    val spentToday: Cents = Cents.ZERO,
    val sum: Sum? = null,
) {
    /** What is left of today's amount. */
    val leftToday: Cents get() = maxOf(Cents.ZERO, perDay - spentToday)
    /** Catching up, until it is done. */
    val pull: Pull? = pull?.takeIf { it.days > 0 && most < it.usual && it.low < most }
    val perDay: Cents get() = pull?.low ?: most
    /** What is left until [payday], for the days from today, or for the days of catching up. */
    val total: Cents get() = Cents(perDay.value * minOf(left, pull?.days ?: left)) - minOf(spentToday, perDay)
    val isShort get() = short > Cents.ZERO
}

/** How [Outlook.most] comes about, to show: the first less the rest, with [pay] added, is what there is for [days] days, up to [Outlook.through]. */
class Sum(
    val chequing: Cents,
    val cards: Cents,
    val floor: Cents,
    /** For goals, bills further ahead, clearing a card and a growing floor: there already, and from the paydays until then. */
    val aside: Cents,
    val pay: Cents,
    val bills: Cents,
    /** Since the last download: from bank alerts, or the usual spending. */
    val spent: Cents,
    val days: Long,
) {
    val left get() = chequing - cards - floor - aside + pay - bills - spent
}

/** Spending less for a few days on purpose, to be back at the [usual] amount sooner. */
class Pull(val usual: Cents, val low: Cents, /** Still to go, from today. */ val days: Long, /** Behind, and since the last download: taken as kept to. */ val done: Long)

const val LASTS = 30L
/** How far ahead every bill is looked at by itself. */
const val AHEAD = 45L

/** The day it is counted on. */
internal fun Expected.moment(knownTo: LocalDate): LocalDate = when {
    day > knownTo -> day
    // It should have been here. A bill can come any day; pay is given a few more.
    regular.income -> knownTo.plusDays(3)
    else -> knownTo.plusDays(1)
}

/** Chequing accounts with a balance make a number possible. A card without one would make it too high. */
fun missingBalance(pots: List<Pot>): Pot? = pots.find { (it.kind == Kind.CHEQUING || it.kind == Kind.CARD) && it.balance == null }

/**
 * What can be spent each day so that every bill in the next weeks can be paid, with pay arriving when
 * it usually does. It is worked out from the money that is known to be there, so an estimate stops
 * counting the moment the real amount comes in.
 *
 * For every payday ahead: the money there would be just before it, shared over the days until then.
 * The smallest of those is the answer, which is how a big bill after payday is saved for now.
 *
 * What is set aside for goals isn't there to spend, and every payday sets aside more. [spend] is
 * something that isn't bought yet, paid on the day [on].
 *
 * Days since the last download are taken as spent the way the amount said, or the [usual] way where that is more. [taps],
 * from bank alerts, can also only make it more: not everything that is bought gives an alert, so few of them doesn't mean that little was spent.
 */
fun outlook(
    pots: List<Pot>, regulars: List<Regular>, cushion: Cents, today: LocalDate,
    savings: List<Saving> = emptyList(), spend: Cents = Cents.ZERO, on: LocalDate = today, pull: Pull? = null, taps: List<Tap> = emptyList(), usual: Cents = Cents.ZERO,
): Outlook? {
    val chequing = pots.filter { it.kind == Kind.CHEQUING }
    val cards = pots.filter { it.kind == Kind.CARD }
    if (chequing.isEmpty() || missingBalance(pots) != null) return null
    val knownTo = chequing.minOf { it.knownTo }
    // Spending since the last download isn't known. Counting the days from there takes it that the daily amount was kept to.
    val first = minOf(today, knownTo.plusDays(1))
    val start = first.plusDays(pull?.done ?: 0)
    val owed = cards.map { c ->
        // A card's file writes what is owed with either sign.
        val o = Cents(Math.abs(c.balance!!.value))
        maxOf(Cents.ZERO, o - (c.carried ?: Cents.ZERO))
    }.total()
    // Catching up means a lower amount on the days that have gone by.
    val kept = Cents((pull?.low?.value ?: 0) * (pull?.done ?: 0))
    // From before the last download, and not in it yet: that is gone in any case.
    val (late, since) = taps.partition { it.day < first }
    val cash = chequing.map { it.balance!! }.total() - owed - cushion - savings.map { it.held }.total() - kept - late.map { it.amount }.total()
    val before = maxOf(since.filter { it.day < today }.map { it.amount }.total(), Cents(usual.value * DAYS.between(start, today).coerceAtLeast(0)))
    val now = since.filter { it.day >= today }.map { it.amount }.total()

    val nothing = before + now == Cents.ZERO

    val end = maxOf(today, start).plusDays(AHEAD)
    val all = regulars.flatMap { r -> r.expected(end) }
    fun moment(e: Expected) = e.moment(knownTo)
    val (pay, bills) = all.sortedBy { it.day }.partition { it.regular.income }

    class Point(val day: LocalDate, val money: Cents) {
        val days = DAYS.between(start, day).coerceAtLeast(1)
        val perDay = minOf(Math.floorDiv(money.value, days), known(before, DAYS.between(today, day)), known(before + now, DAYS.between(today, day) - 1))

        /** The same once [spent] is known to be gone, for the [days] after that. */
        private fun known(spent: Cents, days: Long) = if (spent == Cents.ZERO || days < 1) Long.MAX_VALUE else Math.floorDiv((money + kept - spent).value, days)
        /** With nothing more spent than what is known. */
        val least = if (nothing) money else minOf(money, money + kept - before - now)
    }
    val main = mainPay(regulars)?.key
    fun aside(day: LocalDate): Cents {
        val paydays = if (pay.isEmpty()) 1 else pay.count { it.regular.key == main && moment(it) < day }
        return savings.map { minOf(Cents(it.each.value * paydays), it.left) }.total()
    }
    fun point(day: LocalDate) = Point(
        day,
        cash - aside(day) - (if (on < day) spend else Cents.ZERO) + pay.filter { moment(it) < day }.map { it.amount }.total() - bills.filter { moment(it) < day }.map { it.amount }.total(),
    )
    val points = if (pay.isEmpty()) listOf(point(start.plusDays(LASTS))) else (pay.map(::moment) + end).filter { it > start }.distinct().sorted().map(::point)
    val next = points.first()
    val tight = points.minBy { it.perDay }
    val perDay = Cents(maxOf(0, tight.perDay))
    val left = DAYS.between(maxOf(today, start), next.day).coerceAtLeast(1)
    val gone = if (nothing) Cents(perDay.value * next.days) else maxOf(before, Cents(perDay.value * DAYS.between(start, today).coerceAtLeast(0))) + maxOf(now, perDay) + Cents(perDay.value * (left - 1))
    val held = maxOf(Cents.ZERO, next.money - gone)
    // The same three ways as in a point, for the one that decides.
    val after = DAYS.between(today, tight.day)
    val ways = listOf(Cents.ZERO to tight.days, before - kept to after, before + now - kept to after - 1).filterIndexed { i, (_, days) -> i == 0 || (!nothing && days >= 1 && (i == 2 || before > Cents.ZERO)) }
    val (spent, days) = ways.minBy { (gone, days) -> Math.floorDiv((tight.money - gone).value, days) }
    val sum = Sum(
        chequing.map { it.balance!! }.total(), owed, cushion, savings.map { it.held }.total() + aside(tight.day),
        pay.filter { moment(it) < tight.day }.map { it.amount }.total(),
        bills.filter { moment(it) < tight.day }.map { it.amount }.total() + if (on < tight.day) spend else Cents.ZERO,
        late.map { it.amount }.total() + kept + spent, days,
    )
    val low = points.minBy { it.least }.takeIf { it.least < Cents.ZERO }
    return Outlook(
        most = perDay,
        left = left,
        payday = pay.firstOrNull(),
        bills = bills,
        pay = pay,
        held = if (tight === next) Cents.ZERO else held,
        heldFor = if (tight === next) null else bills.filter { moment(it) >= next.day && moment(it) < tight.day }.maxByOrNull { it.amount },
        short = low?.let { Cents(-it.least.value) } ?: Cents.ZERO,
        shortBy = low?.day,
        news = regulars.filter { r ->
            val g = r.lastGuess
            g != null && r.seen.last().date > r.knownTo.minusDays(10) && Math.abs(Math.abs(r.seen.last().amount.value) - g.value) >= 300
        }.sortedByDescending { it.seen.last().date },
        knownTo = knownTo,
        saved = savings.filter { it.goal }.map { it.held }.total(),
        through = tight.day,
        points = points.map { it.day to it.least },
        start = start,
        pull = pull,
        taps = taps.sortedByDescending { it.at },
        spentToday = now,
        sum = sum,
    )
}
