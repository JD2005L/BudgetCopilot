package io.github.jd2005l.budgetcopilot.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.jd2005l.budgetcopilot.App
import io.github.jd2005l.budgetcopilot.Notes
import io.github.jd2005l.budgetcopilot.Prefs
import io.github.jd2005l.budgetcopilot.Sealed
import io.github.jd2005l.budgetcopilot.ai.Chat
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.guide.Done
import io.github.jd2005l.budgetcopilot.lock.Lock
import io.github.jd2005l.budgetcopilot.lock.phoneHasLock
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** Where the backup is kept and the code that opens it. Encrypted on this phone like everything else. */
@Serializable
data class BackupPlace(
    val code: String = "",
    /** Null while it is still being set up. */
    val file: String? = null,
    /** The app the file is in, such as Drive, and what the file is called there. */
    val app: String = "",
    val name: String = "",
    val saved: Long? = null,
    /** The last time it couldn't be saved, if that was after the last time it could. */
    val failed: Long? = null,
    /** True from just before the file is written until it has been read back. Still true later means that was cut off. */
    val writing: Boolean = false,
    /** What is in the file, in short, so that it's only written when something changed. */
    val holds: String? = null,
    /** The last time the file was opened again without having been written first, so on a later day than it was sent. */
    val checked: Long? = null,
    /** Someone brought the code back from where they keep it. */
    val proven: Boolean = false,
)

/**
 * The backup: one file, encrypted before it leaves the app, in a place someone picks in Android's own file picker. Google Drive is
 * one of those places. The app never signs in to Drive and can reach only this one file.
 */
class Backups(private val ctx: Context, private val prefs: Prefs, private val money: () -> Money, private val chat: () -> Chat, private val has: () -> Set<Had>) {
    private val sealed = Sealed(ctx, "backup", BackupPlace.serializer())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val one = Mutex()

    /** What is being written, encrypted like the file itself, until it is known to have arrived. */
    private val next = File(ctx.filesDir, "backup-next")

    var place by mutableStateOf(sealed.read())
        private set

    /** What went wrong the last time a place or a file was picked, in words for the screen. */
    var trouble by mutableStateOf<String?>(null)
        private set

    /** A backup that was picked and waits for its code. */
    var found by mutableStateOf<Found?>(null)
        private set
    var working by mutableStateOf(false)
        private set

    /** What the last backup that was brought back had turned on, and isn't on here yet. */
    val again: List<Had> get() = prefs.again?.split(",").orEmpty().mapNotNull { n -> Had.entries.find { it.name == n } }.filter { it !in has() }

    /** Asked about: on again or not, that is their choice. */
    fun asked(h: Had) {
        prefs.again = prefs.again?.split(",").orEmpty().filter { it != h.name }.joinToString(",").ifEmpty { null }
    }

    val on get() = place?.file != null

    /** Nobody has chosen yet. The app keeps asking until they do. */
    val open get() = !on && !prefs.noBackup
    val refused get() = !on && prefs.noBackup

    fun refuse() {
        prefs.noBackup = true
    }

    /** The file there was when the setup was opened, to tell when a new one has been picked. */
    var before: String? = null
        private set

    /** A guide starts from the top: what was picked for an earlier one is forgotten. */
    fun fresh() {
        before = place?.file
        found = null
        inside = null
        trouble = null
    }

    /** Not saved for three days, although it tried. */
    fun stale() = place?.run { failed != null && failed - maxOf(saved ?: 0, checked ?: 0) > 3 * 24 * 60 * 60_000L } == true

    class Found(val uri: Uri, val bytes: ByteArray)

    /** What [found] turned out to hold, once its code was there. */
    var inside by mutableStateOf<Backup?>(null)
        private set

    /** Opens [found] and changes nothing yet. */
    suspend fun unlock(code: String): Done {
        val f = found ?: return Done.Problem("Go back and pick the backup first.")
        return trying { inside = withContext(Dispatchers.Default) { open(f.bytes, code) } }
    }

    /** True when [typed] is the code, or its last group. It is remembered, and then not asked about again. */
    fun prove(typed: String): Boolean {
        val p = place ?: return false
        val right = Code.read(typed) == p.code || Code.clean(typed) == p.code.takeLast(5)
        if (right) keep(p.copy(proven = true))
        return right
    }

    /** The guide has said what went wrong. */
    fun heard() {
        trouble = null
    }

    private fun keep(p: BackupPlace?) {
        if (p == null) sealed.delete() else sealed.write(p)
        place = p
    }

    /** The code for a new backup. It stays the same if the setup is left and picked up again. */
    fun code(): String = place?.code?.ifEmpty { null } ?: Code.make().also { keep(BackupPlace(it)) }

    /** The picked place gets the first backup, which is then read back and opened, so that "it's on" is known to be true. */
    fun begin(uri: Uri): Deferred<Done> = scope.async {
        trying {
            val r = ctx.contentResolver
            r.takePersistableUriPermission(uri, BOTH)
            val old = place?.file?.takeIf { it != uri.toString() }
            val next = BackupPlace(code(), uri.toString(), appOf(uri), nameOf(uri), proven = place?.proven == true)
            withContext(Dispatchers.IO) {
                write(uri, seal(whole(), next.code))
                open(read(uri), next.code)
            }
            keep(next.copy(saved = System.currentTimeMillis()))
            prefs.noBackup = false
            old?.let { release(Uri.parse(it)) }
            daily(anew = true)
        }
    }

    /** A picked file that might be a backup. */
    fun look(uri: Uri): Deferred<Done> = scope.async {
        trying {
            val bytes = withContext(Dispatchers.IO) { read(uri) }
            if (!isBackup(bytes)) throw BadBackup("That file isn't a BudgetCopilot backup. Nothing was changed. Pick another one.")
            // Allowed to keep it, the new phone goes on with the same file.
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, BOTH) }
            found = Found(uri, bytes)
            inside = null
        }
    }

    /** Puts everything from [found] in the place of what is in the app now. */
    suspend fun restore(code: String, made: Long? = null): Done {
        val f = found ?: return Done.Problem("Go back and pick the backup first.")
        return trying {
            val b = withContext(Dispatchers.Default) { open(f.bytes, code) }.let { all -> all.older.find { it.made == made } ?: all }
            money().replace(b.money)
            b.talk?.let(chat()::restore)
            // They just showed who they are, with the code.
            Lock.unlocked()
            prefs.restore(b, phoneHasLock(ctx))
            prefs.again = b.had.joinToString(",") { it.name }.ifEmpty { null }
            val mine = ctx.contentResolver.persistedUriPermissions.any { it.uri == f.uri && it.isWritePermission }
            keep(BackupPlace(code, f.uri.toString().takeIf { mine }, appOf(f.uri), nameOf(f.uri), b.made, proven = true))
            daily(anew = true)
            found = null
            inside = null
        }
    }

    private suspend fun trying(how: suspend () -> Unit): Done {
        working = true
        trouble = null
        val why = try {
            one.withLock { how() }
            null
        } catch (e: BadBackup) {
            e.message
        } catch (e: IOException) {
            say(e)
        } catch (e: SecurityException) {
            say(e)
        } catch (e: IllegalStateException) {
            say(e)
        } catch (e: IllegalArgumentException) {
            say(e)
        } catch (e: UnsupportedOperationException) {
            say(e)
        } finally {
            working = false
        }
        trouble = why
        return if (why == null) Done.Next else Done.Problem(why)
    }

    private fun say(e: Exception): String {
        Log.w(TAG, "couldn't reach the backup: ${e.javaClass.simpleName}")
        Notes.add("couldn't reach the backup", e)
        return "That place didn't answer. Nothing in the app changed. Check your connection and try again, or pick another place."
    }

    /** Something changed: save it once things have been quiet for a minute. */
    fun changed() {
        if (on) later(1)
    }

    /**
     * Once a day, at night, also when nothing was imported: it takes in changed settings, and notices when the file is gone from its
     * place. A plan that is already there stays as it is, except [anew]: another place may wait for something else.
     */
    fun daily(anew: Boolean = false) {
        val work = WorkManager.getInstance(ctx)
        if (!on) {
            work.cancelUniqueWork(DAILY)
            return
        }
        // The app was stopped halfway through the last one: put it right now.
        if (place?.writing == true) later(0)
        val each = PeriodicWorkRequestBuilder<SaveBackup>(1, TimeUnit.DAYS)
            .setInitialDelay(untilNight(LocalDateTime.now()))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (place?.app == PHONE) NetworkType.NOT_REQUIRED else NetworkType.CONNECTED).build())
            .build()
        work.enqueueUniquePeriodicWork(DAILY, if (anew) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP, each)
    }

    fun later(minutes: Long) = WorkManager.getInstance(ctx).enqueueUniqueWork(
        "backup", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<SaveBackup>().setInitialDelay(minutes, TimeUnit.MINUTES).build(),
    )

    /** True when the file is as new as the app. */
    suspend fun save(): Boolean {
        val p = place ?: return true
        val uri = p.file?.let(Uri::parse) ?: return true
        // Nothing in the app is never worth more than what the file has.
        if (money().data.isEmpty || money().stuck) return true
        val all = whole()
        val holds = brief(all)
        // Writing empties the file first, so it is left alone while it is good and nothing changed.
        var wrote = true
        val well = trying {
            withContext(Dispatchers.IO) {
                if (!p.writing && p.holds == holds && opens(uri, p.code)) {
                    wrote = false
                    return@withContext
                }
                keep(p.copy(writing = true))
                // What the file had until now becomes one of the earlier days. If that was cut off, [next] still has it whole.
                val was = try {
                    open(read(uri), p.code)
                } catch (_: BadBackup) {
                    runCatching { open(next.readBytes(), p.code) }.getOrNull()
                }
                val bytes = seal(if (was == null) all else all.copy(older = olderOf(was, Instant.now(), ZoneId.systemDefault(), also = was.made > (p.saved ?: 0))), p.code)
                next.writeBytes(bytes)
                write(uri, bytes)
                if (!opens(uri, p.code)) {
                    write(uri, bytes)
                    if (!opens(uri, p.code)) throw IOException("not whole")
                }
                next.delete()
            }
        } == Done.Next
        trouble = null
        // It may have been turned off while this was busy.
        if (place?.file == p.file) keep(if (well && !wrote) p.copy(checked = System.currentTimeMillis(), failed = null) else if (well) p.copy(saved = System.currentTimeMillis(), failed = null, writing = false, holds = holds) else (place ?: p).copy(failed = System.currentTimeMillis()))
        return well
    }

    /** Stops, and with [delete] also removes the file. False when it couldn't be removed. */
    suspend fun stop(delete: Boolean): Boolean {
        WorkManager.getInstance(ctx).run {
            cancelUniqueWork("backup")
            cancelUniqueWork(DAILY)
        }
        val uri = place?.file?.let(Uri::parse)
        val gone = uri == null || !delete || withContext(Dispatchers.IO) {
            runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, uri) }.getOrDefault(false)
        }
        uri?.let(::release)
        next.delete()
        keep(null)
        prefs.noBackup = true
        return gone
    }

    private fun release(uri: Uri) {
        runCatching { ctx.contentResolver.releasePersistableUriPermission(uri, BOTH) }
    }

    private fun whole() = Backup(made = System.currentTimeMillis(), money = money().data.copy(draft = null), switches = prefs.switches(), choices = prefs.choices(), talk = chat().talk, had = has())

    private fun opens(uri: Uri, code: String): Boolean = try {
        open(read(uri), code)
        true
    } catch (_: BadBackup) {
        false
    }

    private fun write(uri: Uri, bytes: ByteArray) {
        // "t" empties the file first: a shorter backup would otherwise keep the end of the longer one.
        (ctx.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("no file")).use { it.write(bytes) }
    }

    private fun read(uri: Uri): ByteArray = (ctx.contentResolver.openInputStream(uri) ?: throw IOException("no file")).use {
        val bytes = it.readNBytes(MOST + 1)
        if (bytes.size > MOST) throw BadBackup("That file isn't a BudgetCopilot backup. Nothing was changed. Pick another one.")
        bytes
    }

    private fun nameOf(uri: Uri): String =
        runCatching { ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: FILE_NAME

    private fun appOf(uri: Uri): String = when (uri.authority) {
        "com.google.android.apps.docs.storage" -> "Google Drive"
        "com.android.providers.downloads.documents", "com.android.externalstorage.documents" -> PHONE
        else -> runCatching { ctx.packageManager.run { resolveContentProvider(uri.authority!!, 0)!!.applicationInfo.loadLabel(this).toString() } }.getOrDefault("the place you picked")
    }

    companion object {
        private const val TAG = "Backups"
        private const val DAILY = "daily-backup"
        private const val MOST = 32 * 1024 * 1024
        private const val BOTH = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        const val FILE_NAME = "BudgetCopilot backup.bcb"

        /** It would be lost along with the phone. */
        const val PHONE = "this phone"
    }
}

/** From now until the next 3 in the morning. */
internal fun untilNight(now: LocalDateTime): Duration {
    val night = now.toLocalDate().atTime(LocalTime.of(3, 0))
    return Duration.between(now, if (night > now) night else night.plusDays(1))
}

/** Saves the backup, every day and after a change. When the place doesn't answer it tries again, less and less often. */
class SaveBackup(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result =
        if (App.instance.backups.save()) Result.success() else if (runAttemptCount < 8) Result.retry() else Result.failure()
}
