package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS

/** One way to make up for having spent more: [perDay] until [until], and [then] after that. */
class Way(val perDay: Cents, val until: LocalDate, val then: Cents)

/** Spread out as far as the bills allow, or done with in a few days. [faster] is null when it wouldn't be faster, or would leave next to nothing. */
class Ways(val gently: Way, val faster: Way?)

private const val LONGEST = 21L
private val LEAST = Cents.dollars(5)

/** The daily amount [days] from today if [rate] is spent until then, or null if the money wouldn't last that long. */
internal fun Outlook.after(rate: Cents, days: Long, today: LocalDate): Cents? {
    val now = maxOf(today, start)
    val gone = most.value * DAYS.between(start, now)
    val from = now.plusDays(days)
    if (points.any { (day, money) -> day <= from && money.value - gone - rate.value * maxOf(0, DAYS.between(now, day)) < 0 }) return null
    return points.filter { it.first > from }.minOfOrNull { (day, money) -> Math.floorDiv(money.value - gone - rate.value * days, DAYS.between(from, day)) }?.let(::Cents)
}

/** Both ways back to [usual], with every bill still paid. */
fun ways(o: Outlook, usual: Cents, today: LocalDate): Ways {
    val now = maxOf(today, o.start)
    val far = DAYS.between(now, o.through).coerceAtLeast(1)
    val low = Cents(minOf(usual.value / 2, o.most.value * 3 / 4) / 100 * 100)
    val days = if (low < LEAST) null else (1L..minOf(LONGEST, far - 1)).firstOrNull { d -> (o.after(low, d, today) ?: Cents.ZERO) >= usual }
    return Ways(Way(o.most, now.plusDays(far), o.after(o.most, far, today) ?: o.most), days?.let { Way(low, now.plusDays(it), usual) })
}

/** What is left at the tightest moment ahead when [each] is spent every day, in tens. Every bill and everything set aside is paid from the rest. */
fun Outlook.spare(each: Cents, today: LocalDate): Cents {
    return Cents(maxOf(0, room(each, today).value) / 10_00 * 10_00)
}

/** The same to the cent. Below zero, that much is missing. */
fun Outlook.room(each: Cents, today: LocalDate): Cents {
    val now = maxOf(today, start)
    val gone = most.value * DAYS.between(start, now)
    return Cents(points.filter { it.first > now }.minOfOrNull { (day, money) -> money.value - gone - each.value * DAYS.between(now, day) } ?: 0)
}
