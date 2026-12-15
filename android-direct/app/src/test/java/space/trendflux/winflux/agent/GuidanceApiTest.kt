package space.trendflux.winflux.agent

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class GuidanceApiTest {
    private val session = FreshSession("test-jwt", "employee")
    private val member = FreshMember("test-org", "agent")

    @Test fun preparationSendsNoNoteOrOutcome() {
        val api = GuidanceApi(Transport { method, url, headers, body ->
            assertEquals("POST", method)
            assertEquals(Config.APP_URL + "/api/public/mobile/guidance", url)
            assertEquals("Bearer test-jwt", headers["Authorization"])
            assertEquals(setOf("Authorization"), headers.keys)
            val payload = JSONObject(body!!)
            assertEquals("prepare", payload.getString("mode"))
            assertEquals("bn", payload.getString("language"))
            assertEquals(setOf("org","task","language","mode","reviewed"), payload.keySet())
            HttpResponse(200, """{"review_required":true,"preparation":"Check availability."}""")
        })
        assertEquals("Check availability.", api.request(session, member, "test-task", true).preparation)
    }

    @Test fun reportRequiresReviewAndReturnsSuggestionsOnly() {
        val api = GuidanceApi(Transport { method, url, headers, body ->
            assertEquals("POST", method)
            assertEquals(Config.APP_URL + "/api/public/mobile/guidance", url)
            assertEquals(mapOf("Authorization" to "Bearer test-jwt"), headers)
            val payload = JSONObject(body!!)
            assertEquals("report", payload.getString("mode"))
            assertEquals("Asked for a visit.", payload.getString("note"))
            assertEquals("connected", payload.getString("outcome"))
            assertTrue(payload.getBoolean("reviewed"))
            HttpResponse(200, """{"review_required":true,"summary":"Visit requested.","follow_up":"Check slots."}""")
        })
        val result = api.request(session, member, "test-task", false, "Asked for a visit.", "connected")
        assertEquals("Visit requested.", result.summary)
        assertEquals("Check slots.", result.followUp)
    }

    @Test fun blocksExpiredRestrictedAndWrongRoleSessions() {
        val api = GuidanceApi(Transport { _, _, _, _ -> error("Must not call service") })
        assertThrows(FreshError::class.java) { api.request(session.copy(expiresAtSeconds = 1), member, "t", false) }
        assertThrows(FreshError::class.java) { api.request(session.copy(requiresPasswordChange = true), member, "t", false) }
        assertThrows(FreshError::class.java) { api.request(session, member.copy(role = "manager"), "t", false) }
    }

    @Test fun failsClosedIfReviewFlagMissingOrServerUnavailable() {
        fun api(result: HttpResponse) = GuidanceApi(Transport { _, _, _, _ -> result })
        assertThrows(IllegalArgumentException::class.java) {
            api(HttpResponse(200, """{"preparation":"bad"}""")).request(session, member, "t", false)
        }
        val error = assertThrows(FreshError::class.java) {
            api(HttpResponse(503, "server details")).request(session, member, "t", false)
        }
        assertEquals(503, error.status)
        assertFalse(error.message.orEmpty().contains("server details"))
    }
}
