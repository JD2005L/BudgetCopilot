package io.github.jd2005l.budgetcopilot.guide

import io.github.jd2005l.budgetcopilot.bank.usual
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.CatchUp
import io.github.jd2005l.budgetcopilot.bank.Clearing
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.behind
import io.github.jd2005l.budgetcopilot.bank.canGive
import io.github.jd2005l.budgetcopilot.bank.canWait
import io.github.jd2005l.budgetcopilot.bank.clear
import io.github.jd2005l.budgetcopilot.bank.clearing
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.give
import io.github.jd2005l.budgetcopilot.bank.goal
import io.github.jd2005l.budgetcopilot.bank.goalPay
import io.github.jd2005l.budgetcopilot.bank.places
import io.github.jd2005l.budgetcopilot.bank.toClear
import io.github.jd2005l.budgetcopilot.bank.toSpare
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Way
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.nearestDollars
import io.github.jd2005l.budgetcopilot.money.ways
import io.github.jd2005l.budgetcopilot.ui.AmountField
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.Pick
import io.github.jd2005l.budgetcopilot.ui.Type
import io.github.jd2005l.budgetcopilot.ui.near
import io.github.jd2005l.budgetcopilot.ui.readTyped
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit.DAYS
import java.util.Locale

const val CATCH_UP = "catch-up"
const val CLEAR = "clear"
const val SPARE = "spare"

private val month = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

/** Spent more than the number: it states that once, then offers ways to make it up. Null when there is nothing to make up. */
fun catchUpGuide(money: Money): Guide? {
    val today = LocalDate.now()
    val o = money.data.figures(today).outlook ?: return null
    val slip = money.data.behind(o) ?: return null
    val usual = Cents(slip.usual)
    val w = ways(o, usual, today)
    val from = money.data.canGive(slip.over)
    val given = from?.let { g -> money.data.goal(g.id) { it.copy(kept = it.kept - slip.over) }.figures(today).outlook }
    fun Way.words() = "${perDay.asDollars()} a day until ${until.near(today)}, then " + if (then >= usual) "back to ${usual.asDollars()} or more." else "about ${then.asDollars()}."
    val all = listOfNotNull(
        "Gradually" to w.gently.words(),
        w.faster?.let { "Faster" to it.words() },
        given?.let { "Use what's set aside" to "Take ${Cents(slip.over).nearestDollars()} back from ${from.name}, and keep ${it.most.asDollars()} a day." },
    )
    var picked by mutableStateOf(all.first())
    return Guide(
        CATCH_UP,
        "getting back on track",
        listOf(
            Step(
                "how",
                Block.MAIN,
                { "About ${Cents(slip.over).nearestDollars()} more was spent than your number said." },
                { if (all.size == 1) "Your number has made room for it already. Every bill is still covered." else "It happens. Every bill is still covered. How would you like to make it up?" },
                { Pick(all, picked, { it.first }, { it.second }) { picked = it } },
                { "Do this" },
                act = {
                    val day = today.toEpochDay()
                    money.change { d ->
                        val done = d.copy(slip = null)
                        when (picked.first) {
                            "Faster" -> done.copy(catchUp = CatchUp(slip.usual, w.faster!!.perDay.value, day, w.faster!!.until.toEpochDay()))
                            "Use what's set aside" -> done.goal(from!!.id) { it.copy(kept = maxOf(0, it.kept - slip.over)) }
                            else -> done
                        }
                    }
                    Done.Next
                },
                wordsFirst = true,
                help = Help(
                    "Gradually takes a little off each day, for longer. Faster means a few very quiet days, and then it's behind you.",
                    "Was it something you had saved for? Leave this with the X, then open that goal and tap It's bought and paid for.",
                ),
            ),
            Step(
                "done",
                Block.MAIN,
                { "That's sorted." },
                { money.data.figures(today).outlook?.let { "Your number is ${it.perDay.asDollars()} a day" + (if (it.pull != null) " until ${w.faster?.until?.near(today)}. If you spend less than that, you're back sooner." else ". There's nothing else to do.") } ?: "There's nothing else to do." },
                { money.data.figures(today).outlook?.let { Big(it.perDay.asDollars(), "a day", Look.colors.main) } ?: BigIcon(Icons.check, Look.colors.main) },
                { "Done" },
                help = Help("The app did the sums. The number is all you need.", "Press Done. Each time you bring in newer transactions, it's worked out again."),
            ),
        ),
    )
}

private fun Clearing.words(paydays: String) = "${each.asDollars()} each $paydays" + (done?.let { ", clear around ${it.format(month)}" } ?: "") + ". Your number becomes ${perDay.asDollars()} a day."

/** A plan for a card with more on it than can be paid at once. */
fun clearGuide(money: Money, id: String?): Guide? {
    val today = LocalDate.now()
    val a = id?.let(money.data::account) ?: money.data.toClear() ?: return null
    val waiting = money.data.canWait()
    var wait by mutableStateOf(waiting.isNotEmpty())
    val names = waiting.map { it.id }.toSet()
    fun asked() = money.data.copy(goals = money.data.goals.map { if (it.id in names) it.copy(waits = wait) else it })
    val paydays = if (money.data.goalPay(today) == null) "month" else "payday"
    var speeds by mutableStateOf<List<Pair<String, Clearing>>?>(null)
    fun work(): List<Pair<String, Clearing>> = listOfNotNull(
        asked().clearing(a.id, 50, today)?.let { "As fast as possible" to it },
        asked().clearing(a.id, 75, today)?.let { "Steady" to it },
    ).distinctBy { it.second.each }.also { speeds = it }
    var fast by mutableStateOf(true)
    fun chosen() = (speeds ?: work()).let { if (fast) it.firstOrNull() else it.lastOrNull() }
    val owed = Cents(a.carried ?: Math.abs(a.balance ?: 0))
    return Guide(
        CLEAR,
        "clearing ${a.called}",
        listOf(
            Step(
                "wait",
                Block.BILL,
                { "Let other saving wait until ${a.called} is clear?" },
                { "What stays on a card usually costs more than savings earn. It goes on by itself afterwards." },
                { Pick(listOf(true, false), wait, { if (it) "Yes, the card first" else "No, do both" }, { if (it) "Waits: ${waiting.joinToString { g -> g.name }}" else "The card takes longer" }) { wait = it; speeds = null } },
                { "Next" },
                notNeeded = { waiting.isEmpty() },
                wordsFirst = true,
                help = Help("Every dollar can only go to one place.", "What is set aside already stays where it is. Birthdays and events never wait."),
            ),
            Step(
                "speed",
                Block.BILL,
                { "Let's clear the ${owed.asDollars()} on ${a.called}." },
                { if ((speeds ?: work()).isEmpty()) "There isn't room for more than your bills right now. Keep paying at least the card's minimum, and try this again after payday." else "Set aside by itself, before your number is worked out. Pick a speed." + (money.data.usual(money.data.figures(today).found)?.let { " You usually spend about ${it.nearestDollars()} a day." } ?: "") },
                {
                    val all = speeds ?: work()
                    if (all.isEmpty()) BigIcon(Icons.bills, Look.colors.bill)
                    else Pick(all, chosen(), { it.first }, { it.second.words(paydays) }) { fast = it.first == all.first().first }
                },
                { if ((speeds ?: work()).isEmpty()) "OK" else "Start" },
                act = {
                    val c = chosen()?.second
                    if (c != null) money.change { asked().clear(a.id, c.each.value, today) }
                    Done.Next
                },
                wordsFirst = true,
                help = Help("The sooner it's gone, the less interest it costs.", "The dates leave out interest and anything new you buy with it, so it can take a little longer. You can change the speed later, on the card's page under Bills."),
            ),
            Step(
                "done",
                Block.BILL,
                { if (money.data.account(a.id)?.each ?: 0 > 0) "It's set up." else "One step at a time." },
                {
                    if (money.data.account(a.id)?.each ?: 0 > 0) "After payday, the app says how much to pay. If the due date comes first, pay at least the minimum. Until it's clear, use debit if you can: new things on this card can cost interest right away."
                    else "Your number is already as low as your bills need it to be. The app looks at it again when money comes in."
                },
                { BigIcon(Icons.check, Look.colors.bill) },
                { "Done" },
                help = Help("Once it's clear, the whole card is paid every month from then on.", "Pay the amount the app shows, or more. It notices the payment with your next import."),
            ),
        ),
    )
}

/** More than enough: where should some of it go? Null when there isn't. */
fun spareGuide(money: Money): Guide? {
    val today = LocalDate.now()
    val spare = money.data.toSpare(today)
    val places = money.data.places(today)
    if (spare <= Cents.ZERO || places.isEmpty()) return null
    var place by mutableStateOf(places.first())
    var typed: String? = null
    fun most() = minOf(spare.value, place.most)
    return Guide(
        SPARE,
        "putting some away",
        listOf(
            Step(
                "where",
                Block.IN,
                { "You have about ${spare.asDollars()} to spare." },
                { "That's after your bills, your goals and what you usually spend. Where would it help most?" },
                { Pick(places.take(4), place, { it.name }, { it.why }) { place = it; typed = null } },
                { "Next" },
                wordsFirst = true,
                help = Help("Money without a job tends to disappear. This gives it one.", "The first one usually helps the most. Rather keep it? Leave this with the X."),
            ),
            Step(
                "much",
                Block.IN,
                { "How much goes to ${place.name}?" },
                { "Your bills and usual spending are covered either way." },
                {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AmountField("How much", typed ?: plain(most())) { typed = it }
                        Text("Up to ${Cents(most()).asDollars()}", style = Type.strong, color = Look.colors.income.on)
                    }
                },
                { "Set it aside" },
                act = {
                    val c = typed?.let(::readTyped) ?: most().takeIf { typed == null }
                    when {
                        c == null || c < 1_00 -> Done.Problem("Type an amount, like 50.")
                        c > most() -> Done.Problem("That's more than there is to spare. ${Cents(most()).asDollars()} is the most.")
                        else -> {
                            money.change { it.give(place, c, today) }
                            Done.Next
                        }
                    }
                },
                wordsFirst = true,
                help = Help("It leaves your number, so it won't be spent by accident.", "Not sure? Half of it is a good start. You can take it back under Goals."),
            ),
            Step(
                "done",
                Block.IN,
                { "It's set aside." },
                {
                    when {
                        place.card != null -> "It's in the amount to pay on ${place.name}. You'll see it on the first screen."
                        else -> "It's still in your chequing account, out of your number. Move it to savings whenever you like, and say so on its page under Goals."
                    }
                },
                { money.data.figures(today).outlook?.let { Big(it.perDay.asDollars(), "a day is still yours", Look.colors.income) } ?: BigIcon(Icons.check, Look.colors.income) },
                { "Done" },
                help = Help("Nothing was moved. The app only leaves it out of your number.", "Changed your mind? Open it under Goals and press Take back."),
            ),
        ),
    )
}

/** So that a suggestion comes back only after a while. */
fun offeredLately(offered: Map<String, Long>, what: String, today: LocalDate, days: Long = 14) = offered[what]?.let { DAYS.between(LocalDate.ofEpochDay(it), today) < days } == true
