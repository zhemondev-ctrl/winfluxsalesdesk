package space.trendflux.winflux.agent
import org.junit.Test
import org.junit.Assert.*
import org.json.JSONObject
import org.json.JSONArray
class FreshApiTest {
    @Test fun employeeIdNormalizesWithoutUsingPhone(){
        assertEquals("win0001@staff-login.trendflux.space",employeeLoginAddress(" win0001 "))
        assertEquals("worker@example.invalid",employeeLoginAddress("worker@example.invalid"))
        assertNull(employeeLoginAddress("WIN1"))
        assertNull(employeeLoginAddress("01234567890"))
        assertNull(employeeLoginAddress("WIN0001 @example.invalid"))
    }
    @Test fun employeeIdUsesExistingPasswordEndpoint(){
        val u="11111111-2222-3333-4444-555555555555"
        val api=FreshApi(Transport{_,url,_,body->
            assertTrue(url.endsWith("/auth/v1/token?grant_type=password"))
            val payload=JSONObject(body!!)
            assertEquals("win0001@staff-login.trendflux.space",payload.getString("email"))
            assertEquals("test-only-password",payload.getString("password"))
            HttpResponse(200,JSONObject().put("access_token","token").put("expires_at",4102444800L).put("user",JSONObject().put("id",u)).toString())
        },"https://test.invalid","public")
        assertEquals(FreshSession("token",u,4102444800L),api.signIn("WIN0001","test-only-password"))
    }
    @Test fun signInUsesSupabasePasswordContract(){
        val u="11111111-2222-3333-4444-555555555555"
        val api=FreshApi(Transport{method,url,h,body->
            assertEquals("POST",method);assertEquals("https://test.invalid/auth/v1/token?grant_type=password",url);assertEquals("public",h["apikey"]);assertNull(h["Authorization"]);assertEquals("a@example.invalid",JSONObject(body!!).getString("email"))
            HttpResponse(200,JSONObject().put("access_token","token").put("expires_at",4102444800L).put("user",JSONObject().put("id",u)).toString())
        },"https://test.invalid","public")
        assertEquals(FreshSession("token",u,4102444800L),api.signIn("a@example.invalid","test-password"))
    }
    @Test fun rpcCarriesUserSession(){
        val api=FreshApi(Transport{method,url,h,_->assertEquals("POST",method);assertTrue(url.endsWith("/rpc/wf_create_lead"));assertEquals("Bearer token",h["Authorization"]);HttpResponse(200,JSONObject.quote(user))},"https://test.invalid","public")
        assertEquals(JSONObject.quote(user),api.rpc(session,"wf_create_lead",JSONObject().put("p_id",user)))
    }
    @Test(expected=FreshError::class) fun refusedAuth(){FreshApi(Transport{_,_,_,_->HttpResponse(401,"{}")},"https://test.invalid","public").signIn("a@example.invalid","test")}

    @Test fun teamUsesManagerScopedRpc(){
        val organization="11111111-2222-3333-4444-555555555555"
        val agent="22222222-3333-4444-5555-666666666666"
        val api=FreshApi(Transport{method,url,h,body->
            assertEquals("POST",method)
            assertEquals("https://test.invalid/rest/v1/rpc/wf_team",url)
            assertEquals("Bearer token",h["Authorization"])
            assertEquals(organization,JSONObject(body!!).getString("p_org"))
            HttpResponse(200,JSONArray().put(JSONObject().put("user_id",agent).put("display_name","Test Agent")).toString())
        },"https://test.invalid","public")
        assertEquals(listOf(FreshAgent(agent,"Test Agent")),api.team(FreshSession("token",agent),FreshMember(organization,"manager")))
    }
    @Test fun agentCannotRequestManagerTeam(){
        val organization="11111111-2222-3333-4444-555555555555"
        val api=FreshApi(Transport{_,_,_,_->throw AssertionError("Unexpected network call")},"https://test.invalid","public")
        try { api.team(FreshSession("token",organization),FreshMember(organization,"agent")); fail("Expected refusal") }
        catch(e:FreshError){ assertEquals(403,e.status) }
    }

    private val user = "11111111-2222-3333-4444-555555555555"
    private val org = "11111111-2222-3333-4444-555555555556"
    private val session = FreshSession("token", user)
    private fun fake(transport: Transport) = FreshApi(transport, "https://test.invalid", "public")
    private fun authResult() = JSONObject().put("access_token", "token").put("expires_in", 1800)
        .put("user", JSONObject().put("id", user))

    @Test fun adminMarkedAccountNeedsNewPasswordBeforeAnyCrmAccess() {
        val result = authResult()
        result.getJSONObject("user")
            .put("app_metadata", JSONObject().put("wf_must_change_password", true))
            .put("user_metadata", JSONObject().put("wf_must_change_password", false))
        val api = fake { method, url, headers, body ->
            when (url.removePrefix("https://test.invalid")) {
                "/auth/v1/token?grant_type=password" -> HttpResponse(200, result.toString())
                "/auth/v1/user" -> {
                    assertEquals("PUT", method)
                    assertEquals("Bearer token", headers["Authorization"])
                    val payload = JSONObject(body!!)
                    assertEquals(1, payload.length())
                    assertEquals("a new test passphrase", payload.getString("password"))
                    HttpResponse(200, JSONObject().put("id", user).toString())
                }
                else -> throw AssertionError("Unexpected request")
            }
        }
        val pending = api.signIn("WIN1234", "temporary")
        assertTrue(pending.requiresPasswordChange)
        assertTrue(pending.remainingMillis() in 1L..1800000L)
        assertFalse(pending.toString().contains("token"))
        assertEquals(403, assertThrows(FreshError::class.java) { api.members(pending) }.status)
        assertEquals(400, assertThrows(FreshError::class.java) { api.changePassword(pending, "short") }.status)
        api.changePassword(pending, "a new test passphrase")
        // The previous token does not acquire permission to read the CRM.
        assertEquals(403, assertThrows(FreshError::class.java) { api.members(pending) }.status)
    }

    @Test fun rejectsInvalidSignInReceiptsAndExpiredSessions() {
        val missing = authResult().apply { remove("expires_in") }
        for (response in listOf(missing, authResult().put("expires_at", 1L),
                authResult().put("access_token", "token\r\nx"))) {
            val api = fake { _, _, _, _ -> HttpResponse(200, response.toString()) }
            assertEquals(401, assertThrows(FreshError::class.java) { api.signIn("WIN1234", "test") }.status)
        }
        val api = fake { _, _, _, _ -> throw AssertionError("Expired credentials sent") }
        assertEquals(401, assertThrows(FreshError::class.java) { api.members(session.copy(expiresAtSeconds = 0)) }.status)
        val remote = fake { _, _, _, _ -> HttpResponse(401, "{}") }
        assertEquals(401, assertThrows(FreshError::class.java) { remote.members(session) }.status)
    }

    @Test fun noImplicitReplayOnTimeoutRedirectDuplicateOrVersionConflict() {
        val request = JSONObject().put("p_report", user)
        var calls = 0
        val offline = fake { _, _, _, _ -> calls++; throw java.net.SocketTimeoutException() }
        assertThrows(java.io.IOException::class.java) { offline.rpc(session, "wf_submit_report", request) }
        assertEquals(1, calls)
        for ((status, code) in listOf(307 to "", 409 to "23505", 500 to "40001", 403 to "42501")) {
            calls = 0
            val api = fake { _, _, _, _ -> calls++; HttpResponse(status, JSONObject().put("code", code).toString()) }
            val failure = assertThrows(FreshError::class.java) { api.rpc(session, "wf_submit_report", request) }
            assertEquals(status, failure.status)
            assertEquals(code, failure.code)
            assertEquals(1, calls)
        }
        assertThrows(java.io.IOException::class.java) {
            UrlTransport().send("POST", "http://test.invalid", emptyMap(), "{}")
        }
    }

    @Test fun onlyExpectedRpcReceiptCountsAsSuccess() {
        val approved = fake { _, _, _, _ -> HttpResponse(200, "3") }
        val body = JSONObject().put("p_version", 2)
        assertEquals("3", approved.rpc(session, "wf_advance_lead", body))
        assertThrows(IllegalArgumentException::class.java) { approved.rpc(session, "other", body) }
        assertEquals(502, assertThrows(FreshError::class.java) {
            approved.rpc(session, "wf_transition_task", body.put("p_version", 4))
        }.status)
        val property = fake { _, _, _, _ -> HttpResponse(200, JSONObject.quote(org)) }
        assertEquals(502, assertThrows(FreshError::class.java) {
            property.rpc(session, "wf_create_property", JSONObject().put("p_id", user))
        }.status)
    }

    @Test fun clientRoleWrongTenantAndChangedMembershipDoNotOpenWorkspace() {
        for (role in listOf("client", "agent", "manager")) {
            val api = fake { _, url, _, _ ->
                assertTrue(url.contains("wf_members?"))
                assertTrue(url.contains("user_id=eq.$user&active=eq.true"))
                HttpResponse(200, """[{"org_id":"$org","role":"$role"}]""")
            }
            val member = if (role == "manager") FreshMember(user, role) else FreshMember(org, "manager")
            assertEquals(403, assertThrows(FreshError::class.java) { api.load(session, member) }.status)
            if (role == "client") assertTrue(api.members(session).isEmpty())
        }
    }

    @Test fun managerReviewUsesLatestReportFromEachTaskSnapshot() {
        var expected = "correct"
        val queries = mutableListOf<String>()
        val api = fake { _, url, _, _ ->
            val path = url.substringAfter("/rest/v1/")
            queries += path
            val result = when {
                path.startsWith("wf_members?") -> """[{"org_id":"$org","role":"manager"}]"""
                path.startsWith("rpc/wf_team") -> "[]"
                else -> {
                    assertTrue(path.contains("org_id=eq.$org"))
                    when {
                        path.contains("status=eq.submitted") -> {
                            assertTrue(path.contains("wf_reports!wf_reports_org_id_task_id_fkey(*)"))
                            assertTrue(path.contains("wf_reports.order=created_at.desc,id.desc&wf_reports.limit=1"))
                            """[{"org_id":"$org","id":"review","latest_report_id":"$expected","wf_reports":[{"id":"correct","org_id":"$org","task_id":"review"}]}]"""
                        }
                        path.contains("status=not.in.") -> """[{"org_id":"$org","id":"active"}]"""
                        path.contains("status=eq.completed") -> {
                            assertTrue(path.contains("limit=98"))
                            """[{"org_id":"$org","id":"done"}]"""
                        }
                        else -> "[]"
                    }
                }
            }
            HttpResponse(200, result)
        }
        val loaded = api.load(session, FreshMember(org, "manager"))
        assertEquals(listOf("review", "active", "done"), loaded.tasks.map { it.getString("id") })
        assertEquals("review", loaded.reports.single().getString("task_id"))
        assertFalse(queries.any { it.startsWith("wf_reports?") })
        expected = "mismatch"
        assertEquals(409, assertThrows(FreshError::class.java) {
            api.load(session, FreshMember(org, "manager"))
        }.status)
    }

    @Test fun agentCannotReadManagementDataOrAcceptMixedTenantResults() {
        var mixed = false
        val api = fake { _, url, _, _ ->
            assertFalse(url.contains("wf_team") || url.contains("wf_audit"))
            val result = when {
                url.contains("wf_members?") -> """[{"org_id":"$org","role":"agent"}]"""
                mixed && url.contains("wf_leads?") -> """[{"org_id":"$user","id":"wrong"}]"""
                else -> "[]"
            }
            HttpResponse(200, result)
        }
        val agent = FreshMember(org, "agent")
        assertTrue(api.load(session, agent).audit.isEmpty())
        mixed = true
        assertEquals(403, assertThrows(FreshError::class.java) { api.load(session, agent) }.status)
    }

    @Test fun dialRechecksCurrentAgentAndLeadConsentBeforeOpening() {
        val id = "11111111-2222-3333-4444-555555555557"
        val member = FreshMember(org, "agent")
        val lead = JSONObject().put("org_id", org).put("id", id).put("owner_id", user)
            .put("contact_permitted", true).put("stage", "assigned").put("phone", "+12025550100")
        val fresh = JSONObject(lead.toString())
        val api = fake { method, url, _, _ ->
            assertEquals("GET", method)
            val row = if (url.contains("/wf_members?")) JSONObject().put("org_id", org).put("role", "agent")
            else {
                assertTrue(url.contains("id=eq.$id&owner_id=eq.$user&contact_permitted=eq.true"))
                fresh
            }
            HttpResponse(200, JSONArray().put(row).toString())
        }
        assertEquals("+12025550100", api.confirmDial(session, member, lead))
        for ((field, value) in listOf("stage" to "lost", "owner_id" to id, "phone" to "+12025550102",
                "contact_permitted" to false, "org_id" to user)) {
            fresh.put(field, value)
            assertEquals(403, assertThrows(FreshError::class.java) { api.confirmDial(session, member, lead) }.status)
            fresh.put(field, lead.get(field))
        }
    }
}
