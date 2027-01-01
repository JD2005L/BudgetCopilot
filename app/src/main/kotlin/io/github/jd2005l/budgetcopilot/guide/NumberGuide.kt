package io.github.jd2005l.budgetcopilot.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.balanceIs
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.seen
import io.github.jd2005l.budgetcopilot.bank.unknown
import io.github.jd2005l.budgetcopilot.bank.unseen
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Regular
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.ui.AmountField
import io.github.jd2005l.budgetcopilot.ui.BigBills
import io.github.jd2005l.budgetcopilot.ui.FloorPick
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.Pick
import io.github.jd2005l.budgetcopilot.ui.PickRegulars
import io.github.jd2005l.budgetcopilot.ui.RightList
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
            payStep(money) { found(true) },
            billStep(money) { found(false) },
            bigStep(money),
        )) + missing.map { balance(money, it, typed) } +
            (if (short) missing else money.data.accounts).filter { it.kind == Kind.CARD }.map { paidOff(money, it) } +
            listOfNotNull(
                if (short) null else Step(
                    "cushion",
                    Block.PRESS,
                    { "How much should always stay in your account?" },
                    { "This is your safety floor. The app treats it as zero. You don't need it all now: it grows a little each payday." },
                    { FloorPick(money, LocalDate.now()) },
                    { "Next" },
                    wordsFirst = true,
                    help = Help("It covers small things nobody can predict.", "$1,000 is a good aim. You can change it any time, with the Floor button on the Afford tab."),
                ),
                if (short) null else rightStep(money),
                Step(
                    "done",
                    Block.MAIN,
                    { "Your number is ready." },
                    { "It changes by itself each time you bring in newer transactions." },
                    { BigIcon(Icons.check, Look.colors.main) },
                    { "Show me" },
                    act = {
                        // The big bills were asked about on the way here.
                        money.change { it.copy(plan = it.plan.copy(ready = true), offered = if (short) it.offered else it.offered + (BIG_BILLS to LocalDate.now().toEpochDay())) }
                        Done.Next
                    },
                    help = Help("The next screen shows what you can spend each day.", "Press Show me."),
                ),
            ),
    )
}

/** Everything of one kind that was found. Going on says it is right. */
private fun payStep(money: Money, found: () -> List<Regular>) = Step(
    "pay",
    Block.IN,
    { if (found().isEmpty()) "No regular pay found yet." else "Is this who pays you?" },
    { if (found().isEmpty()) "That's fine. Your money is shared over a month at a time until some shows up. You can also add it yourself later, under Bills." else "The names are a first guess. Type a better one, or turn off what isn't pay. The amounts don't have to be the same each time." },
    { if (found().isEmpty()) BigIcon(Icons.up, Look.colors.income) else PickRegulars(money, found(), LocalDate.now()) },
    { if (found().isEmpty()) "Next" else "That's right" },
    act = {
        money.change { it.seen(found().map(Regular::key), LocalDate.now()) }
        Done.Next
    },
    wordsFirst = true,
    help = Help("Knowing who pays you and when tells the app how long what you have needs to last.", "Not sure about one? Leave it on. You can change it later under Bills."),
)

private fun billStep(money: Money, found: () -> List<Regular>) = Step(
    "bills",
    Block.BILL,
    { if (found().isEmpty()) "No regular bills found yet." else if (found().size == 1) "Is this a regular bill?" else "Are these your regular bills?" },
    { if (found().isEmpty()) "They show up once the same one has come a few times. You can also add one yourself later, under Bills." else "The names are a first guess. Type a better one, or turn off what isn't a bill. For one that changes, a little more than usual is set aside." },
    { if (found().isEmpty()) BigIcon(Icons.bills, Look.colors.bill) else PickRegulars(money, found(), LocalDate.now()) },
    { if (found().isEmpty()) "Next" else "That's right" },
    act = {
        money.change { it.seen(found().map(Regular::key), LocalDate.now()) }
        Done.Next
    },
    wordsFirst = true,
    help = Help("Money for these is set aside before your number is worked out, so they never come as a surprise.", "Is one missing? Add it later under Bills, with Add an employer or a bill."),
)

private fun bigStep(money: Money, typing: MutableState<String?> = mutableStateOf(null)) = Step(
    "big",
    Block.BILL,
    { "Are your big bills here?" },
    { "Some can't be found in your transactions: rent by e-transfer, insurance once a year, or one that hasn't come yet. Add those, and money for them is set aside in time." },
    { BigBills(money, LocalDate.now(), typing) },
    { "That's all of them" },
    act = { if (typing.value == null) Done.Next else Done.Problem("This one isn't saved yet. Press Save first, or Not this one.") },
    wordsFirst = true,
    help = Help("A big bill the app doesn't know about makes your number too high.", "Not sure of the amount? A little too much is better than too little. You can change it under Bills."),
)

const val RIGHT = "right"

/** Everything the number rests on, on one page, to hold against what someone knows. */
private fun rightStep(money: Money): Step {
    val open = mutableStateOf<String?>(null)
    return Step(
        "right",
        Block.BILL,
        { "Does this look right?" },
        { "Your number comes from these. Tap anything that's off, and put it right here." },
        { RightList(money, LocalDate.now(), open) },
        { "It looks right" },
        act = {
            money.change { it.copy(offered = it.offered + (RIGHT to LocalDate.now().toEpochDay())) }
            Done.Next
        },
        wordsFirst = true,
        help = Help("Your number can only be as right as what it starts from. A wrong balance or a missing bill is easy to see here.", "Not sure about something? Leave it. You can change all of it later, under Bills and in Settings."),
    )
}

/** The same, for a number that was there before it was asked. */
fun rightGuide(money: Money) = Guide(RIGHT, "checking what your number rests on", listOf(rightStep(money)))

const val BIG_BILLS = "big-bills"

/** The same question, for a number that was there before it was asked. */
fun bigBillsGuide(money: Money) = Guide(BIG_BILLS, "checking your big bills", listOf(bigStep(money)))

const val FOUND = "found"

/** Pay and bills that showed up in newer transactions, or that nobody has looked at yet. */
fun foundGuide(money: Money): Guide? {
    val keys = money.data.unseen(LocalDate.now()).map { it.key }.toSet().ifEmpty { return null }
    // One that is turned off stays on the page, so that it can be turned on again.
    fun found(income: Boolean) = money.data.figures(LocalDate.now()).found.filter { it.income == income && it.key in keys }
    return Guide(FOUND, "looking at new bills", listOfNotNull(
        if (keys.any { it.startsWith("+") }) payStep(money) { found(true) } else null,
        if (keys.any { it.startsWith("-") }) billStep(money) { found(false) } else null,
    ))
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
            money.change { d -> d.copy(accounts = d.accounts.map { if (it.id == id) if (yes) it.copy(carried = null, each = 0, aside = 0) else if (it.carried != null) it else it.copy(carried = it.owing) else it }) }
        }
        a.balance?.let { Text("${Cents(a.owing).asDollars()} is owed on it now.", style = Type.small, color = Look.colors.bill.on) }
    }
}
