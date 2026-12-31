package io.github.jd2005l.budgetcopilot.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.balanceIs
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.unknown
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.ui.AmountField
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.Pick
import io.github.jd2005l.budgetcopilot.ui.PickRegulars
import io.github.jd2005l.budgetcopilot.ui.Type
import io.github.jd2005l.budgetcopilot.ui.readTyped
import java.time.LocalDate

const val NUMBER = "number"

/** From transactions to a number: say yes or no to what was found, and fill in only what the files didn't say. */
fun numberGuide(money: Money): Guide {
    fun found(income: Boolean) = money.data.figures(LocalDate.now()).found.filter { it.income == income }
    val typed = mutableMapOf<String, String>()
    val missing = money.data.unknown()
    // An account was added to a number that is there already: only what is new gets asked.
    val short = money.data.plan.ready && missing.isNotEmpty()
    return Guide(
        NUMBER,
        "working out your number",
        (if (short) emptyList() else listOf(
            Step(
                "pay",
                Block.IN,
                { if (found(true).isEmpty()) "No regular pay found yet." else "Is this your pay?" },
                { if (found(true).isEmpty()) "That's fine. Your money is shared over a month at a time until some shows up. You can also pick it from your transactions later, under Bills." else "Turn off anything that isn't. It doesn't have to be the same each time: the app expects a little less than usual, then uses the real amount when it comes in." },
                { if (found(true).isEmpty()) BigIcon(Icons.up, Look.colors.income) else PickRegulars(money, found(true), LocalDate.now()) },
                { "Next" },
                wordsFirst = true,
                help = Help("Knowing when money comes in tells the app how long what you have needs to last.", "Not sure about one? Leave it on. You can change it later under Bills."),
            ),
            Step(
                "bills",
                Block.BILL,
                { if (found(false).isEmpty()) "No regular bills found yet." else "Are these your regular bills?" },
                { if (found(false).isEmpty()) "They show up once the same one has come a few times. You can also pick them from your transactions later, under Bills." else "Turn off anything that isn't. For a bill that changes, the app sets aside a little more than usual, and gives back the difference when it comes in." },
                { if (found(false).isEmpty()) BigIcon(Icons.bills, Look.colors.bill) else PickRegulars(money, found(false), LocalDate.now()) },
                { "Next" },
                wordsFirst = true,
                help = Help("Money for these is set aside before your number is worked out, so they never come as a surprise.", "Is one missing? Add it later under Bills, with Something missing."),
            ),
        )) + missing.map { balance(money, it, typed) } +
            (if (short) missing else money.data.accounts).filter { it.kind == Kind.CARD }.map { paidOff(money, it) } +
            listOfNotNull(
                if (short) null else Step(
                    "cushion",
                    Block.PRESS,
                    { "How much should stay untouched, just in case?" },
                    { "Your number leaves this alone, so a surprise doesn't empty your account." },
                    { Pick(listOf(0L, 50_00L, 100_00L, 200_00L, 500_00L), money.data.plan.cushion, { if (it == 0L) "Nothing" else Cents(it).asDollars() }) { c -> money.change { it.copy(plan = it.plan.copy(cushion = c)) } } },
                    { "Next" },
                    wordsFirst = true,
                    help = Help("It covers small things nobody can predict.", "Start with $100. You can change it by going through this again, from the Bills tab."),
                ),
                Step(
                    "done",
                    Block.MAIN,
                    { "Your number is ready." },
                    { "It changes by itself each time you bring in newer transactions." },
                    { BigIcon(Icons.check, Look.colors.main) },
                    { "Show me" },
                    act = {
                        money.change { it.copy(plan = it.plan.copy(ready = true)) }
                        Done.Next
                    },
                    help = Help("The next screen shows what you can spend each day.", "Press Show me."),
                ),
            ),
    )
}

private fun balance(money: Money, a: Account, typed: MutableMap<String, String>) = Step(
    "balance-${a.id}",
    Block.IN,
    { if (a.kind.owed) "${a.called}: how much is owed right now?" else "${a.called}: how much is in it right now?" },
    { if (a.noFile) "There were no transactions to tell. If it's at zero, leave the 0. Otherwise look in the Scotiabank app, and type what it says." else "The bank's file didn't say. Look in the Scotiabank app, and type it here. From then on the app keeps up by itself." },
    { AmountField(if (a.kind.owed) "Amount owed" else "Balance", typed[a.id] ?: if (a.noFile) "0" else "") { typed[a.id] = it } },
    { "Next" },
    act = {
        val cents = readTyped(typed[a.id] ?: if (a.noFile) "0" else "")
        if (cents == null) Done.Problem("Type an amount, like 420.50. If it's empty, type 0.")
        else {
            money.change { it.balanceIs(a.id, cents, LocalDate.now()) }
            Done.Next
        }
    },
    notNeeded = { money.data.account(a.id)?.balance != null },
    wordsFirst = true,
    help = Help(
        if (a.kind.owed) "What is owed on a card is already spent, so it comes off your number." else "Your number starts from what is in here.",
        "Don't use this account? Type 0, or remove it under Settings, Your Scotiabank transactions.",
    ),
)

private fun paidOff(money: Money, a: Account) = Step(
    "card-${a.id}",
    Block.BILL,
    { "${a.called}: do you pay it all off each month?" },
    { "Paying all of it means no interest, so that's what the app aims for. If that isn't possible yet, it helps you clear it." },
    { PaidOff(money, a.id) },
    { "Next" },
    wordsFirst = true,
    help = Help(
        "If all of it gets paid, all of it comes off now. If some stays on the card, only new spending on it comes off, and next you can make a plan to clear the rest.",
        "Not sure? Choose Yes. Your number is on the safe side then.",
    ),
)

@Composable
private fun PaidOff(money: Money, id: String) {
    val a = money.data.account(id) ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Pick(listOf(true, false), a.carried == null, { if (it) "Yes, all of it" else "No, some stays on it" }) { yes ->
            money.change { d -> d.copy(accounts = d.accounts.map { if (it.id == id) if (yes) it.copy(carried = null, each = 0, aside = 0) else if (it.carried != null) it else it.copy(carried = Math.abs(it.balance ?: 0)) else it }) }
        }
        a.balance?.let { Text("${Cents(Math.abs(it)).asDollars()} is owed on it now.", style = Type.small, color = Look.colors.bill.on) }
    }
}
