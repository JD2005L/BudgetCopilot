package io.github.jd2005l.budgetcopilot.update

import io.github.jd2005l.budgetcopilot.Notes
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import io.github.jd2005l.budgetcopilot.App
import io.github.jd2005l.budgetcopilot.BuildConfig
import io.github.jd2005l.budgetcopilot.Nudges
import io.github.jd2005l.budgetcopilot.Prefs
import io.github.jd2005l.budgetcopilot.guide.Done
import io.github.jd2005l.budgetcopilot.money.TfsaLimits
import io.github.jd2005l.budgetcopilot.quietFor

/**
 * The app updating itself from the public repository's releases. It only ever offers: [install] runs
 * from the Install button and nowhere else.
 */
class Updates(private val ctx: Context, private val prefs: Prefs) {
    private val folder = File(ctx.cacheDir, "updates")

    var ready by mutableStateOf<Release?>(null)
        private set

    /** 0 to 1 while downloading, then null. */
    var progress by mutableStateOf<Float?>(null)
        private set
    var looking by mutableStateOf(false)
        private set
    private var lastLook: Long? = null
    private var outcome: CompletableDeferred<Done>? = null

    /** Worth showing on the home screen: not on the day someone chose Later. */
    fun remind(today: LocalDate): Boolean = ready?.let { LaterRule.remind(prefs.updateLater, it.versionCode, today) } == true

    fun later() {
        ready?.let { prefs.updateLater = LaterRule.save(it.versionCode, LocalDate.now()) }
    }

    /** On opening, at most once an hour. */
    suspend fun lookOnOpening() {
        val now = SystemClock.elapsedRealtime()
        if (!prefs.lookForUpdates || lastLook?.let { now - it < 60 * 60_000L } == true) return
        look()
    }

    /** Says how it went, for the screen. */
    suspend fun look(): String {
        looking = true
        return try {
            val found = withContext(Dispatchers.IO) { GitHub.announcement() }
            lastLook = SystemClock.elapsedRealtime()
            lookForLimit()
            ready = found?.takeIf { isNewer(it, BuildConfig.VERSION_CODE) }
            ready?.let { "Version ${it.versionName} is ready" } ?: "You have the newest version"
        } catch (e: BadRelease) {
            e.message!!
        } catch (e: IOException) {
            Log.i(TAG, "couldn't look: ${e.javaClass.simpleName}")
            Notes.add("couldn't look for an update", e)
            "Couldn't check just now. It will try again tomorrow."
        } finally {
            looking = false
        }
    }

    /** Next year's TFSA limit, once a day until it is known. It asks whether or not someone has a TFSA, so that asking says nothing about them. */
    private suspend fun lookForLimit() {
        val today = LocalDate.now()
        if (TfsaLimits[today.year + 1] != null || prefs.limitsLooked == today.toString()) return
        try {
            withContext(Dispatchers.IO) { GitHub.limits() }?.let { prefs.tfsaLimits = TfsaLimits.learn(it) }
            prefs.limitsLooked = today.toString()
        } catch (e: IOException) {
            Log.i(TAG, "couldn't look for a limit: ${e.javaClass.simpleName}")
        }
    }

    fun mayInstall(): Boolean = ctx.packageManager.canRequestPackageInstalls()

    fun openInstallSetting(from: Context) = from.startActivity(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")),
    )

    /** Downloads, checks, and hands the file to Android's installer, which closes the app when it's done. */
    suspend fun install(): Done {
        val r = ready ?: return Done.Problem("There is no update to install right now.")
        if (progress != null) return Done.Stay
        progress = 0f
        val apk = File(folder, "update-${r.versionCode}.apk")
        return try {
            withContext(Dispatchers.IO) {
                folder.mkdirs()
                GitHub.download(r, apk) { progress = it }
                val own = identity(ctx.packageManager.getPackageInfo(ctx.packageName, IDENTITY))
                    ?: throw BadRelease("This app's own signature couldn't be read. Nothing was installed.")
                verifyApk(apk, r, own) { f -> ctx.packageManager.getPackageArchiveInfo(f.path, IDENTITY)?.let(::identity) }
                CompletableDeferred<Done>().also {
                    outcome = it
                    handOver(apk, r)
                }.await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: BadRelease) {
            Done.Problem(e.message!!)
        } catch (e: IOException) {
            Log.w(TAG, "update failed: ${e.javaClass.simpleName}")
            Notes.add("an update failed", e)
            Done.Problem("The download stopped partway. Nothing changed. Try again when you have a good connection.")
        } finally {
            progress = null
            outcome = null
            withContext(NonCancellable + Dispatchers.IO) { apk.delete() }
        }
    }

    internal fun installerSaid(what: Done) {
        outcome?.complete(what)
    }

    private fun identity(p: PackageInfo): ApkIdentity? {
        val certs = p.signingInfo?.apkContentsSigners?.takeIf { it.isNotEmpty() } ?: return null
        return ApkIdentity(p.packageName, PackageInfoCompat.getLongVersionCode(p), certs.map { it.toByteArray().sha256Hex() }.toSet())
    }

    private fun handOver(apk: File, r: Release) {
        val installer = ctx.packageManager.packageInstaller
        installer.mySessions.forEach { old -> runCatching { installer.abandonSession(old.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            setSize(r.size)
            // She has just pressed Install, so Android needn't ask the same thing again.
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { s ->
                s.openWrite("base.apk", 0, r.size).use { out ->
                    if (apk.inputStream().use { it.copyTo(out) } != r.size) throw IOException("the file changed")
                    s.fsync(out)
                }
                val answer = PendingIntent.getBroadcast(
                    ctx,
                    id,
                    Intent(ctx, InstallReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                s.commit(answer.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    fun scheduleDailyLook() {
        val work = WorkManager.getInstance(ctx)
        if (!prefs.lookForUpdates) {
            work.cancelUniqueWork(DAILY)
            return
        }
        val daily = PeriodicWorkRequestBuilder<DailyLook>(1, TimeUnit.DAYS)
            .setConstraints(ONLINE)
            .setInitialDelay(12, TimeUnit.HOURS)
            .build()
        work.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, daily)
    }

    companion object {
        private const val TAG = "Updates"
        private const val DAILY = "daily-update-look"
        private const val IDENTITY = PackageManager.GET_SIGNING_CERTIFICATES
    }
}

private val ONLINE = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

/** Once a day: one quiet notification per new version. It downloads and installs nothing. */
class DailyLook(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = App.instance
        if (!app.prefs.lookForUpdates) return Result.success()
        val quiet = quietFor(LocalDateTime.now())
        if (!quiet.isZero) {
            // Night: look again in the morning instead.
            val morning = OneTimeWorkRequestBuilder<DailyLook>().setInitialDelay(quiet).setConstraints(ONLINE).build()
            WorkManager.getInstance(app).enqueueUniqueWork("morning-update-look", ExistingWorkPolicy.KEEP, morning)
            return Result.success()
        }
        app.updates.look()
        val r = app.updates.ready ?: return Result.success()
        if (app.prefs.updateNudged != r.versionName) {
            Nudges.updateReady(app, r.versionName)
            app.prefs.updateNudged = r.versionName
        }
        return Result.success()
    }
}

/** How the install is going, from Android's installer. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val updates = App.instance.updates
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val ask = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                val shown = ask != null && runCatching { ctx.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
                if (!shown) updates.installerSaid(Done.Problem("Your phone didn't show its install question. Nothing changed. Try again."))
            }
            PackageInstaller.STATUS_SUCCESS -> updates.installerSaid(Done.Next)
            PackageInstaller.STATUS_FAILURE_ABORTED -> updates.installerSaid(Done.Problem("The update wasn't installed. Nothing changed."))
            PackageInstaller.STATUS_FAILURE_STORAGE -> updates.installerSaid(Done.Problem("Your phone is too full for the update. Nothing changed. Free some space, then try again."))
            else -> updates.installerSaid(Done.Problem("Your phone couldn't install the update. The version you have still works."))
        }
    }
}

/** The new version is in, which closed the app: one tap brings it back. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) Nudges.updated(ctx)
    }
}
