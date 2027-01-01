package io.github.jd2005l.budgetcopilot

import io.github.jd2005l.budgetcopilot.ai.AiProblem
import io.github.jd2005l.budgetcopilot.ai.Attempt
import io.github.jd2005l.budgetcopilot.ai.Fix
import io.github.jd2005l.budgetcopilot.ai.Said
import io.github.jd2005l.budgetcopilot.ai.USE_PLAN
import io.github.jd2005l.budgetcopilot.ai.answer
import io.github.jd2005l.budgetcopilot.ai.changes
import io.github.jd2005l.budgetcopilot.ai.firstModel
import io.github.jd2005l.budgetcopilot.ai.halves
import io.github.jd2005l.budgetcopilot.ai.problem
import io.github.jd2005l.budgetcopilot.ai.query
import io.github.jd2005l.budgetcopilot.ai.question
import io.github.jd2005l.budgetcopilot.ai.readAnswer
import io.github.jd2005l.budgetcopilot.ai.signInUrl
import io.github.jd2005l.budgetcopilot.ai.who
import io.github.jd2005l.budgetcopilot.ui.plain
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGptTest {
    private val back = "http://127.0.0.1:1455/auth/callback"
    private val first = Attempt(back, null)
    private val later = Attempt(back, "oaiapp_1")

    @Test
    fun `the sign-in address has every part OpenAI asks for`() {
        val q = query(signInUrl("https://auth.openai.com", first, "urn:uuid:1", "old", "a@example.com", false))
        assertEquals("dynamic_agent_client", q["client_id"])
        assertEquals("BudgetCopilot", q["agent_name_hint"])
        assertEquals(back, q["redirect_uri"])
        assertTrue(USE_PLAN in q["scope"]!!)
        assertEquals("S256", q["code_challenge_method"])
        assertFalse("id_token_hint" in q || "login_hint" in q || "prompt" in q)
        assertFalse(first.verifier in q.values)
        val again = query(signInUrl("https://auth.openai.com", later, "urn:uuid:1", "old", "a@example.com", true))
        assertEquals("oaiapp_1", again["client_id"])
        assertEquals("old", again["id_token_hint"])
        assertEquals("consent", again["prompt"])
        assertFalse("agent_name_hint" in again)
    }

    @Test
    fun `only the answer to this attempt counts`() {
        assertEquals("oaiapp_9", answer(first, "/auth/callback?code=c&state=${first.state}&client_id=oaiapp_9")!!.clientId)
        assertEquals("oaiapp_1", answer(later, "/auth/callback?code=c&state=${later.state}")!!.clientId)
        assertNull(answer(first, "/auth/callback?code=c&state=other&client_id=oaiapp_9"))
        assertNull(answer(first, "/favicon.ico"))
        assertNull(answer(first, "/auth/callback?code=%zz&state=${first.state}"))
        assertThrows(AiProblem::class.java) { answer(first, "/auth/callback?code=c&state=${first.state}") }
        assertThrows(AiProblem::class.java) { answer(first, "/auth/callback?error=access_denied&state=${first.state}") }
        assertThrows(AiProblem::class.java) { answer(later, "/auth/callback?code=c&state=${later.state}&client_id=oaiapp_2") }
    }

    @Test
    fun `an ID token has to be signed, for this app and for this attempt`() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val b = Base64.getUrlEncoder().withoutPadding()
        val pub = pair.public as RSAPublicKey
        val keys = """{"keys":[{"kty":"RSA","kid":"k","n":"${b.encodeToString(pub.modulus.toByteArray())}","e":"AQAB"}]}"""
        fun token(body: String, alg: String = "RS256"): String {
            val text = b.encodeToString("""{"alg":"$alg","kid":"k"}""".toByteArray()) + "." + b.encodeToString(body.toByteArray())
            return text + "." + b.encodeToString(Signature.getInstance("SHA256withRSA").run { initSign(pair.private); update(text.toByteArray()); sign() })
        }
        val good = """{"iss":"https://i","aud":"app","nonce":"n","sub":"s","exp":2000}"""
        fun ok(t: String) = who(t, keys, "https://i", "app", "n", 1000)
        assertNotNull(ok(token(good)))
        assertNull(ok(token(good.replace("\"n\",", "\"x\","))))
        assertNull(ok(token(good.replace("\"app\"", "\"other\""))))
        assertNull(ok(token(good.replace("https://i", "https://j"))))
        assertNull(ok(token(good.replace("2000", "900"))))
        assertNull(ok(token(good, "none")))
        assertNull(ok(token(good).dropLast(8) + "AAAAAAAA"))
        assertNull(ok("rubbish"))
    }

    private fun stream(vararg events: String) = events.joinToString("") { "event: x\ndata: $it\n\n" }.reader().buffered()

    @Test
    fun `an answer counts only once it is complete`() {
        val a = """{"type":"response.output_text.delta","delta":"Hel"}"""
        val b = """{"type":"response.output_text.delta","delta":"lo"}"""
        val seen = mutableListOf<String>()
        assertEquals("Hello", readAnswer(stream(a, b, """{"type":"response.completed"}""")) { seen += it })
        assertEquals(listOf("Hel", "Hello"), seen)
        assertThrows(AiProblem::class.java) { readAnswer(stream(a, b)) {} }
        val limit = assertThrows(AiProblem::class.java) { readAnswer(stream(a, """{"type":"response.failed","response":{"error":{"code":"subscription_sharing_usage_limit_exceeded"}}}""")) {} }
        assertEquals(Fix.USAGE, limit.fix)
    }

    @Test
    fun `each kind of problem offers the thing that helps`() {
        assertEquals(Fix.SIGN_IN, problem(400, "invalid_grant").fix)
        assertEquals(Fix.SIGN_IN, problem(401, null).fix)
        assertEquals(Fix.USAGE, problem(429, "subscription_sharing_usage_limit_exceeded").fix)
        assertEquals(Fix.AGAIN, problem(503, null).fix)
        assertEquals(Fix.AGAIN, problem(503, "subscription_sharing_usage_unavailable").fix)
    }

    @Test
    fun `requests ask OpenAI not to store them`() {
        val q = question("m", "how", listOf(Said(true, "a \"b\""), Said(false, "c")))
        assertEquals("""{"model":"m","instructions":"how","input":[{"role":"user","content":"a \"b\""},{"role":"assistant","content":"c"}],"store":false,"stream":true}""", q)
        assertEquals("two", firstModel("""{"models":[{"slug":"one","visibility":"hide"},{"slug":"two","visibility":"list"}]}"""))
        assertNull(firstModel("{}"))
    }

    private fun file(path: String, vararg lines: String) = "diff --git a/$path b/$path\n--- a/$path\n+++ b/$path\n@@ -1 +1 @@\n" + lines.joinToString("\n") + "\n"

    @Test
    fun `new permissions and addresses are found, and moved ones aren't new`() {
        val c = changes(file("tools/addresses.txt", "+# note", "+new.example.com  why", "-old.example.com  why", "+old.example.com  a better why") + file("tools/permissions.txt", "+android.permission.CAMERA") + file("app/src/main/A.kt", "+x"))
        assertEquals(listOf("new.example.com  why"), c.newAddresses)
        assertEquals(listOf("android.permission.CAMERA"), c.newPermissions)
        assertEquals(3, c.files)
    }

    @Test
    fun `all of the app is read, in parts, with privacy first`() {
        val long = (1..200).map { "+line$it" }.toTypedArray()
        val c = changes(file("app/src/main/Look.kt", *long) + file("app/src/main/Send.kt", "+URL(\"x\").openConnection()") + file("docs/a.md", "+doc") + file("app/src/test/T.kt", "+test") + file("PRIVACY.md", "+z"), room = 300)
        assertTrue(c.parts[0].startsWith("diff --git a/PRIVACY.md") && "Send.kt" in c.parts[0])
        assertEquals(3, c.files)
        assertTrue(c.parts.all { it.length <= 300 })
        val lines = c.parts.joinToString("").lines()
        for (l in long) assertEquals(l, 1, lines.count { it == l })
        assertFalse(lines.any { it == "+doc" || it == "+test" })
        assertEquals(long.joinToString("\n"), halves(long.joinToString("\n")).joinToString(""))
    }

    @Test
    fun `answers are shown as plain text`() {
        assertEquals("Total\n•  one\n•  two", plain("**Total**\n- one\n* two").text)
    }
}
