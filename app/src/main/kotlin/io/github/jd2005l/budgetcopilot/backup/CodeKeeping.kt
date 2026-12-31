package io.github.jd2005l.budgetcopilot.backup

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.credentials.CreateCredentialException
import android.credentials.CreateCredentialRequest
import android.credentials.CreateCredentialResponse
import android.credentials.CredentialManager
import android.credentials.CredentialOption
import android.credentials.GetCredentialException
import android.credentials.GetCredentialRequest
import android.credentials.GetCredentialResponse
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import android.os.ParcelFileDescriptor
import android.os.PersistableBundle
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.util.Log
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

private const val WHO = "BudgetCopilot backup"

/** How it went, in words for the screen. Null words mean it was only closed. */
class Kept(val done: Boolean, val words: String?)

/** The names Android's password managers agree on. They come from androidx.credentials, which would bring much more along. */
private const val PASSWORD = "android.credentials.TYPE_PASSWORD_CREDENTIAL"
private const val KEY_ID = "androidx.credentials.BUNDLE_KEY_ID"
private const val KEY_PASSWORD = "androidx.credentials.BUNDLE_KEY_PASSWORD"
private const val KEY_SHOWN = "androidx.credentials.BUNDLE_KEY_REQUEST_DISPLAY_INFO"
private const val KEY_USER = "androidx.credentials.BUNDLE_KEY_USER_ID"

private const val NO_MANAGER = "Your phone has no password manager that can take it. Print it or copy it instead."

/** Android's own "Save password?" question, answered by whichever password manager the phone uses. */
suspend fun keepInPasswords(activity: Activity, code: String): Kept {
    if (Build.VERSION.SDK_INT < 34) return Kept(false, NO_MANAGER)
    val manager = activity.getSystemService(CredentialManager::class.java) ?: return Kept(false, NO_MANAGER)
    val data = Bundle().apply {
        putString(KEY_ID, WHO)
        putString(KEY_PASSWORD, Code.show(code))
        putBundle(KEY_SHOWN, Bundle().apply { putCharSequence(KEY_USER, WHO) })
    }
    val ask = CreateCredentialRequest.Builder(PASSWORD, data, Bundle()).setAlwaysSendAppInfoToProvider(true).build()
    return suspendCancellableCoroutine { done ->
        val cancel = CancellationSignal()
        done.invokeOnCancellation { cancel.cancel() }
        manager.createCredential(activity, ask, cancel, activity.mainExecutor, object : OutcomeReceiver<CreateCredentialResponse, CreateCredentialException> {
            override fun onResult(result: CreateCredentialResponse) = done.resume(Kept(true, "Your password manager has it."))
            override fun onError(e: CreateCredentialException) {
                Log.i("CodeKeeping", "not saved: ${e.type}")
                done.resume(Kept(false, if (e.type == CreateCredentialException.TYPE_USER_CANCELED) null else NO_MANAGER))
            }
        })
    }
}

/** The code back from the password manager, or null. */
suspend fun codeFromPasswords(activity: Activity): String? {
    if (Build.VERSION.SDK_INT < 34) return null
    val manager = activity.getSystemService(CredentialManager::class.java) ?: return null
    val ask = GetCredentialRequest.Builder(Bundle()).addCredentialOption(CredentialOption.Builder(PASSWORD, Bundle(), Bundle()).build()).build()
    return suspendCancellableCoroutine { done ->
        val cancel = CancellationSignal()
        done.invokeOnCancellation { cancel.cancel() }
        manager.getCredential(activity, ask, cancel, activity.mainExecutor, object : OutcomeReceiver<GetCredentialResponse, GetCredentialException> {
            override fun onResult(result: GetCredentialResponse) = done.resume(result.credential.data.getString(KEY_PASSWORD))
            override fun onError(e: GetCredentialException) {
                Log.i("CodeKeeping", "nothing there: ${e.type}")
                done.resume(null)
            }
        })
    }
}

/** On the clipboard, marked so that Android doesn't show it in the little preview. */
fun copyCode(ctx: Context, code: String) {
    val clip = ClipData.newPlainText(WHO, Code.show(code))
    clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

/** One page with the code and what to do with it. Android's print screen can also save it as a PDF. */
fun printCode(activity: Activity, code: String) {
    activity.getSystemService(PrintManager::class.java).print("BudgetCopilot recovery code", CodePage(activity, code), null)
}

private class CodePage(private val ctx: Context, private val code: String) : PrintDocumentAdapter() {
    private var how: PrintAttributes? = null

    override fun onLayout(old: PrintAttributes?, new: PrintAttributes, cancel: CancellationSignal, done: LayoutResultCallback, extras: Bundle?) {
        how = new
        done.onLayoutFinished(PrintDocumentInfo.Builder("BudgetCopilot recovery code.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(1).build(), new != old)
    }

    override fun onWrite(pages: Array<out PageRange>, to: ParcelFileDescriptor, cancel: CancellationSignal, done: WriteResultCallback) {
        val pdf = PrintedPdfDocument(ctx, how!!)
        try {
            val page = pdf.startPage(0)
            val left = page.info.contentRect.left + 40f
            fun line(text: String, y: Float, size: Float, face: Typeface = Typeface.DEFAULT) =
                page.canvas.drawText(text, left, page.info.contentRect.top + y, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = face })
            line("BudgetCopilot recovery code", 70f, 22f, Typeface.DEFAULT_BOLD)
            line(Code.show(code), 125f, 22f, Typeface.create(Typeface.MONOSPACE, Typeface.BOLD))
            listOf(
                "This code opens your backup. Nobody else has it, and nobody can make a new one.",
                "Keep this page somewhere safe, away from your phone.",
                "",
                "On a new phone:",
                "1. Install BudgetCopilot from github.com/JD2005L/BudgetCopilot",
                "2. Press I have a backup, and pick your backup file.",
                "3. Type this code. Big or small letters and the dashes don't matter.",
            ).forEachIndexed { i, t -> line(t, 170f + i * 20, 12f) }
            pdf.finishPage(page)
            FileOutputStream(to.fileDescriptor).use(pdf::writeTo)
            done.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: IOException) {
            done.onWriteFailed(null)
            Log.w("CodeKeeping", "couldn't print: ${e.javaClass.simpleName}")
        } finally {
            pdf.close()
        }
    }
}
