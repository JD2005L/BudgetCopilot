package io.github.jd2005l.budgetcopilot.money

/** What a bank puts around the name in the line of a transfer. What is left after these is taken for somebody's name. */
private val AROUND = setOf(
    "e", "etfr", "tfr", "etransfer", "transfer", "transfers", "interac", "send", "sent", "to", "from", "paypal", "wise", "remit", "remittance", "money", "received", "receive", "payment", "payments", "pymt", "deposit", "autodeposit",
    "auto", "mb", "pc", "pos", "bill", "credit", "debit", "memo", "online", "mobile", "internet", "banking", "customer", "internal", "external", "visa", "mastercard", "card", "account", "acct", "chequing", "checking", "savings", "saving",
    "tfsa", "rrsp", "resp", "fhsa", "scotiabank", "scotia", "bank", "branch", "cancel", "cancelled", "cancellation", "request", "fulfill", "fulfilled", "accepted", "free", "fee", "service", "charge", "ref", "reference", "no", "number", "the", "of", "for", "and",
    "line", "loan", "own", "between", "accounts", "investment", "momentum", "plus", "advance", "cash", "misc", "other", "inc", "ltd", "trf", "international", "wire", "global",
)

/** Names that are also everyday words: on their own in a question they stay, or "Will I have enough?" would be about somebody. */
private val WORDS = setOf("will", "may", "mark", "rose", "grace", "hope", "joy", "art", "bill", "rich", "june", "april", "august", "summer", "dawn", "faith", "sunny", "chase", "frank", "drew", "long", "young", "king", "price", "pay", "my", "much", "how", "rent", "home", "day", "van", "green", "brown", "white", "black", "best", "love", "good", "case", "cost", "gift", "trip", "food", "party")

/**
 * The people in transfer lines, each with a stand-in such as "Person 1", so that a question about money needn't tell anyone their
 * names. Only lines of transfers are looked at: a shop or an employer keeps its name, because an answer needs it.
 */
class People(entries: List<Entry>) {
    /** As the bank writes them, and in small letters. */
    private val names: List<String> = entries.filter { BETWEEN_PEOPLE in it.name && COMPANIES.none { c -> c.first in plain(it.name) } }
        .mapNotNull { nameIn(it.name) }.distinctBy { it.lowercase() }.sorted()
    private val whole = names.withIndex().sortedByDescending { it.value.length }.map { (i, n) -> wordly(n.split(' ').joinToString("\\W+") { Regex.escape(it) }) to "Person ${i + 1}" }

    /** Part of a name, where it can only be one of them: the way someone asks about them. */
    private val parts = names.flatMapIndexed { i, n -> n.split(' ').filter { it.length > 2 && it.lowercase() !in WORDS }.map { it.lowercase() to i } }.groupBy({ it.first }, { it.second })
        .filter { it.value.distinct().size == 1 }.map { (part, i) -> wordly(Regex.escape(part)) to "Person ${i.first() + 1}" }

    /** For figures: only whole names. */
    fun hide(text: String): String = whole.fold(text) { t, (r, stand) -> r.replace(t, stand) }

    /** For what someone wrote themselves. */
    fun hideAll(text: String): String = parts.fold(hide(text)) { t, (r, stand) -> r.replace(t, stand) }.replace(Regex("(Person \\d+)(\\s+\\1)+"), "$1")

    /** An answer, with the names back in. */
    fun show(text: String): String = Regex("\\bPerson (\\d+)\\b").replace(text) { m ->
        names.getOrNull(m.groupValues[1].toInt() - 1)?.split(' ')?.joinToString(" ") { w -> w.lowercase().replaceFirstChar(Char::uppercase) } ?: m.value
    }

    private fun wordly(r: String) = Regex("(?<![\\p{L}\\d])$r(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)

    private fun nameIn(line: String): String? = line.split(Regex("[^\\p{L}'-]+")).map { it.trim('-', '\'') }
        .filter { it.length > 1 && it.lowercase().split('-').any { p -> p !in AROUND } && it.lowercase() !in KINDS }
        .joinToString(" ").takeIf { it.length > 2 }
}
