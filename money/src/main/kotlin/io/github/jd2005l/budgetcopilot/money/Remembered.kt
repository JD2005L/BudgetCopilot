package io.github.jd2005l.budgetcopilot.money

/**
 * The last few results, by the very same input. The same questions are asked about the same transactions many times for one screen,
 * and with years of them that adds up. Nothing in here outlives the app, and a change makes a new list, so an old answer is never used for it.
 */
class Remembered<T : Any>(private val most: Int) {
    private class Kept<T>(val from: List<Any?>, val what: T)

    private val kept = ArrayDeque<Kept<T>>()

    /** Lists and other objects in [from] have to be the same ones, not only equal. Numbers, words and choices are compared by what they say. */
    fun of(vararg from: Any?, work: () -> T): T {
        val key = from.toList()
        synchronized(kept) {
            val i = kept.indexOfFirst { same(it.from, key) }
            if (i >= 0) return kept.removeAt(i).also(kept::addFirst).what
        }
        val what = work()
        synchronized(kept) {
            kept.addFirst(Kept(key, what))
            while (kept.size > most) kept.removeLast()
        }
        return what
    }

    private fun same(a: List<Any?>, b: List<Any?>) = a.size == b.size && a.indices.all { i -> a[i] === b[i] || (a[i] is Enum<*> || a[i] is Number || a[i] is Boolean || a[i] is String) && a[i] == b[i] }
}

/** Something worked out from a name alone, which doesn't change. */
internal class ByName<T : Any>(private val work: (String) -> T) {
    private val known = java.util.concurrent.ConcurrentHashMap<String, T>()

    operator fun get(name: String): T = known[name] ?: work(name).also {
        if (known.size > 20_000) known.clear()
        known[name] = it
    }
}
