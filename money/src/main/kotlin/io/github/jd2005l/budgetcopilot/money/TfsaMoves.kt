package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS
import kotlin.math.abs

/** Money that went into a tax-free savings account, or came out with a minus, as a bank's list of transactions shows it. */
data class TfsaMove(
    /** The same each time the list is downloaded, so that nothing is counted twice. */
    val key: String,
    val day: LocalDate,
    val amount: Cents,
    val name: String,
    /** Seen from the TFSA's own list, not from the account at the other end. */
    val inside: Boolean,
    /** What others like it are called, see [keyOf]. */
    val like: String,
)

/** What there is to count, and what might be but doesn't say. */
class TfsaMoves(val sure: List<TfsaMove>, val maybe: List<TfsaMove>)

private val TFSA = Regex("\\btfsa\\b|\\btax[- ]?free sav", RegexOption.IGNORE_CASE)

/** What happens within the account and has nothing to do with room. */
private val WITHIN = Regex("interest|dividend|distribution|reinvest|\\bfees?\\b|charge|\\btax\\b(?![- ]?free)|\\bbuy\\b|\\bsell\\b|bought|\\bsold\\b|adjust", RegexOption.IGNORE_CASE)

/** Names that banks use for money going from one account to another. */
private val TRANSFER = Regex("transfer|\\btfr\\b|\\btrf\\b|\\bxfer\\b|invest|mutual fund|securities|\\bgic\\b|contribution|savings", RegexOption.IGNORE_CASE)
private val TO_PEOPLE = Regex("e-?transfer|interac", RegexOption.IGNORE_CASE)

fun saysTfsa(name: String) = TFSA in name

private val RESP = Regex("\\bresp\\b|\\breee\\b|education sav", RegexOption.IGNORE_CASE)

/** What the government puts into a plan for someone's education isn't put in by anyone. */
private val GRANT = Regex("grant|cesg|\\bbond\\b|\\bclb\\b|\\bscee\\b|government", RegexOption.IGNORE_CASE)

fun saysResp(name: String) = RESP in name

/** The kinds of accounts with rules of their own that the app keeps count for. */
enum class Fund(val label: String, val says: (String) -> Boolean) { TFSA("TFSA", ::saysTfsa), RESP("RESP", ::saysResp) }

private fun saysAny(name: String) = Fund.entries.any { it.says(name) }

/**
 * [own] are the lists of the tax-free accounts themselves and [others] those of every other account, by account. [always] are the
 * names someone has said are always for the TFSA. The same money can be in both lists: see [TfsaMove.inside]. Pending ones wait,
 * because the bank can still change them.
 */
fun tfsaMoves(own: List<List<Entry>>, others: List<List<Entry>>, always: Set<String> = emptySet(), of: Fund = Fund.TFSA): TfsaMoves {
    val seen = mutableMapOf<String, Int>()
    fun move(e: Entry, inside: Boolean): TfsaMove {
        val like = keyOf(e)
        val base = "${if (inside) "in " else ""}${e.date.toEpochDay()} ${e.amount.value} $like"
        val n = seen.merge(base, 1, Int::plus)!!
        // In its own list money going in has a plus, in the other one a minus.
        return TfsaMove("$base $n", e.date, if (inside) e.amount else Cents(-e.amount.value), e.name, inside, like)
    }
    fun List<Entry>.real() = filter { !it.pending && it.amount != Cents.ZERO }
    val within = own.map { list -> list.real().filterNot { WITHIN in it.name || (of == Fund.RESP && GRANT in it.name) }.map { move(it, true) } }.withoutPairs()
    val outside = others.map { list -> list.real().map { move(it, false) } }
    val (named, rest) = outside.map { list -> list.partition { (of.says(it.name) && WITHIN !in it.name) || it.like in always } }.let { p -> p.map { it.first } to p.map { it.second } }
    // Between two other accounts, or already seen from the TFSA's own list: nothing to ask about.
    val left = rest.withoutPairs().flatten().filter { TRANSFER in it.name && TO_PEOPLE !in it.name && !saysAny(it.name) }
    val from = within.flatten().toMutableList()
    val maybe = left.filterNot { m -> from.find { it.amount == m.amount && near(it, m) }?.let(from::remove) == true }
    return TfsaMoves((within.flatten() + named.flatten()).sortedBy { it.day }, maybe.sortedBy { it.day })
}

private fun near(a: TfsaMove, b: TfsaMove) = abs(DAYS.between(a.day, b.day)) <= 5

/** Leaves out money that went from one of these accounts to another. */
private fun List<List<TfsaMove>>.withoutPairs(): List<List<TfsaMove>> {
    val gone = mutableSetOf<String>()
    for (from in this) for (to in this) if (from !== to) for (e in from) if (e.amount > Cents.ZERO && e.key !in gone) {
        val other = to.find { it.key !in gone && it.amount.value == -e.amount.value && near(it, e) } ?: continue
        gone += e.key
        gone += other.key
    }
    return map { list -> list.filter { it.key !in gone } }
}
