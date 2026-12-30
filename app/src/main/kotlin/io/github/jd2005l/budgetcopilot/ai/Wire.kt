package io.github.jd2005l.budgetcopilot.ai

import java.io.BufferedReader
import java.math.BigInteger
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/*
 * What is said to OpenAI and how its answers are read, with no phone or network in it, so all of it
 * can be tested. It follows OpenAI's public guide for open-source apps that use someone's own ChatGPT
 * plan: https://developers.openai.com/siwc/token-sharing-open-source
 */

internal const val FIRST_TIME = "dynamic_agent_client"
internal const val USE_PLAN = "chatgpt.tokens.use.direct"
internal const val SCOPE = "openid profile email offline_access resource.invoke $USE_PLAN"
internal const val RESOURCE = "https://api.openai.com/v1"

/** What to offer next to a problem. */
enum class Fix { NONE, AGAIN, SIGN_IN, USAGE }

/** Something with ChatGPT didn't work. [why] is for the screen. */
class AiProblem(val why: String, val fix: Fix = Fix.AGAIN, val code: String? = null) : Exception(code ?: "ai problem")

private val web = Base64.getUrlEncoder().withoutPadding()
private val parser = Json { ignoreUnknownKeys = true }

internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject
internal fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull
internal fun parse(text: String): JsonObject? = runCatching { parser.parseToJsonElement(text) }.getOrNull().obj()

fun random(bytes: Int = 32): String = web.encodeToString(ByteArray(bytes).also(SecureRandom()::nextBytes))

/** One try at signing in. Its secrets are made fresh and live only in memory. */
class Attempt(val redirect: String, val clientId: String?, val state: String = random(), val nonce: String = random(), val verifier: String = random(48)) {
    val challenge: String get() = web.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
}

fun form(vararg fields: Pair<String, String?>): String =
    fields.filter { it.second != null }.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }

fun signInUrl(issuer: String, a: Attempt, host: String, idToken: String?, email: String?, askAgain: Boolean): String =
    "$issuer/api/accounts/authorize?" + form(
        "client_id" to (a.clientId ?: FIRST_TIME),
        "agent_name_hint" to "BudgetCopilot".takeIf { a.clientId == null },
        "ext_agent_host_id" to host,
        "id_token_hint" to idToken.takeIf { a.clientId != null },
        "login_hint" to email.takeIf { a.clientId != null },
        "response_type" to "code",
        "redirect_uri" to a.redirect,
        "scope" to SCOPE,
        "resource" to RESOURCE,
        "state" to a.state,
        "nonce" to a.nonce,
        "code_challenge_method" to "S256",
        "code_challenge" to a.challenge,
        "prompt" to "consent".takeIf { askAgain },
    ).replace("+", "%20")

fun query(target: String): Map<String, String> = target.substringAfter('?', "").split('&').filter { '=' in it }.associate {
    URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
}

class Answer(val code: String, val clientId: String)

/** What came back from the sign-in page. Null means it isn't the answer to this attempt. */
fun answer(a: Attempt, target: String): Answer? {
    if (target.substringBefore('?') != "/auth/callback") return null
    val q = runCatching { query(target) }.getOrNull() ?: return null
    if (!MessageDigest.isEqual(q["state"].orEmpty().toByteArray(), a.state.toByteArray())) return null
    when (q["error"]) {
        null -> Unit
        "access_denied" -> throw AiProblem("ChatGPT wasn't connected, because it wasn't allowed on that page. Nothing changed. Try again if you'd like to allow it.")
        else -> throw AiProblem("ChatGPT couldn't finish signing you in. Nothing changed. Try again in a minute.", code = q["error"])
    }
    val code = q["code"] ?: throw AiProblem("ChatGPT's answer was missing a part. Nothing changed. Try again.")
    val issued = q["client_id"]
    if (a.clientId != null && issued != null && issued != a.clientId) throw AiProblem("That was a different ChatGPT account than last time. Nothing changed. Choose Use a different account if that's what you want.")
    val id = issued ?: a.clientId
    if (id == null || id == FIRST_TIME) throw AiProblem("ChatGPT's answer was missing a part. Nothing changed. Try again.")
    return Answer(code, id)
}

/** Tokens as OpenAI sends them. */
class Tokens(val access: String, val refresh: String?, val id: String?, val seconds: Long, val scope: Set<String>?)

fun tokens(body: String): Tokens? {
    val o = parse(body) ?: return null
    return Tokens(
        o["access_token"].text() ?: return null,
        o["refresh_token"].text(),
        o["id_token"].text(),
        (o["expires_in"] as? JsonPrimitive)?.longOrNull ?: 3600,
        o["scope"].text()?.split(' ')?.filter { it.isNotEmpty() }?.toSet(),
    )
}

class Who(val subject: String, val email: String?)

/** Checks that an ID token was signed by OpenAI for this app and this attempt. Null if anything is off. */
fun who(idToken: String, keys: String, issuer: String, clientId: String, nonce: String, now: Long): Who? = runCatching {
    val parts = idToken.split('.')
    require(parts.size == 3)
    fun part(i: Int) = parse(String(Base64.getUrlDecoder().decode(parts[i])))!!
    val head = part(0)
    require(head["alg"].text() == "RS256")
    val key = (parse(keys)!!["keys"] as JsonArray).mapNotNull { it.obj() }.first { it["kid"].text() == head["kid"].text() && it["kty"].text() == "RSA" }
    fun number(name: String) = BigInteger(1, Base64.getUrlDecoder().decode(key[name].text()))
    val check = Signature.getInstance("SHA256withRSA").apply {
        initVerify(KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(number("n"), number("e"))))
        update("${parts[0]}.${parts[1]}".toByteArray())
    }
    require(check.verify(Base64.getUrlDecoder().decode(parts[2])))
    val body = part(1)
    val audience = body["aud"].let { a -> if (a is JsonArray) a.map { it.text() } else listOf(a.text()) }
    require(body["iss"].text()?.trimEnd('/') == issuer && clientId in audience && body["nonce"].text() == nonce)
    require((body["exp"] as JsonPrimitive).longOrNull!! > now - 60)
    Who(body["sub"].text()!!, body["email"].text())
}.getOrNull()

/** The first model meant to be shown: OpenAI lists them in the order it recommends. */
fun firstModel(body: String): String? =
    (parse(body)?.get("models") as? JsonArray)?.mapNotNull { it.obj() }?.firstOrNull { it["visibility"].text() == "list" }?.get("slug").text()

@Serializable
data class Said(val mine: Boolean, val text: String)

fun question(model: String, instructions: String, said: List<Said>): String = buildJsonObject {
    put("model", model)
    put("instructions", instructions)
    putJsonArray("input") {
        said.forEach {
            addJsonObject {
                put("role", if (it.mine) "user" else "assistant")
                put("content", it.text)
            }
        }
    }
    // OpenAI is asked not to store it, and requires both of these for plan use.
    put("store", false)
    put("stream", true)
}.toString()

/** Reads an answer as it arrives. Only a stream that says it completed counts as an answer. */
fun readAnswer(lines: BufferedReader, onText: (String) -> Unit): String {
    val all = StringBuilder()
    val data = StringBuilder()
    fun event(): Boolean {
        val o = parse(data.toString())
        data.clear()
        when (o?.get("type").text()) {
            "response.output_text.delta" -> {
                all.append(o!!["delta"].text().orEmpty())
                onText(all.toString())
            }
            "response.refusal.delta" -> {
                all.append(o!!["delta"].text().orEmpty())
                onText(all.toString())
            }
            "response.completed" -> return true
            "response.failed" -> throw problem(null, o!!["response"].obj()?.get("error").obj()?.get("code").text())
            "response.incomplete" -> throw AiProblem("ChatGPT stopped before it finished. Try again, or ask for something shorter.", code = "incomplete")
            "error" -> throw problem(null, o!!["code"].text() ?: o["error"].obj()?.get("code").text())
        }
        return false
    }
    while (true) {
        val line = lines.readLine() ?: break
        if (line.startsWith("data:")) data.append(line.removePrefix("data:").trimStart()).append('\n')
        else if (line.isBlank() && data.isNotEmpty() && event()) return all.toString()
    }
    if (data.isNotEmpty() && event()) return all.toString()
    throw AiProblem("The connection dropped partway. Try again.", code = "cut off")
}

fun codeIn(body: String): String? = parse(body)?.let { o -> o["error"].obj()?.get("code").text() ?: o["error"].text() }

/** Plain words for what went wrong. */
fun problem(status: Int?, code: String?): AiProblem = when {
    code == "subscription_sharing_usage_limit_exceeded" || code == null && status == 429 ->
        AiProblem("Your ChatGPT plan has reached its limit for now. It opens up again by itself. Manage usage shows when, and has the limit for this app.", Fix.USAGE, code)
    code == "subscription_sharing_user_not_eligible" ->
        AiProblem("Your ChatGPT plan can't be used in other apps right now. This can depend on the plan, or on who manages the account.", Fix.USAGE, code)
    code in GONE || code == "subscription_sharing_invalid_user" || status == 401 ->
        AiProblem("ChatGPT needs you to sign in again. Your chat is still here.", Fix.SIGN_IN, code)
    code == "context_length_exceeded" -> AiProblem("That was too much for ChatGPT to read at once.", Fix.NONE, code)
    status == 403 -> AiProblem("OpenAI turned this down. It may not be offered where you are, or for this account.", Fix.USAGE, code)
    status == 429 || status != null && status >= 500 || code?.endsWith("_unavailable") == true || code == "server_error" || code == "rate_limit_exceeded" ->
        AiProblem("ChatGPT is busy right now. Try again in a minute.", code = code)
    else -> AiProblem("ChatGPT couldn't answer that. Try again. If it keeps happening, the app may need an update.", code = code ?: status?.toString())
}

/** Refresh answers that mean the saved sign-in is finished. */
internal val GONE = setOf("invalid_grant", "invalid_refresh_token", "token_expired", "refresh_token_expired", "refresh_token_invalidated", "refresh_token_reused")
