package io.github.jd2005l.budgetcopilot.guide

import android.app.Activity
import androidx.compose.runtime.Composable

/**
 * The one pattern for anything that takes more than a tap: one sentence, one picture and one main
 * button per screen. Leaving is always safe, because the place is kept (see [GuidePlace]).
 */
class Guide(
    val id: String,
    /** Finishes "Pick up where you left off: ...". */
    val name: String,
    val steps: List<Step>,
)

class Step(
    val id: String,
    val block: Block,
    /** What to do, or what is true, in one sentence. */
    val say: () -> String,
    /** One more line, only if the sentence needs it. */
    val more: (() -> String)? = null,
    val picture: @Composable () -> Unit,
    /** What the main button says and does. */
    val button: () -> String,
    val act: suspend (Activity) -> Done = { Done.Next },
    /** A quiet way past the step, for anything that is a choice. */
    val skip: String? = null,
    val onSkip: () -> Unit = {},
    /** That way leaves the whole guide, because the rest only makes sense with a yes. */
    val skipEnds: Boolean = false,
    /** Checked whenever she comes back to the app: a true moves on without asking "did it work?". */
    val doneWhen: ((Activity) -> Boolean)? = null,
    /** True when the guide is opened means the step isn't needed at all and isn't counted. */
    val notNeeded: ((Activity) -> Boolean)? = null,
    /** For a picture taller than the screen: the words go above it. */
    val wordsFirst: Boolean = false,
    val help: Help,
)

/** "Help with this step". */
class Help(val whatFor: String, val ifStuck: String)

/** What a block is for. The colour set decides what it looks like. */
enum class Block { MAIN, BILL, IN, PRESS }

sealed interface Done {
    data object Next : Done

    /** The answer makes the steps after this one pointless. */
    data object Finish : Done

    /** Stay here: something else has to happen first, such as a phone setting she is now looking at. */
    data object Stay : Done

    /** Stay here and say [why]: what happened, that nothing is lost, and the one thing to do. */
    data class Problem(val why: String) : Done
}

/** Where a guide was left: step ids rather than numbers, so an update that adds a step can't lose it. */
data class GuidePlace(val guide: String, val step: String) {
    fun save() = "$guide/$step"

    companion object {
        fun read(saved: String?): GuidePlace? {
            val parts = saved?.split('/') ?: return null
            if (parts.size != 2 || parts.any { it.isBlank() }) return null
            return GuidePlace(parts[0], parts[1])
        }
    }
}

/** The step to open on: the kept one if it is still part of the guide, otherwise the first. */
fun startAt(steps: List<String>, kept: String?): Int = steps.indexOf(kept).coerceAtLeast(0)
