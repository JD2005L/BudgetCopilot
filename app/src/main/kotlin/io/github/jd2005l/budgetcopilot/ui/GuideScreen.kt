package io.github.jd2005l.budgetcopilot.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import io.github.jd2005l.budgetcopilot.guide.CONTINUE_WITH_CHATGPT
import io.github.jd2005l.budgetcopilot.guide.Done
import io.github.jd2005l.budgetcopilot.guide.Guide
import io.github.jd2005l.budgetcopilot.guide.GuidePlace
import io.github.jd2005l.budgetcopilot.guide.Help
import io.github.jd2005l.budgetcopilot.guide.startAt

/**
 * Runs a [guide]. [onPlace] is told the step each time it changes, and null when the guide is
 * finished, so it can be picked up again after anything: Back, a phone call, the app being closed.
 */
@Composable
fun GuideScreen(activity: Activity, guide: Guide, kept: String?, onPlace: (GuidePlace?) -> Unit, onLeave: () -> Unit, onFinish: () -> Unit) {
    // One guide can start another, which must not inherit the step it was on.
    key(guide) { Steps(activity, guide, kept, onPlace, onLeave, onFinish) }
}

@Composable
private fun Steps(activity: Activity, guide: Guide, kept: String?, onPlace: (GuidePlace?) -> Unit, onLeave: () -> Unit, onFinish: () -> Unit) {
    val steps = remember(guide) { guide.steps.filter { it.id == kept || it.notNeeded?.invoke(activity) != true } }
    var at by remember(guide) { mutableIntStateOf(startAt(steps.map { it.id }, kept)) }
    var problem by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun next() {
        problem = null
        if (at < steps.lastIndex) at++ else {
            onPlace(null)
            onFinish()
        }
    }

    fun finish() {
        onPlace(null)
        onFinish()
    }

    LaunchedEffect(at) { onPlace(GuidePlace(guide.id, steps[at].id)) }
    LifecycleResumeEffect(at) {
        if (!working && steps[at].doneWhen?.invoke(activity) == true) next()
        onPauseOrDispose { }
    }
    BackHandler { if (at > 0 && !working) { problem = null; at-- } else onLeave() }

    Column(Modifier.fillMaxSize().background(Look.colors.ground).safeDrawingPadding().padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            StepLine(at, steps.size, Modifier.weight(1f))
            IconButton(Icons.close, "Leave for now. Your place is kept.", onLeave)
        }
        val motion = Look.motion
        AnimatedContent(
            at,
            Modifier.weight(1f),
            transitionSpec = {
                if (!motion) EnterTransition.None togetherWith ExitTransition.None
                else {
                    val way = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(260)) { it / 4 * way } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(260)) { -it / 4 * way } + fadeOut(tween(120)))
                }
            },
            label = "step",
        ) { i ->
            val step = steps[i]
            val picture = @Composable {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 350.dp).clip(RoundedCornerShape(32.dp)).background(step.block.paint().fill).padding(22.dp),
                    contentAlignment = Alignment.Center,
                ) { step.picture() }
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                if (!step.wordsFirst) picture()
                Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(step.say(), style = Type.say, modifier = Modifier.semantics { heading() })
                    step.more?.let { Text(it(), style = Type.body, color = Look.colors.quiet) }
                    problem?.let {
                        BlockCard(Look.colors.bill, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
                            Text(it, style = Type.body, color = Look.colors.bill.on)
                        }
                    }
                }
                if (step.wordsFirst) picture()
            }
        }
        val step = steps[at]
        Column(Modifier.padding(top = 12.dp, bottom = 8.dp)) {
            val press = {
                    problem = null
                    working = true
                    scope.launch {
                        val result = try {
                            step.act(activity)
                        } finally {
                            working = false
                        }
                        when (result) {
                            Done.Next -> next()
                            Done.Finish -> finish()
                            Done.Stay -> Unit
                            is Done.Problem -> problem = result.why
                        }
                    }
                    Unit
                }
            if (step.button() == CONTINUE_WITH_CHATGPT) ChatGptButton(press, enabled = !working)
            else BigButton(step.button(), press, enabled = !working)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                QuietButton("Help with this step", { help = true })
                step.skip?.let { QuietButton(it, {
                    if (!working) {
                        step.onSkip()
                        if (step.skipEnds) finish() else next()
                    }
                }) }
            }
        }
    }
    if (help) HelpSheet(steps[at].help) { help = false }
}

@Composable
private fun StepLine(at: Int, of: Int, modifier: Modifier) {
    Column(modifier.padding(end = 18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text("Step ${at + 1} of $of", style = Type.strong)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(of) {
                Box(
                    Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (it <= at) Look.colors.onChosen else Look.colors.line),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HelpSheet(help: Help, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Look.colors.card) {
        Column(
            Modifier.padding(horizontal = 24.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("What this step is for", style = Type.name)
            Text(help.whatFor, style = Type.body)
            Text("If it doesn't go to plan", style = Type.name, modifier = Modifier.padding(top = 10.dp))
            Text(help.ifStuck, style = Type.body)
            BigButton("Got it", onClose, Modifier.padding(vertical = 16.dp))
        }
    }
}
