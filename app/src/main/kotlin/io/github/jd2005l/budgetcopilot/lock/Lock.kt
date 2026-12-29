package io.github.jd2005l.budgetcopilot.lock

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Leaving for less than this, to copy a code or check a message, doesn't ask again. */
const val GRACE_MS = 60_000L

fun stillOpen(leftAt: Long?, now: Long): Boolean = leftAt == null || now - leftAt < GRACE_MS

/** Whether the app has been unlocked since it was opened. Lives only in memory, so a restart locks. */
object Lock {
    var open by mutableStateOf(false)
        private set
    private var leftAt: Long? = null

    fun unlocked() {
        open = true
        leftAt = null
    }

    fun left() {
        leftAt = SystemClock.elapsedRealtime()
    }

    fun cameBack() {
        if (!stillOpen(leftAt, SystemClock.elapsedRealtime())) open = false
        leftAt = null
    }
}

/** The phone itself has a PIN, pattern or password; without one there is nothing to unlock with. */
fun phoneHasLock(ctx: Context): Boolean = ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure

/** Android's own fingerprint, face or PIN question. The app only learns yes or no. */
suspend fun confirmItsYou(activity: Activity, title: String): Boolean = suspendCancellableCoroutine { done ->
    val cancel = CancellationSignal()
    done.invokeOnCancellation { cancel.cancel() }
    BiometricPrompt.Builder(activity)
        .setTitle(title)
        .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
        .setConfirmationRequired(false)
        .build()
        .authenticate(cancel, activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (done.isActive) done.resume(true)
            }

            override fun onAuthenticationError(code: Int, message: CharSequence) {
                if (done.isActive) done.resume(false)
            }
        })
}
