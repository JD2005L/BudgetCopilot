package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay

/**
 * For what is typed: kept once the typing pauses, because every change goes over all of someone's money again. Leaving the page or
 * the app keeps it right away.
 */
@Composable
fun settling(): (() -> Unit) -> Unit {
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun now() {
        val keep = waiting ?: return
        waiting = null
        keep()
    }
    LaunchedEffect(waiting) {
        if (waiting == null) return@LaunchedEffect
        delay(600)
        now()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { now() }
    DisposableEffect(Unit) { onDispose { now() } }
    return { waiting = it }
}
