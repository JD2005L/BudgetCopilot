package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate

/**
 * Transactions as they are told to someone's AI for a double-check: a number in place of every name. Only the words
 * below can ever come along, so a name that nobody thought of can't slip through.
 */
class Nameless(val text: String, /** N1 is the first. The same payer or shop has the same number. */ val keys: List<String>, /** T1 is the first. */ val rows: List<Entry>)

/** Companies that are the same for everyone. None of them could also be somebody's name as the bank writes it. */
private val KNOWN = listOf(
    "Netflix", "Spotify", "Disney Plus", "Crave", "Prime Video", "Apple.com", "Google", "YouTube", "Microsoft", "Amazon", "Audible", "Adobe", "OpenAI", "Dropbox", "PlayStation", "Nintendo", "Xbox", "Steam",
    "Telus", "Koodo", "Fido", "Rogers Wireless", "Rogers Cable", "Bell Canada", "Bell Mobility", "Shaw Cable", "Public Mobile", "Freedom Mobile", "Virgin Plus", "Videotron", "SaskTel",
    "Enmax", "Epcor", "Atco", "Direct Energy", "BC Hydro", "Hydro One", "Hydro Quebec", "FortisBC", "Enbridge", "SaskPower", "Manitoba Hydro",
    "Intact", "Aviva", "Desjardins", "Sun Life", "Manulife", "Canada Life", "TD Insurance", "Belairdirect", "ICBC",
    "Walmart", "Costco", "Superstore", "No Frills", "Safeway", "Sobeys", "Save On Foods", "FreshCo", "Loblaws", "Shoppers Drug Mart", "London Drugs", "Dollarama", "Canadian Tire", "Home Depot", "Ikea", "Best Buy", "Winners", "Staples",
    "Petro-Canada", "Esso", "Husky", "Co-op", "Uber", "Lyft", "SkipTheDishes", "DoorDash", "Instacart",
    "Tim Hortons", "Starbucks", "McDonald's", "Subway", "Dairy Queen", "Pizza Hut", "GoodLife", "Anytime Fitness", "Planet Fitness",
)

/** Kinds of things, in the words a bank or a shop puts in. */
internal val KINDS = listOf(
    "insurance", "mortgage", "loan", "rent", "condo", "hydro", "electric", "energy", "water", "utilities", "internet", "mobile", "wireless", "subscription", "membership", "fitness", "gym",
    "parking", "transit", "gas", "grocery", "groceries", "market", "restaurant", "cafe", "coffee", "pizza", "liquor", "hardware", "fee", "interest", "tax",
)

/** Sent by one person to another, or written by hand: whatever else is in there could be somebody's name. */
internal val BETWEEN_PEOPLE = Regex("transfer|\\betfr\\b|\\be-?tfr\\b|\\btfr\\b|interac|\\bsend\\b|\\bsent\\b|\\bto\\b|\\bfrom\\b|paypal|\\bwise\\b|remit", RegexOption.IGNORE_CASE)

internal fun plain(s: String) = " " + s.lowercase().replace("'", "").replace(Regex("[^\\p{L}]+"), " ").trim() + " "
internal val COMPANIES = KNOWN.map { plain(it) to it }

/** What is said about one: never the bank's own words. */
internal fun kindOf(e: Entry): String {
    if (e.amount > Cents.ZERO) return "money in"
    if (Regex("cheque|\\bchq\\b", RegexOption.IGNORE_CASE) in e.name) return "cheque"
    if (BETWEEN_PEOPLE in e.name) return "transfer"
    if (Regex("\\b[AB]TM\\b|\\bABM\\b|withdrawal", RegexOption.IGNORE_CASE) in e.name) return "cash"
    val name = plain(e.name)
    COMPANIES.find { it.first in name }?.let { return it.second }
    return (listOf("shop") + KINDS.filter { " $it " in name }.take(2)).joinToString(" ")
}

private const val DAYS = 120L
private const val MOST = 500

/** Everything pay and bills are found in, and what the app counts now. No balances, and nothing anyone typed. */
fun nameless(pots: List<Pot>, counted: List<Regular>, today: LocalDate): Nameless {
    val number = mutableMapOf<Kind, Int>()
    val rows = candidates(pots).flatMap { (pot, byKey) ->
        val n = number.merge(pot.kind, 1, Int::plus)
        byKey.values.flatten().map { "${pot.kind.label} $n" to it }
    }.filter { it.second.date >= today.minusDays(DAYS) }.sortedByDescending { it.second.date }.take(MOST)
    val keys = rows.map { keyOf(it.second) }.distinct()
    val at = keys.withIndex().associate { (i, k) -> k to "N${i + 1}" }
    return Nameless(
        buildString {
            appendLine("Today is $today.")
            appendLine("The app counts these as regular:")
            counted.filter { it.key in at }.forEach { appendLine("${at[it.key]} ${if (it.income) "pay" else "bill"}, ${it.rhythm.label.lowercase()}, about ${it.estimate.asExact()}") }
            appendLine("Every transaction, newest first: row, date, account, amount, who, what.")
            rows.forEachIndexed { i, (account, e) -> appendLine("T${i + 1} ${e.date} $account ${e.amount.asExact()} ${at[keyOf(e)]} ${kindOf(e)}") }
        },
        keys, rows.map { it.second },
    )
}
