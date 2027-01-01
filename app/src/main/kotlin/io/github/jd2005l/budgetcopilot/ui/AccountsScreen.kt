package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Account
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.fund
import io.github.jd2005l.budgetcopilot.money.Fund
import io.github.jd2005l.budgetcopilot.bank.withSpace
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.asExact

@Composable
fun AccountsScreen(money: Money, onLink: () -> Unit, onCheck: (String) -> Unit, onBalance: (String) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (adding) AddAccount(money) { adding = false }
        else {
            Text("Each one has its own place, and the import visits them in turn. Tap a name or nickname to change it.", style = Type.body, color = Look.colors.quiet)
            AccountPlaces(money, onBalance = onBalance, onCheck = onCheck)
            Group { OpenRow("Add an account", "Any kind, at any time") { adding = true } }
            if (money.data.accounts.any { !it.linked }) BigButton("Fetch the new ones", onLink)
        }
    }
}

/** First the kind, then as many of that kind as there are. */
@Composable
fun AddAccount(money: Money, onDone: () -> Unit) {
    var kind by rememberSaveable { mutableStateOf<Kind?>(null) }
    val k = kind
    if (k == null) {
        Text("What kind of account?", style = Type.name)
        Group { Kind.entries.forEach { OpenRow(it.label, null) { money.change { d -> d.withSpace(it) }; kind = it } } }
        QuietButton("None, go back", onDone, Modifier.fillMaxWidth())
    } else {
        Text("Any more ${k.many}?", style = Type.name)
        KindPlaces(money, k)
        BigButton("That's all of them", onDone, paint = Look.colors.dark)
        QuietButton("Add another kind", { kind = null }, Modifier.fillMaxWidth())
    }
}

/** In a sentence. */
val Kind.one get() = when (this) {
    Kind.CHEQUING -> "a chequing account"
    Kind.SAVINGS -> "a savings account"
    Kind.CARD -> "a credit card"
    Kind.LINE -> "a line of credit"
    Kind.LOAN -> "a loan or mortgage"
    Kind.OTHER -> "any other account"
}
val Kind.many get() = when (this) {
    Kind.CHEQUING -> "chequing accounts"
    Kind.SAVINGS -> "savings accounts"
    Kind.CARD -> "credit cards"
    Kind.LINE -> "lines of credit"
    Kind.LOAN -> "loans or mortgages"
    Kind.OTHER -> "other accounts"
}

/** The ones there are of one kind, and a way to add one more. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KindPlaces(money: Money, kind: Kind) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AccountPlaces(money, kind)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton(if (money.data.accounts.none { it.kind == kind }) "Yes, add one" else "Yes, add another", { money.change { it.withSpace(kind) } }, Look.colors.dark)
            if (kind == Kind.SAVINGS) Fund.entries.filter { f -> money.data.accounts.none { it.fund == f } }.forEach { f ->
                SmallButton("Yes, ${if (f == Fund.TFSA) "a" else "an"} ${f.label}", { money.change { it.withSpace(kind, f.label) } }, Look.colors.dark)
            }
        }
    }
}

/** Which ones to visit this time, with room to add one. */
@Composable
fun VisitPlaces(money: Money) {
    var adding by rememberSaveable { mutableStateOf(false) }
    if (adding) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            AddAccount(money) { adding = false }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Group {
            money.data.accounts.forEach { a ->
                SwitchRow(a.called, if (!a.linked) "New" else if (a.entries.isEmpty()) "Only its balance" else null, !a.skip) { on ->
                    money.change { d -> d.copy(accounts = d.accounts.map { if (it.id == a.id) it.copy(skip = !on) else it }) }
                }
            }
        }
        Group { OpenRow("Add an account", "Any kind, at any time") { adding = true } }
    }
}

/** Every account, or those of one [kind]: change the name by typing over it, and give it a nickname. */
@Composable
fun AccountPlaces(money: Money, kind: Kind? = null, onBalance: ((String) -> Unit)? = null, onCheck: ((String) -> Unit)? = null) {
    var sure by remember { mutableStateOf<String?>(null) }
    fun change(id: String, how: (Account) -> Account) = money.change { d -> d.copy(accounts = d.accounts.map { if (it.id == id) how(it) else it }) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        money.data.accounts.filter { kind == null || it.kind == kind }.forEach { a ->
            key(a.id) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Look.colors.card).padding(start = 18.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        NameField(a.name, "Name at the bank", null) { typed -> change(a.id) { it.copy(name = typed.ifEmpty { a.kind.label }) } }
                        NameField(a.nick.orEmpty(), "Nickname", "Add a nickname") { typed -> change(a.id) { it.copy(nick = typed.ifEmpty { null }) } }
                        Text(
                            when {
                                sure == a.id -> "Tap the X again to remove it" + if (a.entries.isEmpty()) "" else " and its ${a.entries.size} transactions"
                                a.entries.isNotEmpty() -> "${a.kind.label}. ${a.entries.size} transactions."
                                a.balance != null -> "${a.kind.label}. ${Cents(Math.abs(a.balance)).asExact()}, no transactions."
                                a.linked -> "${a.kind.label}. No transactions so far."
                                else -> "${a.kind.label}. Not linked yet."
                            },
                            style = Type.small, color = Look.colors.quiet,
                        )
                        if (onBalance != null && a.entries.isEmpty()) Text(
                            if (a.balance == null) "Link it by typing its balance" else "Update its balance",
                            Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { onBalance(a.id) }.padding(vertical = 13.dp),
                            style = Type.strong, color = Look.colors.onChosen,
                        )
                        if (onCheck != null && a.entries.isNotEmpty() && a.balance != null) Text(
                            "Check its balance",
                            Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { onCheck(a.id) }.padding(vertical = 13.dp),
                            style = Type.strong, color = Look.colors.onChosen,
                        )
                    }
                    IconButton(Icons.close, "Remove ${a.called}", {
                        if (!a.linked || sure == a.id) {
                            money.change { d -> d.copy(accounts = d.accounts.filter { it.id != a.id }) }
                            sure = null
                        } else sure = a.id
                    }, Paint(Look.colors.card, Look.colors.quiet, Look.colors.quiet))
                }
            }
        }
    }
}

@Composable
private fun NameField(start: String, label: String, hint: String?, onChange: (String) -> Unit) {
    var name by remember { mutableStateOf(TextFieldValue(start)) }
    var chosen by remember { mutableStateOf(false) }
    val later = settling()
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        if (hint != null && name.text.isEmpty()) Text(hint, style = Type.body, color = Look.colors.quiet)
        BasicTextField(
            name,
            { typed ->
                // The tap that opens the keyboard also places the cursor, which would undo the selection.
                name = if (chosen && typed.text == name.text) name else if (typed.text.length > 30) name else typed
                chosen = false
                val said = name.text.trim()
                later { onChange(said) }
            },
            Modifier.fillMaxWidth().onFocusChanged {
                if (it.isFocused) {
                    name = name.copy(selection = TextRange(0, name.text.length))
                    chosen = true
                }
            }.semantics { contentDescription = label },
            singleLine = true,
            textStyle = (if (hint == null) Type.strong else Type.body).copy(color = Look.colors.ink),
            cursorBrush = SolidColor(Look.colors.onChosen),
        )
    }
}
