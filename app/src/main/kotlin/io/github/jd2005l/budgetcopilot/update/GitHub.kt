package io.github.jd2005l.budgetcopilot.update

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The public repository: where updates come from and where each one can be read. */
object GitHub {
    const val REPOSITORY = "https://github.com/JD2005L/BudgetCopilot"

    fun announcementUrl() = "$REPOSITORY/releases/latest/download/release.json"
    fun apkUrl(r: Release) = "$REPOSITORY/releases/download/v${r.versionName}/BudgetCopilot.apk"

    /** Every line of source that differs between two versions. */
    fun changesUrl(from: String, to: String) = "$REPOSITORY/compare/v$from...v$to"

    /** The same, as plain text, up to the exact commit a release was built from. Null when it isn't there. */
    fun changes(from: String, commit: String): String? = get("$REPOSITORY/compare/${if (from == FIRST) from else "v$from"}...$commit.diff") { c ->
        val bytes = c.inputStream.use { it.readNBytes(MAX_CHANGES + 1) }
        if (bytes.size > MAX_CHANGES) throw IOException("too many changes")
        bytes.decodeToString()
    }

    /** All the source of one version: what came since the very first commit, and the few files that are still as they were then. */
    fun everything(version: String): String? = changes(FIRST, "v$version")?.let { all ->
        all + SINCE_THEN.filter { "diff --git a/$it " !in all }.joinToString("") { path ->
            val text = get("$REPOSITORY/raw/v$version/$path") { c -> c.inputStream.use { it.readNBytes(MAX_CHANGES) }.decodeToString() } ?: throw IOException("not there")
            "diff --git a/$path b/$path\n" + text.trimEnd().lines().joinToString("") { "+$it\n" }
        }
    }

    /** Null when nothing has been published yet. */
    fun announcement(): Release? = get(announcementUrl()) { c ->
        val bytes = c.inputStream.use { it.readNBytes(MAX_ANNOUNCEMENT + 1) }
        if (bytes.size > MAX_ANNOUNCEMENT) throw BadRelease("The update information isn't valid.")
        parseRelease(bytes.decodeToString())
    }

    /** The yearly TFSA limits, as copied from the CRA's table. A public list, the same for everyone. Null when it isn't there. */
    fun limits(): String? = get("$REPOSITORY/raw/main/limits/tfsa.txt") { c ->
        val bytes = c.inputStream.use { it.readNBytes(MAX_ANNOUNCEMENT + 1) }
        if (bytes.size > MAX_ANNOUNCEMENT) null else bytes.decodeToString()
    }

    /** The APK into [file], giving up past the announced size. [progress] is 0 to 1. */
    fun download(r: Release, file: File, progress: (Float) -> Unit) {
        get(apkUrl(r)) { c ->
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > r.size) throw BadRelease("The download is the wrong size. Nothing was installed, and the version you have still works.")
                        out.write(buf, 0, n)
                        progress(total.toFloat() / r.size)
                    }
                }
            }
        } ?: throw IOException("not there")
    }

    private fun <T> get(address: String, read: (HttpURLConnection) -> T): T? {
        var url = URL(address)
        repeat(5) {
            if (!allowed(url)) throw IOException("unexpected address")
            val c = url.openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 15_000
                c.readTimeout = 30_000
                c.setRequestProperty("User-Agent", "BudgetCopilot")
                when (val code = c.responseCode) {
                    200 -> return read(c)
                    404 -> return null
                    301, 302, 303, 307, 308 -> url = URL(url, c.getHeaderField("Location") ?: throw IOException("lost"))
                    else -> throw IOException("status $code")
                }
            } finally {
                c.disconnect()
            }
        }
        throw IOException("too many redirects")
    }

    /** GitHub and the host it keeps release files on, https only. Checked again at every redirect. */
    fun allowed(url: URL): Boolean =
        url.protocol == "https" && (url.host == "github.com" || url.host.endsWith(".githubusercontent.com"))

    private const val FIRST = "7c066313b1dfcdde4228f942152d9d17e8c68711"
    private val SINCE_THEN = listOf(
        "tools/permissions.txt", "tools/signer.txt", "app/src/main/res/xml/data_extraction_rules.xml", "app/src/main/kotlin/io/github/jd2005l/budgetcopilot/lock/Lock.kt", "build.gradle.kts", "settings.gradle.kts",
        "gradle.properties", "money/build.gradle.kts", "app/proguard-rules.pro", "gradle/wrapper/gradle-wrapper.properties", "app/src/main/kotlin/io/github/jd2005l/budgetcopilot/ui/Icons.kt",
    )
    private const val MAX_CHANGES = 16 * 1024 * 1024
    private const val MAX_ANNOUNCEMENT = 64 * 1024
}
