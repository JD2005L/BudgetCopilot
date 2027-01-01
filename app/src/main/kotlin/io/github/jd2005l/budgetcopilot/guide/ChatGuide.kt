package io.github.jd2005l.budgetcopilot.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.ai.ChatGpt
import io.github.jd2005l.budgetcopilot.ui.BlockCard
import io.github.jd2005l.budgetcopilot.ui.ChatGptLogo
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.Paint
import io.github.jd2005l.budgetcopilot.ui.Type

const val CHATGPT = "chatgpt"

@Composable
private fun ExamplePicture() {
    val c = Look.colors.main
    val card = Paint(Look.colors.card, Look.colors.ink, Look.colors.quiet)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BlockCard(Look.colors.income, Modifier.align(Alignment.End)) { Text("Can I spend $80 this weekend?", style = Type.strong, color = Look.colors.income.on) }
        BlockCard(card, Modifier.padding(end = 30.dp)) { Text("Yes. After it you'd have about $26 left until payday on Friday, with your bills already set aside.", style = Type.body, color = card.on) }
        Text("An example with made-up numbers", style = Type.small, color = c.soft)
    }
}

@Composable
private fun SentPicture() {
    val c = Look.colors.bill
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((what, sent) in listOf(
            "Your question" to true, "Balances, card plans, any overspending, savings goals, your TFSA and RESP, and the last four months of transactions: dates, shops and amounts" to true,
            "Names of people in your transfers" to false, "Account and card numbers" to false, "Your bank sign-in" to false,
        )) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(if (sent) Icons.check else Icons.close, if (sent) "Sent" else "Not sent", Modifier.size(28.dp), tint = c.on)
            Text(what, style = Type.lead, color = c.on)
        }
    }
}

/** Connecting someone's own ChatGPT: what it does, what it gets, then OpenAI's page. */
fun chatGptGuide(gpt: ChatGpt) = Guide(
    CHATGPT,
    "connecting ChatGPT",
    listOf(
        Step(
            "what",
            Block.MAIN,
            { "Ask about your money in your own words." },
            { "Your own ChatGPT answers. It can also read each app update and tell you what it does before you install it." },
            { ExamplePicture() },
            { "Next" },
            help = Help(
                "It uses the ChatGPT plan you already have, so there is nothing more to pay. Questions here count toward your plan's usual limits.",
                "This is a choice. Press the X to leave it, and the rest of the app works the same.",
            ),
        ),
        Step(
            "sent",
            Block.BILL,
            { "This is what ChatGPT gets when you ask." },
            { "It goes from your phone straight to OpenAI, and only when you send a question. The person who made this app sees none of it." },
            { SentPicture() },
            { "That's fine" },
            help = Help(
                "ChatGPT can only answer about your money if it can see the figures. Numbers with four or more digits in a row are taken out of the names first. An update check sends only this app's public source, never your money.",
                "Press the X if you'd rather not. Your own ChatGPT settings decide whether chats may help train it: look for Data controls there.",
            ),
        ),
        Step(
            "signin",
            Block.IN,
            { "Sign in to ChatGPT and allow BudgetCopilot." },
            { "ChatGPT's own page opens. Sign in the way you always do and allow what it asks. This app comes back by itself." },
            { Icon(ChatGptLogo, null, Modifier.size(170.dp), tint = Look.colors.income.on) },
            { CONTINUE_WITH_CHATGPT },
            act = { gpt.signIn(it) },
            doneWhen = { gpt.signedIn },
            notNeeded = { gpt.signedIn },
            help = Help(
                "The page belongs to OpenAI, and this app never sees your password there. It gets a key that works only for this app, and keeps it encrypted on this phone.",
                "If you close the page partway, press the button again for a fresh one. If it keeps choosing the wrong account, use Settings, ChatGPT, Use a different account.",
            ),
        ),
        Step(
            "ready",
            Block.MAIN,
            { "You're using your ChatGPT plan." },
            { "Questions and update checks count toward it. ChatGPT's settings show how much, and let you set a limit for this app. ChatGPT can be wrong, so check anything important." },
            { Icon(ChatGptLogo, null, Modifier.size(170.dp), tint = Look.colors.main.on) },
            { "Got it" },
            help = Help("It confirms that ChatGPT is connected.", "You can sign out at any time in Settings, under ChatGPT."),
        ),
    ),
)

/** The one button that has OpenAI's own look. */
const val CONTINUE_WITH_CHATGPT = "Continue with ChatGPT"
