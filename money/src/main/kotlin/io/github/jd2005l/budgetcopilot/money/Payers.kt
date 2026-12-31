package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS

/** What pay can be. It decides the words and the first guess, not the sums. */
enum class Pay(val label: String) {
    JOB("A job"),
    EI("Employment Insurance (EI)"),
    OTHER("Something else that keeps coming"),
}

/** What was said about a payer before. */
class Answered(val off: Boolean, /** The day of the answer. */ val on: LocalDate?, val ended: LocalDate?)

/** Someone who started paying in, or started again after a long break, and nobody has said yet what it is. */
class Payer(val key: String, val name: String, /** Since it started, oldest first. */ val run: List<Entry>, val rhythm: Rhythm?, val pay: Pay, /** It paid before, and stopped. */ val back: Boolean)

/** Longer than this without a deposit, and what comes next is a new start. */
private const val BREAK = 60L
/** This much has to be known from before the first deposit, or it may only look new because the history starts there. */
private const val BEFORE = 35L
/** After pay has ended, a last amount can still come. */
private const val LAST_PAY = 30L
private const val CURRENT = 45L
private val AT_LEAST = Cents.dollars(150)

private val CASUAL = Regex("transfer|virement|refund|rebate|reversal|return|cheque|check|atm|abm|cash|interest|mobile deposit|branch|tax|gst|hst|credit memo|loan", RegexOption.IGNORE_CASE)
private val PAYROLL = Regex("\\b(pay|payroll|paye|paie|salary|salaire|wages?)\\b", RegexOption.IGNORE_CASE)
private val INSURANCE = Regex("\\b(ei|ae)\\b|employment ins|assurance.?emploi", RegexOption.IGNORE_CASE)
private val BENEFIT = Regex("benefit|allowance|pension|\\b(cpp|oas|ccb|rrq|trillium)\\b", RegexOption.IGNORE_CASE)

/** Only the answer that is picked at first. */
fun payOf(name: String): Pay = when {
    INSURANCE in name -> Pay.EI
    BENEFIT in name -> Pay.OTHER
    Regex("canada", RegexOption.IGNORE_CASE) in name && PAYROLL !in name -> Pay.EI
    else -> Pay.JOB
}

/** The deposits since the last long break. */
private fun List<Entry>.lastRun(): List<Entry> {
    val at = indices.lastOrNull { it > 0 && DAYS.between(this[it - 1].date, this[it].date) > BREAK } ?: 0
    return drop(at)
}

/**
 * Payers to ask about, the one that started first at the front. It looks at everything that is known, so
 * a change from months ago is found as well. [counted] is the pay that is in the number now.
 */
fun newPayers(pots: List<Pot>, counted: List<Regular>, said: Map<String, Answered>): List<Payer> {
    val usual = mainPay(counted)?.estimate
    return candidates(pots).filter { it.first.kind == Kind.CHEQUING }.flatMap { (pot, byKey) ->
        val start = pot.entries.minOfOrNull { it.date } ?: return@flatMap emptyList()
        byKey.filterKeys { it[0] == '+' }.mapNotNull { (key, list) ->
            val s = said[key]
            if (s?.off == true) return@mapNotNull null
            val all = list.sortedBy { it.date }
            val run = if (s?.ended != null) all.filter { it.date > s.ended.plusDays(LAST_PAY) } else all.lastRun()
            val first = run.firstOrNull()?.date ?: return@mapNotNull null
            if (s?.ended == null && s?.on != null && first <= s.on) return@mapNotNull null
            if (first < start.plusDays(BEFORE) || run.last().date < pot.knownTo.minusDays(CURRENT)) return@mapNotNull null
            val name = run.last().name
            val amount = run.maxOf { it.amount }
            val rhythm = rhythmOf(run, income = true)
            val named = run.last().from != null || PAYROLL in name || INSURANCE in name
            val looks = when {
                named -> true
                CASUAL in name -> rhythm != null && run.size > 2
                else -> rhythm != null || amount >= maxOf(AT_LEAST, Cents((usual?.value ?: 0) / 2))
            }
            if (looks) Payer(key, name, run, rhythm, payOf(name), all.size > run.size || s?.ended != null) else null
        }
    }.sortedBy { it.run.first().date }
}

/** It should have come by now, with some days to spare. */
fun Regular.missed(): Boolean = knownTo >= seen.last().date.plusDays(rhythm.days + rhythm.slack + 5L)
