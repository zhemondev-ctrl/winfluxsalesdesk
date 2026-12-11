package space.trendflux.winflux.agent
import org.junit.Test
import org.junit.Assert.*
import org.json.JSONObject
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
            HttpResponse(200,JSONObject().put("access_token","token").put("user",JSONObject().put("id",u)).toString())
        },"https://test.invalid","public")
        assertEquals(FreshSession("token",u),api.signIn("WIN0001","test-only-password"))
    }
    @Test fun signInUsesSupabasePasswordContract(){
        val u="11111111-2222-3333-4444-555555555555"
        val api=FreshApi(Transport{method,url,h,body->
            assertEquals("POST",method);assertEquals("https://test.invalid/auth/v1/token?grant_type=password",url);assertEquals("public",h["apikey"]);assertNull(h["Authorization"]);assertEquals("a@example.invalid",JSONObject(body!!).getString("email"))
            HttpResponse(200,JSONObject().put("access_token","token").put("user",JSONObject().put("id",u)).toString())
        },"https://test.invalid","public")
        assertEquals(FreshSession("token",u),api.signIn("a@example.invalid","test-password"))
    }
    @Test fun rpcCarriesUserSession(){
        val api=FreshApi(Transport{method,url,h,_->assertEquals("POST",method);assertTrue(url.endsWith("/rpc/wf_create_lead"));assertEquals("Bearer token",h["Authorization"]);HttpResponse(200,"true")},"https://test.invalid","public")
        assertEquals("true",api.rpc(FreshSession("token","user"),"wf_create_lead",JSONObject()))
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
            HttpResponse(200,org.json.JSONArray().put(JSONObject().put("user_id",agent).put("display_name","Test Agent")).toString())
        },"https://test.invalid","public")
        assertEquals(listOf(FreshAgent(agent,"Test Agent")),api.team(FreshSession("token",agent),FreshMember(organization,"manager")))
    }
    @Test fun agentCannotRequestManagerTeam(){
        val organization="11111111-2222-3333-4444-555555555555"
        val api=FreshApi(Transport{_,_,_,_->throw AssertionError("Unexpected network call")},"https://test.invalid","public")
        try { api.team(FreshSession("token",organization),FreshMember(organization,"agent")); fail("Expected refusal") }
        catch(e:FreshError){ assertEquals(403,e.status) }
    }
}
