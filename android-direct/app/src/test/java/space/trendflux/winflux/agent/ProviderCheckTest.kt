package space.trendflux.winflux.agent

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ProviderCheckTest {
    private val org = "11111111-2222-3333-4444-555555555555"
    @Test fun sendsManagerScopedReadOnlyCheck() {
        val api=FreshApi(Transport { method,url,headers,body ->
            assertEquals("POST",method)
            assertTrue(url.endsWith("/functions/v1/winflux-provider-check"))
            assertEquals("Bearer token",headers["Authorization"])
            val payload=JSONObject(body!!)
            assertEquals(org,payload.getString("org_id"))
            assertEquals("probe",payload.getString("action"))
            assertEquals("openai",payload.getString("provider"))
            HttpResponse(200,"""{"provider":"openai","status":"not_configured"}""")
        },"https://test.invalid","public")
        assertEquals("not_configured",api.providerCheck(FreshSession("token",org),FreshMember(org,"manager"),"openai").getString("status"))
    }
    @Test(expected=FreshError::class) fun agentDeniedBeforeNetwork() {
        val api=FreshApi(Transport { _,_,_,_ -> throw AssertionError("network not expected") },"https://test.invalid","public")
        api.providerCheck(FreshSession("token",org),FreshMember(org,"agent"))
    }
}
