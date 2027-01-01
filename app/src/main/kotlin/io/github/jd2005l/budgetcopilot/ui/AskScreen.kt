package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.money.People
import io.github.jd2005l.budgetcopilot.ai.AiProblem
import io.github.jd2005l.budgetcopilot.ai.Chat
import io.github.jd2005l.budgetcopilot.ai.Fix
import io.github.jd2005l.budgetcopilot.ai.SignIn
import kotlinx.coroutines.launch

/** The Ask tab before ChatGPT is connected. */
@Composable
fun AskFirst(onStart: () -> Unit) {
    val c = Look.colors.main
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenTitle("Ask")
        BlockCard(c, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Ask about your money in your own words", style = Type.say, color = c.on)
                Text("Your own ChatGPT answers, from the figures in this app. It uses the plan you already have.", style = Type.body, color = c.soft)
            }
        }
        ChatGptButton(onStart)
        Text("A short guide shows what gets sent before you sign in.", style = Type.small, color = Look.colors.quiet, modifier = Modifier.padding(horizontal = 6.dp))
    }
}

class AskActions(val onImport: () -> Unit, val onSignIn: () -> Unit, val onUsage: () -> Unit, val facts: () -> Pair<String, People>)

private val IDEAS = listOf("Where did my money go this month?", "What do I pay for every month?", "Did I spend more than last month?")
private val DEMO_IDEAS = listOf("Can I spend $80 this weekend?", "Which bills are coming up?", "How is my number worked out?")

@Composable
fun AskScreen(chat: Chat, demo: Boolean, hasMoney: Boolean, a: AskActions, modifier: Modifier) {
    val lines = chat.lines(demo)
    val coming = chat.coming
    val problem = chat.problem
    var text by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    fun send(q: String) {
        chat.ask(q, demo, a.facts)
        text = ""
    }
    val count = lines.size + (if (coming != null) 1 else 0) + (if (problem != null) 1 else 0)
    LaunchedEffect(count) { if (count > 0) list.scrollToItem(count) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyColumn(Modifier.weight(1f), list, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ScreenTitle("Ask")
                    if (demo) Text("Made-up numbers are on, so answers are about those.", style = Type.small, color = Look.colors.quiet)
                    if (lines.isEmpty() && !demo && !hasMoney) BlockCard(Look.colors.bill, Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Your transactions aren't in yet, so there is nothing to answer from.", style = Type.body, color = Look.colors.bill.on)
                            SmallButton("Import from Scotiabank", a.onImport, Look.colors.dark)
                        }
                    }
                    if (lines.isEmpty() && (demo || hasMoney)) {
                        Text("Type a question below, or tap one of these.", style = Type.body, color = Look.colors.quiet)
                        (if (demo) DEMO_IDEAS else IDEAS).forEach { idea ->
                            Text(
                                idea, style = Type.strong, color = Look.colors.income.on,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Look.colors.income.fill)
                                    .clickable(role = Role.Button) { send(idea) }.padding(horizontal = 18.dp, vertical = 14.dp),
                            )
                        }
                    }
                }
            }
            items(lines) { Bubble(it.mine, it.text) }
            if (coming != null) item { Bubble(false, coming.ifEmpty { "Thinking" }) }
            if (problem != null) item { ProblemCard(problem, a) { chat.again(demo, a.facts) } }
        }
        Composer(text, { text = it }, coming != null, { send(text) }, chat::stop)
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(ChatGptLogo, null, Modifier.size(20.dp), tint = Look.colors.quiet)
            Text("Using ChatGPT plan", style = Type.small, color = Look.colors.quiet, modifier = Modifier.weight(1f).padding(start = 6.dp))
            Text(
                "Manage usage", style = Type.small, color = Look.colors.onChosen,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = a.onUsage).padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun Bubble(mine: Boolean, text: String) {
    val paint = if (mine) Look.colors.main else Paint(Look.colors.card, Look.colors.ink, Look.colors.quiet)
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        BlockCard(paint, Modifier.padding(start = if (mine) 40.dp else 0.dp, end = if (mine) 0.dp else 24.dp).semantics { contentDescription = if (mine) "You asked" else "ChatGPT" }, corner = 22, padding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
            SelectionContainer { Text(if (mine) plain(text.replace("**", "")) else plain(text), style = Type.body, color = paint.on) }
        }
    }
}

@Composable
private fun ProblemCard(p: AiProblem, a: AskActions, onAgain: () -> Unit) {
    val c = Look.colors.bill
    BlockCard(c, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(p.why, style = Type.body, color = c.on)
            when (p.fix) {
                Fix.NONE -> Unit
                Fix.AGAIN -> SmallButton("Ask again", onAgain, Look.colors.dark)
                Fix.SIGN_IN -> SmallButton("Sign in again", a.onSignIn, Look.colors.dark)
                Fix.USAGE -> SmallButton("Manage usage", a.onUsage, Look.colors.dark)
            }
        }
    }
}

@Composable
private fun Composer(text: String, onText: (String) -> Unit, busy: Boolean, onSend: () -> Unit, onStop: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Look.colors.card).padding(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicTextField(
            text,
            { onText(it.take(2_000)) },
            Modifier.weight(1f).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 12.dp).semantics { contentDescription = "Your question" },
            textStyle = Type.body.copy(color = Look.colors.ink),
            cursorBrush = SolidColor(Look.colors.onChosen),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLines = 5,
            decorationBox = { field ->
                if (text.isEmpty()) Text("Ask about your money", style = Type.body, color = Look.colors.quiet)
                field()
            },
        )
        if (busy) IconButton(Icons.close, "Stop", onStop) else IconButton(Icons.up, "Send", { if (text.isNotBlank()) onSend() }, Look.colors.press)
    }
}

class ChatGptActions(val onSignIn: () -> Unit, val onUsage: () -> Unit, val onData: () -> Unit, val onSignOut: suspend () -> Boolean, val onOther: () -> Unit, val onForgetChat: () -> Unit, val secondLine: String, val onSecond: () -> Unit)

/** The ChatGPT page in Settings. */
@Composable
fun ChatGptScreen(s: SignIn, hasChat: Boolean, a: ChatGptActions) {
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    Sure(ask) { ask = null }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        note?.let { BlockCard(Look.colors.bill, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) { Text(it, style = Type.body, color = Look.colors.bill.on) } }
        if (s.refresh != null) {
            Text("Signed in" + (s.email?.let { " as $it" } ?: "") + ". Questions and update checks use your ChatGPT plan.", style = Type.body)
            Group { OpenRow("Double-check my transactions", a.secondLine, a.onSecond) }
            Group {
                OpenRow("Manage usage", "See it, or set a limit for this app, at ChatGPT", a.onUsage)
                OpenRow("ChatGPT's own privacy settings", "Whether your chats may help train it", a.onData)
            }
            Group {
                OpenRow(if (working) "Signing out" else "Sign out", "Your chat stays on this phone") {
                    if (!working) scope.launch {
                        working = true
                        note = if (a.onSignOut()) "You're signed out." else "You're signed out here. ChatGPT couldn't be told, so you can also disconnect BudgetCopilot in ChatGPT's settings."
                        working = false
                    }
                }
            }
        } else {
            Text("Use your ChatGPT plan to ask about your money, and to have each update read before you install it.", style = Type.body)
            ChatGptButton(a.onSignIn)
            Group { OpenRow("Double-check my transactions", a.secondLine, a.onSecond) }
            if (s.clientId != null) Group { OpenRow("Use a different account", s.email?.let { "Last time it was $it" }, a.onOther) }
        }
        if (hasChat) Group {
            OpenRow("Clear my chat", "It is only kept on this phone") {
                ask = Ask("Clear your chat?", "It can't be brought back. Your money and goals stay as they are.", "Clear it", "Keep it") {
                    a.onForgetChat()
                    note = "Your chat is cleared."
                }
            }
        }
    }
}
