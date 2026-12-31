package io.github.jd2005l.budgetcopilot.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.STAYS
import io.github.jd2005l.budgetcopilot.bank.balanceIs
import io.github.jd2005l.budgetcopilot.bank.goal
import io.github.jd2005l.budgetcopilot.bank.goalsIn
import io.github.jd2005l.budgetcopilot.bank.homeless
import io.github.jd2005l.budgetcopilot.bank.now
import io.github.jd2005l.budgetcopilot.bank.savingPlaces
import io.github.jd2005l.budgetcopilot.bank.withSpace
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.ui.AmountField
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.Pick
import io.github.jd2005l.budgetcopilot.ui.SmallButton
import io.github.jd2005l.budgetcopilot.ui.readTyped
import java.time.LocalDate

const val KEEP = "keep"
const val WHERE = "where"

/** For goals from before the app asked: which account each is in, and what is in there now. */
fun keepGuide(money: Money): Guide {
    val today = LocalDate.now()
    val asked = money.data.homeless()
    val typed = mutableMapOf<String, String>()
    fun used() = money.data.savingPlaces().filter { a -> money.data.goalsIn(a.id).isNotEmpty() }
    return Guide(
        KEEP,
        "saying where your savings are",
        asked.map { g ->
            Step(
                "in-${g.id}",
                Block.IN,
                { "${g.name}: where do you keep the money?" },
                { "The app follows what's in that account. Several goals can share one." },
                { KeepIn(money, money.data.goals.find { it.id == g.id }?.into) { to -> money.change { d -> d.goal(g.id) { it.copy(into = to, intoDay = today.toEpochDay()) } } } },
                { "Next" },
                act = { if (money.data.goals.find { it.id == g.id }?.into == null) Done.Problem("Tap one first. You can change it later.") else Done.Next },
                wordsFirst = true,
                help = Help("When money is taken out, or a transfer is missed, the app sees it and changes what each payday adds.", "Not in an account of its own? Choose Leave it in chequing."),
            )
        } + Step(
            "have",
            Block.IN,
            { "How much is in there now?" },
            { "What the bank shows today. If it's less than your goals say, the app goes by this." },
            {
                val all = used()
                if (all.isEmpty()) BigIcon(Icons.check, Look.colors.income)
                else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    all.forEach { a ->
                        androidx.compose.material3.Text(a.called, style = io.github.jd2005l.budgetcopilot.ui.Type.strong, color = Look.colors.income.on)
                        AmountField(a.called, typed.getOrPut(a.id) { a.now?.let(::plain).orEmpty() }) { typed[a.id] = it }
                    }
                }
            },
            { "Done" },
            act = {
                val said = used().associate { it.id to readTyped(typed[it.id].orEmpty()) }
                if (said.values.any { it == null || it < 0 }) Done.Problem("Type an amount for each, like 420. If it's empty, type 0.")
                else {
                    money.change { d -> said.entries.fold(d) { n, (id, c) -> if (n.account(id)?.now == c) n else n.balanceIs(id, c!!, today) } }
                    Done.Next
                }
            },
            skip = "Later",
            wordsFirst = true,
            help = Help("The app compares it with your goals.", "Everything stays in chequing? Press Done."),
        ),
    )
}

/** One of the savings accounts, a new one, or none. */
@Composable
internal fun KeepIn(money: Money, now: String?, onPick: (String) -> Unit) {
    val places = money.data.savingPlaces()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Pick(
            places.map { it.id } + STAYS, now,
            { id -> places.find { it.id == id }?.called ?: "Leave it in chequing" },
            { id -> places.find { it.id == id }?.let { a -> a.now?.let { "${Cents(it).asDollars()} in it" } } ?: if (id == STAYS) "Kept out of your number" else null },
            onPick,
        )
        SmallButton(if (places.isEmpty()) "Add a savings account" else "Another savings account", {
            money.change { it.withSpace(Kind.SAVINGS) }
            money.data.savingPlaces().lastOrNull { a -> places.none { it.id == a.id } }?.let { onPick(it.id) }
        }, Look.colors.dark)
    }
}
