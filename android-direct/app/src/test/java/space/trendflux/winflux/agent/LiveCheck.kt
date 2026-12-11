package space.trendflux.winflux.agent

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import java.util.UUID

// Runs the app's real client against a running WinFlux server and its database, as one temporary
// test agent. Skipped unless WINFLUX_LIVE_STATE names a JSON file with that agent's starting PIN,
// the PIN to change to, a lead assigned to them and a lead that is not. Never run it with a real
// person's ID: it changes the PIN and writes reports. GitHub never sets the variable.
class LiveCheck {
    private class Memory(var session: Session? = null) : SessionStore {
        override fun load() = session
        override fun save(session: Session) { this.session = session }
        override fun clear() { session = null }
    }

    // The app's own transport, except that a server on this machine may be plain http.
    private val transport = Transport { method, url, headers, body ->
        if (!url.startsWith("http://localhost")) return@Transport UrlTransport().send(method, url, headers, body)
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toByteArray()) }
        }
        val status = connection.responseCode
        HttpResponse(status, (if (status in 200..299) connection.inputStream else connection.errorStream)?.readBytes()?.toString(Charsets.UTF_8) ?: "")
    }

    private fun <T> Reply<T>.value(): T = when (this) {
        is Reply.Ok -> value
        is Reply.Fail -> error("expected a result, got $this")
    }

    @Test fun `sign in, change the starting PIN, read leads, report, sign out`() {
        val path = System.getenv("WINFLUX_LIVE_STATE")
        assumeTrue("no live state file", !path.isNullOrBlank())
        val state = JSONObject(File(path!!).readText())
        val loginId = System.getenv("WINFLUX_LIVE_ID") ?: "wfcheck1"
        val appUrl = System.getenv("WINFLUX_LIVE_APP_URL") ?: Config.APP_URL
        val lead = state.getString("lead")
        val other = state.getString("other")
        val store = Memory()
        val api = WinFluxApi(transport, store, appUrl)
        fun step(text: String) = println("LIVE ok: $text")

        assertEquals(Reply.Fail(Problem.REFUSED, "invalid"), api.signIn(loginId, "000007"))
        assertNull(store.session)
        step("a wrong PIN is refused and nothing is kept")

        assertEquals(Reply.Ok(true), api.signIn(loginId, state.getString("start")))
        assertNotNull(store.session)
        step("the starting PIN signs in and must be changed")
        assertEquals(SignInState.PIN_CHANGE_REQUIRED, api.signInState().value())
        assertEquals(emptyList<Lead>(), api.myLeads().value())
        assertNull(api.lead(lead).value())
        step("before the PIN change the server shows this session no leads")

        assertEquals(Reply.Fail(Problem.REFUSED, "invalid"), api.changePin("000007", state.getString("mine")))
        assertEquals(Reply.Ok(Unit), api.changePin(state.getString("start"), state.getString("mine")))
        assertEquals(SignInState.OK, api.signInState().value())
        step("the PIN change is accepted and the session is unrestricted")

        val member = api.membership().value()
        assertEquals("agent", member?.role)
        val leads = api.myLeads().value()
        assertEquals(listOf(lead), leads.map { it.id })
        assertTrue(leads.single().phone.startsWith("+880"))
        step("my leads holds exactly the assigned lead (${leads.single().name})")
        assertNull(api.lead(other).value())
        assertEquals(emptyList<Contact>(), api.contacts(other).value())
        step("a lead assigned to nobody is invisible to this agent")

        val due = Instant.now().plus(Duration.ofHours(4))
        val draft = ReportDraft(result = CallResult.NO_ANSWER, stage = leads.single().stage, nextAction = NextStep.CALL_BACK, nextDueAt = due)
        val refused = api.report(other, UUID.randomUUID(), draft)
        assertTrue("report on another lead must be refused: $refused", refused is Reply.Fail && refused.problem == Problem.REFUSED)
        step("a report on a lead that is not mine is refused (${(refused as Reply.Fail).code})")
        val noPlan = api.report(lead, UUID.randomUUID(), draft.copy(nextAction = null, nextDueAt = null))
        assertEquals(Reply.Fail(Problem.REFUSED, "next_action_required"), noPlan)
        step("the server refuses a report without a next action")

        val reportId = UUID.randomUUID()
        assertEquals(Reply.Ok(false), api.report(lead, reportId, draft))
        assertEquals(Reply.Ok(true), api.report(lead, reportId, draft))
        val history = api.contacts(lead).value()
        assertEquals(1, history.size)
        assertEquals("no_answer", history.single().result)
        step("the report is saved once; sending it again is recognised as already saved")
        val after = api.lead(lead).value()!!
        assertEquals("call_back", after.nextAction)
        assertEquals(due.epochSecond, after.nextFollowUpAt?.epochSecond)
        step("the lead now carries the next action and deadline")
        val mine = api.myContacts(Instant.now().minus(Duration.ofDays(7))).value()
        assertEquals(leads.single().name, mine.first { it.leadId == lead }.leadName)
        step("my reports lists it with the lead's name")

        assertEquals(Reply.Ok(Unit), api.reportCall(true))
        assertEquals(true, api.myCallMark().value()?.onCall)
        assertEquals(Reply.Ok(Unit), api.reportCall(false))
        assertEquals(false, api.myCallMark().value()?.onCall)
        step("the on-a-call mark is set and cleared")

        if (System.getenv("WINFLUX_LIVE_BRIEF") == "1") {
            val brief = api.callBrief(lead, true).value()
            assertTrue(brief.script.isNotBlank())
            step("AI guide returned: ${brief.known.size} known, ${brief.missing.size} to find out")
            val hidden = api.callBrief(other, true)
            assertEquals(Reply.Fail(Problem.REFUSED, "not_found"), hidden)
            step("no AI guide for a lead that is not mine")
        }

        // Do-not-contact closes the lead and blocks any further report.
        val stop = ReportDraft(result = CallResult.DO_NOT_CONTACT, summary = "Test: asked not to be called", stage = after.stage)
        assertEquals(Reply.Ok(false), api.report(lead, UUID.randomUUID(), stop))
        val blocked = api.report(lead, UUID.randomUUID(), draft)
        assertTrue("report after do-not-contact must be refused: $blocked", blocked is Reply.Fail && blocked.problem == Problem.REFUSED)
        assertEquals(emptyList<Lead>(), api.myLeads().value())
        step("do-not-contact closes the lead; a later report is refused (${(blocked as Reply.Fail).code})")

        val stale = store.session!!
        api.signOut()
        assertNull(store.session)
        assertEquals(Reply.Fail(Problem.SIGNED_OUT), api.myLeads())
        // The server ends the session: its renewal token no longer works. (An access token already
        // issued stays valid until it expires, at most an hour; the phone has deleted it.)
        val renewal = transport.send(
            "POST", "${Config.DATA_URL}/auth/v1/token?grant_type=refresh_token", mapOf("apikey" to Config.PUBLIC_KEY),
            JSONObject().put("refresh_token", stale.refreshToken).toString(),
        )
        assertTrue("renewal after sign-out must be refused, got ${renewal.status}", renewal.status in 400..499)
        step("after sign-out the phone holds no session and the server refuses to renew the old one")
    }
}
