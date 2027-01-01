package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS

/** Money a bank alert said went out. Until a download shows the same thing, it isn't confirmed. */
class Tap(val day: LocalDate, val amount: Cents, val where: String?, /** When the alert came, which tells two of them apart. */ val at: Long = 0)

private val WENT_OUT = Regex("\\b(purchase|purchased|used|bought|spent|withdrawal|withdrawn|withdrew|charged|transaction|sent|paid|debit|debited|payment\\b.*\\b(?:made|sent))\\b", RegexOption.IGNORE_CASE)
/** Words that make it something else, in the same sentence as the amount. */
private val OTHERWISE = Regex("\\b(deposit|deposited|received|credited|refund|refunded|below|above|balance|due|statement|limit|minimum|reminder|requested|request|reversed|overdraft|offer|earn|earned|points|available|reward|rewards)\\b", RegexOption.IGNORE_CASE)
/** Words that undo it, wherever they are. */
private val UNDONE = Regex("declined|refused|unsuccessful|not completed|cancelled|canceled|\\brefund|did not go through|couldn.t be", RegexOption.IGNORE_CASE)
private val PAID_A_CARD = Regex("payment.*\\b(visa|mastercard|amex|american express|credit card)\\b|\\b(visa|mastercard|credit card)\\b.*payment", RegexOption.IGNORE_CASE)
private val BOUGHT = Regex("\\b(purchase|purchased|used|bought|withdrawal)\\b", RegexOption.IGNORE_CASE)

/**
 * Whether an alert is about money that went out. The bank doesn't publish how it words them, so one that isn't
 * clear says no, and someone can still say yes. A payment to a card says no as well: what was bought with it counted already.
 */
fun wentOut(text: String): Boolean {
    val s = text.split(Regex("(?<=[.!?])\\s+|[,;]\\s+|\\n")).find { '$' in it } ?: return false
    if (UNDONE in text || OTHERWISE in s) return false
    if (PAID_A_CARD in s && BOUGHT !in s) return false
    return WENT_OUT in text
}

private fun words(s: String) = Regex("[\\p{L}]{3,}").findAll(s.lowercase()).map { it.value }.toSet() - setOf("the", "and", "inc", "ltd", "payment", "purchase", "bill", "preauth", "pmt", "visa", "debit", "interac")
internal fun alike(a: String?, b: String) = a != null && words(a).any { it in words(b) }

/** A tip or another currency makes the final amount differ from the one in the alert. */
internal fun near(said: Long, real: Long) = real * 10 >= said * 7 && real * 10 <= said * 15

/** By now a download would have shown it. */
private const val SHOWN_BY = 4L
private const val AT_MOST = 35L

/** The ones no download has shown yet. [taps] has to hold the older ones too: each transaction can only confirm one. */
fun unconfirmed(taps: List<Tap>, pots: List<Pot>, today: LocalDate): List<Tap> {
    val used = pots.filter { (it.kind == Kind.CHEQUING || it.kind == Kind.CARD) && it.entries.isNotEmpty() }
    val first = taps.minOfOrNull { it.day } ?: return emptyList()
    val free = used.flatMap { it.entries }.filter { it.amount < Cents.ZERO && it.date >= first.minusDays(1) }.sortedBy { it.date }.toMutableList()
    val known = used.minOfOrNull { it.knownTo }
    fun take(t: Tap, same: (Entry) -> Boolean): Boolean {
        val e = free.find { DAYS.between(t.day, it.date) in -1..7 && same(it) } ?: return false
        // Two with the same amount are equal as data, and still two.
        free.removeAt(free.indexOfFirst { it === e })
        return true
    }
    return taps.sortedBy { it.at }
        .filterNot { t -> take(t) { -it.amount.value == t.amount.value } }
        .filterNot { t -> take(t) { alike(t.where, it.name) && near(t.amount.value, -it.amount.value) } }
        .filter { t -> t.day >= today.minusDays(AT_MOST) && (known == null || known < t.day.plusDays(SHOWN_BY)) }
}

/** Without bills: money for those is set aside already, and stays so until a download shows them. */
fun notBills(taps: List<Tap>, regulars: List<Regular>, today: LocalDate): List<Tap> {
    val open = regulars.filter { !it.income }.flatMap { it.expected(today.plusDays(10)) }.toMutableList()
    return taps.filterNot { t ->
        val e = open.find { DAYS.between(it.day, t.day) in -10..40 && (it.amount == t.amount || (alike(t.where, it.regular.name) || alike(t.where, it.regular.seen.last().name)) && near(t.amount.value, it.amount.value)) }
        e != null && open.remove(e)
    }
}

/**
 * Payments to cards that left chequing and haven't reached the card's own list, by the place of the card in [pots].
 * It could be for a card nobody added here, so it has to be all that is owed, or go by a name that paid this card before.
 */
fun paymentsOnTheWay(pots: List<Pot>): Map<Int, List<Entry>> {
    val cards = pots.withIndex().filter { it.value.kind == Kind.CARD && (it.value.balance ?: Cents.ZERO) != Cents.ZERO }
    if (cards.isEmpty()) return emptyMap()
    val moved = moves(pots, all = true)
    val paid = pots.filter { it.kind == Kind.CHEQUING }.flatMap { it.entries }
    fun paidBefore(card: Pot, e: Entry) = card.entries.any { c ->
        c.amount > Cents.ZERO && c in moved && paid.any { it in moved && it.amount.value == -c.amount.value && Math.abs(DAYS.between(it.date, c.date)) <= 5 && bankKeyOf(it) == bankKeyOf(e) }
    }
    val owed = cards.associate { it.index to Math.abs(it.value.balance!!.value) }.toMutableMap()
    val out = mutableMapOf<Int, List<Entry>>()
    paid.filter { it.amount < Cents.ZERO && it !in moved && TO_A_CARD in it.name && WITH_A_CARD !in it.name }.sortedBy { it.date }
        .forEach { e ->
            val a = -e.amount.value
            // A card that is known for some days after the payment has it in what is owed.
            val could = cards.filter { e.date > it.value.knownTo.minusDays(SHOWN_BY) && owed[it.index]!! > 0 }
            val c = could.find { owed[it.index] == a } ?: could.filter { paidBefore(it.value, e) }.maxByOrNull { owed[it.index]!! } ?: return@forEach
            owed[c.index] = maxOf(0, owed[c.index]!! - a)
            out[c.index] = out[c.index].orEmpty() + e
        }
    return out
}
