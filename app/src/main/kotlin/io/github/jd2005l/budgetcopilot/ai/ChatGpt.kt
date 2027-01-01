package io.github.jd2005l.budgetcopilot.ai

import io.github.jd2005l.budgetcopilot.Notes
import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Binder
import android.os.IBinder
import android.util.Log
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import io.github.jd2005l.budgetcopilot.BuildConfig
import io.github.jd2005l.budgetcopilot.Sealed
import io.github.jd2005l.budgetcopilot.bank.Visit
import io.github.jd2005l.budgetcopilot.guide.Done
import io.github.jd2005l.budgetcopilot.ui.Colours
import java.io.IOException
import java.net.BindException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** The sign-in, kept in an encrypted file. [host] and [clientId] stay after signing out, as OpenAI asks. */
@Serializable
data class SignIn(
    val host: String = "urn:uuid:${UUID.randomUUID()}",
    val clientId: String? = null,
    val subject: String? = null,
    val email: String? = null,
    val access: String? = null,
    val refresh: String? = null,
    val id: String? = null,
    val until: Long = 0,
    /** Signed in, but using the plan was turned down on OpenAI's page: ask about it again next time. */
    val declined: Boolean = false,
)

/** Does nothing. Chrome connects to it while the sign-in page is open, so that Android doesn't pause this app. */
class KeepAlive : Service() {
    override fun onBind(intent: Intent): IBinder = Binder()
}

/**
 * Someone's own ChatGPT, used with their own plan. They sign in on OpenAI's page, never in this app,
 * and requests go from the phone straight to OpenAI.
 */
class ChatGpt(private val ctx: Context, private val colours: () -> Colours) {
    private val file = Sealed(ctx, "chatgpt", SignIn.serializer())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val turn = Mutex()
    private var running: Deferred<Done>? = null
    private var listening: ServerSocket? = null
    private var model: String? = null

    var saved by mutableStateOf(file.read() ?: SignIn().also(file::write))
        private set

    val signedIn get() = saved.refresh != null
    val knowsAccount get() = saved.clientId != null

    private fun save(s: SignIn) {
        file.write(s)
        saved = s
    }

    /**
     * Opens OpenAI's page and waits for it to answer at this phone's own address, 127.0.0.1, which
     * nothing outside the phone can reach. It carries on if the screen that asked goes away.
     */
    suspend fun signIn(activity: Activity): Done {
        if (signedIn) return Done.Next
        // Pressed again: the page was closed, so start over with a fresh one.
        running?.takeIf { it.isActive }?.let {
            listening?.close()
            it.cancel()
        }
        val (door, attempt) = withContext(Dispatchers.IO) {
            val here = InetAddress.getByName("127.0.0.1")
            val socket = try {
                ServerSocket(PORT, 5, here)
            } catch (_: BindException) {
                ServerSocket(0, 5, here)
            }
            socket to Attempt("http://127.0.0.1:${socket.localPort}/auth/callback", saved.clientId)
        }
        listening = door
        openPage(activity, signInUrl(ISSUER, attempt, saved.host, saved.id, saved.email, saved.declined))
        val job = scope.async { finish(door, attempt) }
        running = job
        return try {
            job.await()
        } catch (e: CancellationException) {
            if (job.isCancelled) Done.Stay else throw e
        }
    }

    /** Back in the app with the page closed and nothing heard: the wait is over. */
    fun cameBack() {
        val door = listening?.takeIf { !it.isClosed } ?: return
        scope.launch {
            delay(3_000)
            door.close()
        }
    }

    private suspend fun finish(door: ServerSocket, a: Attempt): Done = try {
        val got = withContext(Dispatchers.IO) { door.use { listen(it, a) } }
        Visit.front(ctx)
        withContext(Dispatchers.IO) { exchange(a, got) }
        Done.Next
    } catch (e: AiProblem) {
        Visit.front(ctx)
        Done.Problem(e.why)
    } catch (e: IOException) {
        if (door.isClosed && e !is SocketTimeoutException) Log.i(TAG, "stopped waiting for the page")
        Done.Problem("Signing in didn't finish. Nothing changed. Press the button to try again.")
    }

    private fun listen(door: ServerSocket, a: Attempt): Answer {
        val end = System.currentTimeMillis() + PAGE_LASTS_MS
        while (true) {
            door.soTimeout = (end - System.currentTimeMillis()).toInt().coerceAtLeast(1)
            door.accept().use { s ->
                s.soTimeout = 5_000
                val line = try {
                    s.getInputStream().bufferedReader().readLine().orEmpty().take(8_000)
                } catch (_: IOException) {
                    return@use
                }
                val parts = line.split(' ')
                var bad: AiProblem? = null
                val got = if (parts.size == 3 && parts[0] == "GET") try {
                    answer(a, parts[1])
                } catch (e: AiProblem) {
                    bad = e
                    null
                } else null
                val known = got != null || bad != null
                val page = if (known) "<!doctype html><meta name=viewport content='width=device-width'><title>BudgetCopilot</title><h1 style='font-family:sans-serif;padding:24px'>Going back to BudgetCopilot</h1>" else ""
                runCatching {
                    s.getOutputStream().run {
                        write("HTTP/1.1 ${if (known) "200 OK" else "404 Not Found"}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${page.length}\r\nConnection: close\r\n\r\n$page".toByteArray())
                        flush()
                    }
                }
                bad?.let { throw it }
                if (got != null) return got
            }
        }
    }

    private fun exchange(a: Attempt, got: Answer) {
        val (status, body) = post(
            "$ISSUER/api/accounts/oauth/token",
            form(
                "grant_type" to "authorization_code", "client_id" to got.clientId, "code" to got.code,
                "code_verifier" to a.verifier, "redirect_uri" to a.redirect, "resource" to RESOURCE,
            ),
        )
        val t = tokens(body).takeIf { status == 200 } ?: throw AiProblem("ChatGPT couldn't finish signing you in. Nothing changed. Try again.", code = codeIn(body))
        val keys = open("$ISSUER/.well-known/jwks.json").run { inputStream.use { it.readNBytes(MAX_KEYS).decodeToString() } }
        val who = t.id?.let { who(it, keys, ISSUER, got.clientId, a.nonce, System.currentTimeMillis() / 1000) }
            ?: throw AiProblem("The sign-in couldn't be checked, so it wasn't used. Make sure your phone's clock is right, then try again.")
        if (a.clientId != null && saved.subject != null && saved.subject != who.subject) throw AiProblem("That was a different ChatGPT account than last time. Nothing changed. Choose Use a different account if that's what you want.")
        val known = saved.copy(clientId = got.clientId, subject = who.subject, email = who.email, id = t.id)
        if (t.scope?.contains(USE_PLAN) == false || t.refresh == null) {
            save(known.copy(declined = true))
            throw AiProblem("You're known to ChatGPT now, but this app wasn't allowed to use your plan. Press the button again and allow it on ChatGPT's page.")
        }
        model = null
        save(known.copy(access = t.access, refresh = t.refresh, until = soon(t), declined = false))
    }

    private fun soon(t: Tokens) = System.currentTimeMillis() + (t.seconds - 90) * 1000

    /** A pass that is good now. Only one refresh at a time, because each one replaces the last. */
    private suspend fun pass(notThis: String? = null): String = turn.withLock {
        val s = saved
        val refresh = s.refresh ?: throw problem(401, null)
        if (s.access != null && s.access != notThis && System.currentTimeMillis() < s.until) return@withLock s.access
        val (status, body) = withContext(Dispatchers.IO) {
            post("$ISSUER/api/accounts/oauth/token", form("grant_type" to "refresh_token", "client_id" to s.clientId, "refresh_token" to refresh, "resource" to RESOURCE))
        }
        val t = tokens(body).takeIf { status == 200 }
        if (t == null) {
            val code = codeIn(body)
            if (code in GONE) save(s.copy(access = null, refresh = null, until = 0))
            throw problem(status, code)
        }
        save(s.copy(access = t.access, refresh = t.refresh ?: refresh, id = t.id ?: s.id, until = soon(t)))
        t.access
    }

    /** Asks, and hands over the answer as it grows. Throws [AiProblem]. */
    suspend fun ask(instructions: String, said: List<Said>, onText: (String) -> Unit): String = try {
        val first = pass()
        try {
            askWith(first, instructions, said, onText)
        } catch (e: AiProblem) {
            if (e.fix != Fix.SIGN_IN) throw e
            askWith(pass(notThis = first), instructions, said, onText)
        }
    } catch (e: IOException) {
        Log.i(TAG, "couldn't ask: ${e.javaClass.simpleName}")
        Notes.add("couldn't ask ChatGPT", e)
        throw AiProblem("ChatGPT couldn't be reached. Check that you're online, then try again.")
    }

    private suspend fun askWith(pass: String, instructions: String, said: List<Said>, onText: (String) -> Unit): String = runInterruptible(Dispatchers.IO) {
        val use = model ?: open("$API/models", pass).let { c ->
            checked(c)
            firstModel(c.inputStream.use { it.readNBytes(MAX_KEYS).decodeToString() }) ?: throw AiProblem("ChatGPT has nothing on offer for your account right now.", Fix.USAGE, "no model")
        }.also { model = it }
        val c = open("$API/responses", pass)
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            // Thinking can take a while before the first word.
            c.readTimeout = 120_000
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "text/event-stream")
            c.outputStream.use { it.write(question(use, instructions, said).toByteArray()) }
            checked(c)
            c.inputStream.bufferedReader().use { r -> readAnswer(r, onText) }
        } catch (e: AiProblem) {
            // The list of models may have moved on since.
            model = null
            throw e
        } finally {
            c.disconnect()
        }
    }

    private fun checked(c: HttpURLConnection) {
        val status = c.responseCode
        if (status == 200) return
        val code = codeIn(c.errorStream?.use { it.readNBytes(MAX_KEYS).decodeToString() }.orEmpty())
        Log.i(TAG, "OpenAI said $status ${code.orEmpty()}")
        Notes.add("OpenAI said $status ${code.orEmpty().filter { it.isLetter() || it == '_' }.take(40)}")
        throw problem(status, code)
    }

    /** Ends the sign-in here and at OpenAI. False when OpenAI couldn't be told. */
    suspend fun signOut(): Boolean {
        val s = saved
        val told = s.refresh == null || withContext(Dispatchers.IO) {
            (1..2).any {
                runCatching { post("$ISSUER/api/accounts/oauth/revoke", form("token" to s.refresh, "token_type_hint" to "refresh_token", "client_id" to s.clientId)).first == 200 }.getOrDefault(false)
            }
        }
        model = null
        save(SignIn(host = s.host, clientId = s.clientId, subject = s.subject, email = s.email))
        return told
    }

    /** So that the next sign-in can be someone else's account. */
    fun forgetAccount() = save(SignIn(host = saved.host))

    private suspend fun openPage(activity: Activity, address: String) {
        val chosen = CustomTabsClient.getPackageName(activity, listOf(CHROME))
        val session = if (chosen == CHROME) Visit.connect(activity) else null
        val bar = colours().day.main.fill.toArgb()
        CustomTabsIntent.Builder(session)
            .setDefaultColorSchemeParams(CustomTabColorSchemeParams.Builder().setToolbarColor(bar).build())
            .setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .build()
            .apply {
                intent.setPackage(chosen)
                // Android pauses an app that has been out of sight for a few seconds, and this one has to
                // hear the page's answer. Chrome holds on to the app for as long as its page is open.
                if (session != null) intent.putExtra(KEEP_ALIVE, Intent(activity, KeepAlive::class.java))
            }
            .launchUrl(activity, Uri.parse(address))
    }

    private fun post(address: String, form: String): Pair<Int, String> {
        val c = open(address)
        return try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(form.toByteArray()) }
            val status = c.responseCode
            status to (if (status < 400) c.inputStream else c.errorStream)?.use { it.readNBytes(MAX_KEYS).decodeToString() }.orEmpty()
        } finally {
            c.disconnect()
        }
    }

    /** Only ever OpenAI's two addresses, and never wherever one of them points instead. */
    private fun open(address: String, pass: String? = null) = (URL(address).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "BudgetCopilot")
        if (pass != null) setRequestProperty("Authorization", "Bearer $pass")
    }

    companion object {
        private const val TAG = "ChatGpt"
        private const val CHROME = "com.android.chrome"
        private const val KEEP_ALIVE = "android.support.customtabs.extra.KEEP_ALIVE"
        private const val PORT = 1455
        private const val PAGE_LASTS_MS = 15 * 60_000L
        private const val MAX_KEYS = 1024 * 1024

        /** A practice build can point at a pretend OpenAI. Always the real one in a published build. */
        private val ISSUER = BuildConfig.PRACTICE_AI.ifEmpty { "https://auth.openai.com" }
        private val API = BuildConfig.PRACTICE_AI.ifEmpty { "https://api.openai.com" } + "/v1"
        const val USAGE = "https://chatgpt.com/settings/usage"
        const val DATA = "https://chatgpt.com/#settings/DataControls"
    }
}
