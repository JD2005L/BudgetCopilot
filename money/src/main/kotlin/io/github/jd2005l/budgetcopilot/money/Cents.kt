package io.github.jd2005l.budgetcopilot.money

import java.util.Locale

/** An amount of money, in whole cents, so adding never loses any. */
@JvmInline
value class Cents(val value: Long) : Comparable<Cents> {
    operator fun plus(other: Cents) = Cents(Math.addExact(value, other.value))
    operator fun minus(other: Cents) = Cents(Math.subtractExact(value, other.value))
    operator fun unaryMinus() = Cents(Math.negateExact(value))
    override fun compareTo(other: Cents) = value.compareTo(other.value)

    /** Whole dollars, rounded down: a figure someone spends from must never be rounded up. */
    val wholeDollars: Long get() = Math.floorDiv(value, 100L)

    companion object {
        val ZERO = Cents(0)

        fun dollars(amount: Long) = Cents(Math.multiplyExact(amount, 100L))
    }
}

fun Iterable<Cents>.total(): Cents = fold(Cents.ZERO, Cents::plus)

/** "$1,480", or "-$12". Whole dollars only: screens stay easy to read. */
fun Cents.asDollars(): String {
    val dollars = wholeDollars
    val digits = String.format(Locale.CANADA, "%,d", Math.abs(dollars))
    return if (dollars < 0) "-$$digits" else "$$digits"
}

/** "$1,480.05", for a line that has to match what the bank shows. */
fun Cents.asExact(): String = (if (value < 0) "-" else "") + String.format(Locale.CANADA, "$%,d.%02d", Math.abs(value / 100), Math.abs(value % 100))
