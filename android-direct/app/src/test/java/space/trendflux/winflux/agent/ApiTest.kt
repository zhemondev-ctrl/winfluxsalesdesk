package space.trendflux.winflux.agent

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.util.Base64
import java.util.UUID

private class MemoryStore(var session: Session? = null) : SessionStore {
    override fun load() = session
    override fun save(session: Session) { this.session = session }
    override fun clear() { session = null }
}

private data class Sent(val method: String, val url: String, val headers: Map<String, String>, val body: String?)

// Answers each request from a script and remembers what was sent.
private class FakeServer(private val answer: (Sent) -> HttpResponse) : Transport {
    val sent = mutableListOf<Sent>()
    override fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        val request = Sent(method, url, headers, body)
        sent += request
        return answer(request)
    }
}

private fun token(userId: String, mark: String = "a"): String {
    val payload = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"$userId","m":"$mark"}""".toByteArray())
    return "h.$payload.s"
}

class ApiTest {
    private val user = "8abf8650-73cb-4a40-9b0f-c847a1ed4e57"
    private val leadId = "11111111-2222-3333-4444-555555555555"
    private fun api(server: Transport, store: SessionStore) = WinFluxApi(server, store, "https://app.test", "https://data.test", "public-key")
    private fun signedIn() = MemoryStore(Session(token(user), "refresh-1", user))

    @Test fun `sign-in keeps the session and reports a starting PIN`() {
        val store = MemoryStore()
        val server = FakeServer { HttpResponse(200, """{"ok":true,"accessToken":"${token(user)}","refreshToken":"r","mustChange":true}""") }
        assertEquals(Reply.Ok(true), api(server, store).signIn(" Soniya1 ", "482913"))
        assertEquals(user, store.session?.userId)
        assertEquals("https://app.test/api/public/mobile/pin-sign-in", server.sent.single().url)
        assertEquals("soniya1", JSONObject(server.sent.single().body!!).getString("loginId"))
    }

    @Test fun `a wrong or locked PIN keeps nothing`() {
        val store = MemoryStore()
        val wrong = FakeServer { HttpResponse(200, """{"ok":false,"code":"invalid"}""") }
        assertEquals(Reply.Fail(Problem.REFUSED, "invalid"), api(wrong, store).signIn("soniya1", "000001"))
        val locked = FakeServer { HttpResponse(200, """{"ok":false,"code":"locked"}""") }
        assertEquals(Reply.Fail(Problem.REFUSED, "locked"), api(locked, store).signIn("soniya1", "000001"))
        assertNull(store.session)
    }

    @Test fun `no connection is reported as offline`() {
        val down = Transport { _, _, _, _ -> throw IOException("no route") }
        assertEquals(Reply.Fail(Problem.OFFLINE), api(down, MemoryStore()).signIn("soniya1", "482913"))
        val store = signedIn()
        assertEquals(Reply.Fail(Problem.OFFLINE), api(down, store).myLeads())
        assertEquals(user, store.session?.userId) // being offline never signs anyone out
    }

    @Test fun `requests without a session never reach the server`() {
        val server = FakeServer { HttpResponse(200, "[]") }
        assertEquals(Reply.Fail(Problem.SIGNED_OUT), api(server, MemoryStore()).myLeads())
        assertTrue(server.sent.isEmpty())
    }

    @Test fun `my leads asks only for leads assigned to me and sends my session`() {
        val server = FakeServer {
            HttpResponse(200, """[{"id":"$leadId","full_name":"Rahim","phone_e164":"+8801711000000","source":"","notes":"","stage":"contacted","next_follow_up_at":"2026-12-09T10:00:00+00:00","next_action":"call_back","last_activity_at":null,"do_not_contact":false}]""")
        }
        val store = signedIn()
        val leads = (api(server, store).myLeads() as Reply.Ok).value
        assertEquals("Rahim", leads.single().name)
        assertEquals(Instant.parse("2026-12-09T10:00:00Z"), leads.single().nextFollowUpAt)
        assertNull(leads.single().lastActivityAt)
        val request = server.sent.single()
        assertTrue(request.url.contains("assigned_to=eq.$user"))
        assertTrue(request.url.contains("stage=not.in.(won,lost)"))
        assertEquals("Bearer ${token(user)}", request.headers["Authorization"])
        assertEquals("public-key", request.headers["apikey"])
    }

    @Test fun `an expired session is renewed once and the request repeated`() {
        val fresh = token(user, "b")
        val server = FakeServer { request ->
            when {
                request.url.contains("/auth/v1/token") -> HttpResponse(200, """{"access_token":"$fresh","refresh_token":"refresh-2"}""")
                request.headers["Authorization"] == "Bearer $fresh" -> HttpResponse(200, "[]")
                else -> HttpResponse(401, """{"message":"JWT expired"}""")
            }
        }
        val store = signedIn()
        assertEquals(Reply.Ok(emptyList<Lead>()), api(server, store).myLeads())
        assertEquals("refresh-2", store.session?.refreshToken)
        assertEquals(3, server.sent.size)
        assertEquals("refresh-1", JSONObject(server.sent[1].body!!).getString("refresh_token"))
    }

    @Test fun `a session the server refuses to renew is forgotten`() {
        val server = FakeServer { request ->
            if (request.url.contains("/auth/v1/token")) HttpResponse(400, """{"error":"invalid_grant"}""") else HttpResponse(401, "{}")
        }
        val store = signedIn()
        assertEquals(Reply.Fail(Problem.SIGNED_OUT), api(server, store).myLeads())
        assertNull(store.session)
    }

    @Test fun `a report carries the result, the next action and its one report id`() {
        val server = FakeServer { HttpResponse(200, "\"saved\"") }
        val reportId = UUID.randomUUID()
        val due = Instant.parse("2026-12-10T04:00:00Z")
        val draft = ReportDraft(result = CallResult.CONNECTED, progressed = true, summary = " Wants a visit ", stage = "qualified", nextAction = NextStep.SITE_VISIT, nextDueAt = due)
        assertEquals(Reply.Ok(false), api(server, signedIn()).report(leadId, reportId, draft))
        val request = server.sent.single()
        assertEquals("https://data.test/rest/v1/rpc/lead_report_contact", request.url)
        val body = JSONObject(request.body!!)
        assertEquals(reportId.toString(), body.getString("p_report_id"))
        assertEquals("connected", body.getString("p_result"))
        assertEquals("Wants a visit", body.getString("p_summary"))
        assertEquals("site_visit", body.getString("p_next_action"))
        assertEquals(due.toString(), body.getString("p_next_due_at"))
        assertEquals("qualified", body.getString("p_stage"))
    }

    @Test fun `a closing report sends no next action or deadline`() {
        val server = FakeServer { HttpResponse(200, "\"saved\"") }
        val draft = ReportDraft(result = CallResult.DO_NOT_CONTACT, summary = "Stop calling", nextAction = NextStep.CALL_BACK, nextDueAt = Instant.parse("2026-12-10T04:00:00Z"))
        api(server, signedIn()).report(leadId, UUID.randomUUID(), draft)
        val body = JSONObject(server.sent.single().body!!)
        assertEquals("", body.getString("p_next_action"))
        assertFalse(body.has("p_next_due_at"))
    }

    @Test fun `a repeated report is recognised and a refusal keeps its reason`() {
        val draft = ReportDraft(result = CallResult.NO_ANSWER, nextAction = NextStep.CALL_BACK, nextDueAt = Instant.parse("2026-12-10T04:00:00Z"))
        val repeat = FakeServer { HttpResponse(200, "\"already_saved\"") }
        assertEquals(Reply.Ok(true), api(repeat, signedIn()).report(leadId, UUID.randomUUID(), draft))
        val blocked = FakeServer { HttpResponse(400, """{"code":"P0001","message":"do_not_contact"}""") }
        assertEquals(Reply.Fail(Problem.REFUSED, "do_not_contact"), api(blocked, signedIn()).report(leadId, UUID.randomUUID(), draft))
        val other = FakeServer { HttpResponse(500, """{"code":"P0002","message":"lead_not_found"}""") }
        assertEquals(Reply.Fail(Problem.REFUSED, "lead_not_found"), api(other, signedIn()).report(leadId, UUID.randomUUID(), draft))
        val broken = FakeServer { HttpResponse(500, "upstream error") }
        assertEquals(Reply.Fail(Problem.SERVER), api(broken, signedIn()).report(leadId, UUID.randomUUID(), draft))
    }

    @Test fun `sign-in state and PIN change verdicts`() {
        val must = FakeServer { HttpResponse(200, "\"pin_change_required\"") }
        assertEquals(Reply.Ok(SignInState.PIN_CHANGE_REQUIRED), api(must, signedIn()).signInState())
        val wrong = FakeServer { HttpResponse(200, "\"invalid\"") }
        assertEquals(Reply.Fail(Problem.REFUSED, "invalid"), api(wrong, signedIn()).changePin("482913", "739104"))
        val weak = FakeServer { HttpResponse(400, """{"message":"weak_pin"}""") }
        assertEquals(Reply.Fail(Problem.REFUSED, "weak_pin"), api(weak, signedIn()).changePin("482913", "739104"))
        val ok = FakeServer { HttpResponse(200, "\"ok\"") }
        assertEquals(Reply.Ok(Unit), api(ok, signedIn()).changePin("482913", "739104"))
    }

    @Test fun `the call mark is only what the agent reported`() {
        val server = FakeServer { HttpResponse(204, "") }
        api(server, signedIn()).reportCall(true)
        assertEquals("on_call", JSONObject(server.sent.single().body!!).getString("p_state"))
        val none = FakeServer { HttpResponse(200, "[]") }
        assertEquals(Reply.Ok(null), api(none, signedIn()).myCallMark())
    }

    @Test fun `signing out forgets the session even when offline`() {
        val store = signedIn()
        api(Transport { _, _, _, _ -> throw IOException("down") }, store).signOut()
        assertNull(store.session)
    }

    @Test fun `AI guidance is asked with my session and unauthorised is signed out`() {
        val server = FakeServer { HttpResponse(200, """{"ok":true,"brief":{"known":["Budget 80 lakh"],"missing":["Location"],"script":"Hello","expectedAction":"Agree a visit"}}""") }
        val brief = (api(server, signedIn()).callBrief(leadId, true) as Reply.Ok).value
        assertEquals(listOf("Budget 80 lakh"), brief.known)
        assertEquals("Bearer ${token(user)}", server.sent.single().headers["Authorization"])
        assertEquals("bn", JSONObject(server.sent.single().body!!).getString("language"))
        val busy = FakeServer { HttpResponse(200, """{"ok":false,"reason":"busy"}""") }
        assertEquals(Reply.Fail(Problem.REFUSED, "busy"), api(busy, signedIn()).callBrief(leadId, false))
    }

    @Test fun `unknown session verdict does not open workspace`() {
        val ok = FakeServer { HttpResponse(200, "\"ok\"") }
        assertEquals(Reply.Ok(SignInState.OK), api(ok, signedIn()).signInState())
        for (body in listOf("", "null", "\"unexpected\"", "{}")) {
            assertEquals(Reply.Fail(Problem.SERVER), api(FakeServer { HttpResponse(200, body) }, signedIn()).signInState())
        }
    }

    @Test fun `successful HTTP without report receipt is not saved`() {
        val draft = ReportDraft(result = CallResult.NO_ANSWER)
        for (body in listOf("", "null", "{}", "\"unexpected\"")) {
            assertEquals(Reply.Fail(Problem.SERVER), api(FakeServer { HttpResponse(200, body) }, signedIn()).report(leadId, UUID.randomUUID(), draft))
        }
    }

    @Test fun `malformed list response is handled without crash`() {
        assertEquals(Reply.Fail(Problem.SERVER), api(FakeServer { HttpResponse(200, "{}") }, signedIn()).myLeads())
    }

    @Test fun `missing refresh token never creates a session`() {
        val store = MemoryStore()
        val server = FakeServer { HttpResponse(200, """{"ok":true,"accessToken":"${token(user)}","mustChange":false}""") }
        assertEquals(Reply.Fail(Problem.SERVER), api(server, store).signIn("agent01", "482913"))
        assertNull(store.session)
    }

}
