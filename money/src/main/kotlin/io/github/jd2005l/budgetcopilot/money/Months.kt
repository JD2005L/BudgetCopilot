package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate

/** What money went to, as far as the bank's own words tell. Nobody has to sort anything, and there are no limits on any of them. */
enum class Went(val label: String, words: String) {
    GROCERIES("Groceries", "walmart, costco, superstore, no frills, safeway, sobeys, save on foods, freshco, loblaws, iga, food basics, bulk barn, farm boy, instacart, co op, grocery, groceries, grocer, market, supermarket, foods"),
    EATING("Eating out", "tim hortons, starbucks, mcdonalds, subway, dairy queen, pizza hut, wendys, a w, kfc, burger king, boston pizza, uber eats, ubereats, skipthedishes, doordash, restaurant, cafe, coffee, pizza, bistro, diner, grill, sushi, bakery, pub, eatery, kitchen"),
    AROUND("Getting around", "petro canada, petrocan, canadian tire gas, esso, husky, shell, fas gas, uber, lyft, westjet, air canada, gas, gas bar, fuel, parking, transit, taxi, car wash, tires"),
    SHOPPING("Shopping and pharmacy", "amazon, amzn, canadian tire, home depot, ikea, best buy, winners, staples, dollarama, shoppers drug mart, london drugs, rona, lowes, sport chek, pharmacy, drugs, hardware, clothing, shoes, books"),
    FUN("Fun and subscriptions", "netflix, spotify, disney plus, crave, prime video, apple com, google, youtube, microsoft, audible, adobe, openai, dropbox, playstation, nintendo, xbox, steam, steamgames, cineplex, cinema, theatre, liquor, games, music, subscription, membership, gym, fitness"),
    PEOPLE("Sent to people, and cash", ""),
    OTHER("Everything else", "");

    internal val words = words.split(", ").filter { it.isNotEmpty() }.map { " $it " }
}

private val BY_HAND = Regex("transfer|\\be-?tfr\\b|cheque|\\bchq\\b|\\bA[TB]M\\b|withdrawal", RegexOption.IGNORE_CASE)

fun wentTo(e: Entry): Went {
    if (BY_HAND in e.name) return Went.PEOPLE
    val name = plain(e.name)
    // The longest one counts: "uber eats" isn't "uber", and "canadian tire gas bar" isn't "canadian tire".
    return Went.entries.flatMap { g -> g.words.filter { it in name }.map { g to it.length } }.maxByOrNull { it.second }?.first ?: Went.OTHER
}

/** One calendar month, or the part of it that is known: from [from] through [to]. */
class Month(val from: LocalDate, val to: LocalDate, /** Every day of it is known. */ val whole: Boolean, val spent: Cents, /** The biggest first. */ val went: List<Pair<Went, List<Entry>>>, val bills: Cents, val pay: Cents)

fun List<Entry>.out() = Cents(-sumOf { it.amount.value })

/** All months that are known, the newest first. [regulars] are what counts as pay and bills, [paid] the keys of everyone who ever paid. */
fun months(pots: List<Pot>, regulars: List<Regular>, paid: Set<String>, not: Set<String> = emptySet()): List<Month> {
    val to = spendingKnownTo(pots) ?: return emptyList()
    val used = pots.filter { (it.kind == Kind.CHEQUING || it.kind == Kind.CARD) && it.entries.isNotEmpty() }
    val firsts = used.map { p -> p.entries.minOf { it.date } }
    val first = firsts.min()
    // Every account that is spent from has to go back that far. One that is hardly used may just have had nothing.
    val sure = used.zip(firsts).filter { it.first.entries.size >= 5 }.maxOfOrNull { it.second } ?: firsts.max()
    val spent = spending(pots, regulars, not)
    val billKeys = regulars.filter { !it.income }.map { it.key }.toSet()
    val typed = regulars.filter { !it.income && it.due != null }.flatMap { it.seen }.toSet()
    val all = candidates(pots).flatMap { it.second.entries }
    val bills = all.filter { it.key[0] == '-' }.flatMap { (k, l) -> if (k in billKeys) l else l.filter { it in typed } }
    val pay = all.filter { it.key in paid }.flatMap { it.value }
    return generateSequence(to.withDayOfMonth(1)) { it.minusMonths(1) }.takeWhile { it >= first.withDayOfMonth(1) }.map { m ->
        val end = m.plusMonths(1).minusDays(1)
        fun List<Entry>.here() = filter { it.date in m..end && it.date <= to }
        val mine = spent.here()
        Month(
            maxOf(m, first), minOf(end, to), sure <= m.plusDays(2) && to >= end, mine.out(),
            mine.groupBy(::wentTo).mapValues { (_, l) -> l.sortedByDescending { it.date } }.toList().sortedByDescending { it.second.out().value },
            bills.here().out(), Cents(pay.here().sumOf { it.amount.value }),
        )
    }.toList()
}

/** What went up or down the most between two whole months, if that is worth a word. */
fun mostMoved(now: Month, before: Month): Pair<Went, Cents>? {
    fun Month.of(g: Went) = went.find { it.first == g }?.second?.out() ?: Cents.ZERO
    return Went.entries.map { it to now.of(it) - before.of(it) }.maxBy { Math.abs(it.second.value) }.takeIf { Math.abs(it.second.value) >= 20_00 }
}
