package io.github.jd2005l.budgetcopilot.bank

import io.github.jd2005l.budgetcopilot.money.hide
import java.time.LocalDate
import kotlinx.serialization.Serializable

/**
 * One tap someone made on the bank's page, as `assets/repeat.js` noted it. [words] is what the button said, with # for every number.
 * What was typed is never noted, except that a date was filled in and how the page writes one.
 */
@Serializable
data class Tap(
    val how: String, val tag: String = "", val words: String = "", val mark: String = "", val css: String = "", val nth: Int = 0,
    /** For a date: how the page writes it, and whether it is the last day asked for and not the first. */
    val dated: String = "", val last: Boolean = false,
    /** A day on a calendar that only says its number, so the app can't tell which month it is in. */
    val bare: Boolean = false,
) {
    fun say() = "${when (how) { TAP -> "Tap"; CHOOSE -> "Choose"; DATE -> if (last) "Fill in today" else "Fill in the first day"; DAY -> "Pick a day"; BACK -> "Go back"; else -> "Not kept:" }}${if (how == DATE || how == DAY || how == BACK) "" else " \"${words.ifEmpty { "a button without words" }}\""}"

    /** For the results page, which can be shared: a word the app doesn't know could be a name. */
    fun shared() = copy(words = hideLabel(words)).say() + " (${tag.lowercase()} ${hideMark(mark)}${if (dated.isEmpty()) "" else " $dated"}${if (bare) " without its month" else ""})"

    companion object {
        const val TAP = "tap"
        const val CHOOSE = "choose"
        const val DATE = "date"
        const val DAY = "day"
        /** The phone's own back, which the page doesn't see. */
        const val BACK = "back"
        /** Could move money, or was typed. Said on screen, and not repeated. */
        const val LEFT_OUT = "left out"
    }
}

/** The taps that got one account's file, in order. */
@Serializable
data class Route(val account: String, val taps: List<Tap>)

private val SIGN_IN = Regex("(^|[.-])(auth|passport|login|signin|sso)([.-]|$)", RegexOption.IGNORE_CASE)
private const val AT_THE_BANK = "scotiabank.com"

/** The bank's own addresses. Nothing else opens in that page. [practice] is the pretend bank of a test build, and empty in a published one. */
fun isBank(scheme: String?, host: String?, practice: String = ""): Boolean =
    if (practice.isNotEmpty()) host == "127.0.0.1" || host == "localhost"
    else scheme == "https" && host != null && (host == AT_THE_BANK || host.endsWith(".$AT_THE_BANK"))

/** Whether the app may put its script into a page at all. Never where the password goes: signing in has an address of its own at this bank. */
fun mayTouch(scheme: String?, host: String?, practice: String = ""): Boolean =
    isBank(scheme, host, practice) && !SIGN_IN.containsMatchIn(host!!) && !(practice.isNotEmpty() && host == "127.0.0.1")

/** Whether the date at this tap is the end of a range, so today goes in. A second day soon after a first one is. */
fun endsRange(l: List<Tap>, at: Int): Boolean = when (l[at].how) {
    Tap.DATE -> l[at].last
    Tap.DAY -> (at - 1 downTo maxOf(0, at - 3)).firstOrNull { l[it].how == Tap.DAY }?.let { !endsRange(l, it) } ?: false
    else -> false
}

/** The accounts to fetch: first those with a route, in the order they were shown, because each route starts where the one before it ended. */
fun fetchOrder(accounts: List<Account>, routes: List<Route>): List<Account> {
    val asked = accounts.filter { !it.skip && !it.noFile }
    return routes.mapNotNull { r -> asked.find { it.id == r.account } }.distinct().let { known -> known + (asked - known.toSet()) }
}

/** [route] takes the place of what was there for its account. One without a single tap is as good as none. */
fun MoneyData.routed(route: Route): MoneyData {
    val taps = route.copy(taps = route.taps.filter { it.how != Tap.LEFT_OUT })
    return copy(routes = if (taps.taps.isEmpty()) routes.filter { it.account != route.account } else if (routes.any { it.account == route.account }) routes.map { if (it.account == route.account) taps else it } else routes + taps)
}

/** From which day to ask for. A bank doesn't go back forever, so three months is enough for an account that has nothing yet. */
fun Account.askFrom(today: LocalDate): LocalDate = missingFrom(today) ?: today.minusDays(90)

/** Words that are only ever about a page, on top of the banking words that [hide] knows. */
private val PAGE = """
    accept advanced all apply back button calendar cancel choose clear close collapse continue customize dates display done dismiss download downloads
    edit end excel expand export file files filters find format from generate get go hide history home last load manage menu money month months
    next ok open options page past pdf period previous print quickbooks quicken range recent reset search see select settings show sort start
    statement statements submit summary tab table text toggle try view week year years your days day custom date banking credit selected
    a input label div span li link item row cell header main nav footer list dialog modal option radio checkbox testid btn icon id name
    chequing savings visa mastercard card cards
""".split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet()

fun hideLabel(text: String): String = Regex("[\\p{L}\\p{M}\\p{N}'’]+|[^\\p{L}\\p{M}\\p{N}'’]+").findAll(text).joinToString("") { m ->
    val w = m.value
    if (w.none(Char::isLetterOrDigit) || w.lowercase() in PAGE) w else hide(w)
}.replace(Regex("\\[hidden](?:[ \\-.*&/]+\\[hidden])+"), "[hidden]").replace(Regex("#[#,.]*"), "#")

/** What a name inside the page's code says, such as downloadButton, taken apart into its words. */
private fun hideMark(mark: String): String = hideLabel(mark.replace(Regex("(?<=[a-z])(?=[A-Z])"), "-").replace('_', '-')).ifEmpty { "without a name" }
