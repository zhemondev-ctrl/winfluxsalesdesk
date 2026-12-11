package space.trendflux.winflux.agent
import org.junit.Test
import org.junit.Assert.*
import org.json.JSONObject
class FreshApiTest {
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
}
