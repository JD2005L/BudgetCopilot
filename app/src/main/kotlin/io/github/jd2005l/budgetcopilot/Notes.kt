package io.github.jd2005l.budgetcopilot

import android.content.Context
import android.os.Build
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * What went wrong in the app, and when, so that it can be fixed without anyone seeing someone's money. Only fixed words, counts and
 * the names of parts of the program go in. What an error says about itself stays out, because it could quote something.
 */
object Notes {
    private const val MOST = 300
    private var file: File? = null

    /** Also notes what the app stopped on, and then lets Android do what it always does. */
    fun start(ctx: Context) {
        file = File(ctx.filesDir, "notes.txt")
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { add(trace(e)) }
            before?.uncaughtException(t, e)
        }
    }

    @Synchronized
    fun add(what: String) {
        val f = file ?: return
        try {
            val lines = (if (f.exists()) f.readLines() else emptyList()) + "${LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).toString().replace('T', ' ')} ${BuildConfig.VERSION_NAME}: $what".lines()
            f.writeText(lines.takeLast(MOST).joinToString("\n", postfix = "\n"))
        } catch (_: IOException) {
            // A note isn't worth more trouble.
        }
    }

    fun add(what: String, e: Throwable) = add("$what: ${e.javaClass.simpleName}")

    @Synchronized
    fun read(): String = "BudgetCopilot ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MODEL}\n\n" +
        (file?.takeIf { it.exists() }?.runCatching { readText().trim() }?.getOrNull()?.ifBlank { null } ?: "Nothing went wrong so far.")

    @Synchronized
    fun clear() {
        file?.delete()
    }

    /** Where it happened, without what it said. */
    internal fun trace(e: Throwable): String = buildList {
        add("the app stopped")
        generateSequence(e) { it.cause.takeIf { c -> c !== it } }.take(4).forEach { c ->
            add("  ${c.javaClass.name}")
            c.stackTrace.take(14).forEach { add("    at ${it.className}.${it.methodName}:${it.lineNumber}") }
        }
    }.joinToString("\n")
}
