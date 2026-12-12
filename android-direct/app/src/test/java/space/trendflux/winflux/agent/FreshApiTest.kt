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
    @Test fun managerProvisionUsesRosterBoundEndpoint(){
        val api=FreshApi(Transport{method,url,h,body->
            assertEquals("POST",method)
            assertTrue(url.endsWith("/functions/v1/winflux-employee-provision"))
            assertEquals("Bearer token",h["Authorization"])
            assertEquals("WIN0001",JSONObject(body!!).getString("job_id"))
            HttpResponse(201,JSONObject().put("job_id","WIN0001").put("auth_created",true).put("membership_active",false).put("first_login_required",true).put("temporary_password","test-only-secret-123").toString())
        },"https://test.invalid","public")
        assertEquals("test-only-secret-123",api.provisionEmployee(FreshSession("token","user"),FreshMember("org","manager"),"WIN0001"))
    }
    @Test fun agentCannotProvision(){
        val api=FreshApi(Transport{_,_,_,_->throw AssertionError("Unexpected request")},"https://test.invalid","public")
        try{api.provisionEmployee(FreshSession("token","user"),FreshMember("org","agent"),"WIN0001");fail("Expected rejection")}
        catch(e:FreshError){assertEquals(403,e.status)}
    }
    @Test fun onboardingPasswordValidation(){
        assertFalse(validEmployeePassword("123456789012"))
        assertFalse(validEmployeePassword("short123"))
        assertFalse(validEmployeePassword("A!11111111-2222-3333-4444-555555555555z9"))
        assertTrue(validEmployeePassword("test-private-123"))
        assertFalse(validEmployeePassword("a1"+"ব".repeat(30)))
    }
    @Test fun pendingPasswordUpdateUsesUserToken(){
        val api=FreshApi(Transport{method,url,h,body->
            assertEquals("POST",method);assertTrue(url.endsWith("/functions/v1/winflux-employee-provision"))
            assertEquals("Bearer token",h["Authorization"])
            val payload=JSONObject(body!!)
            assertEquals("change_password",payload.getString("action"))
            assertEquals("test-temp-123",payload.getString("current_password"))
            assertEquals("test-private-123",payload.getString("password"))
            HttpResponse(200,"{\"status\":\"ready\"}")
        },"https://test.invalid","public")
        api.changeOnboardingPassword(FreshSession("token","user",true),"test-temp-123","test-private-123")
    }
    @Test fun managerApprovalUsesServiceGate(){
        val api=FreshApi(Transport{method,url,h,body->
            assertEquals("POST",method);assertTrue(url.endsWith("/functions/v1/winflux-employee-provision"))
            assertEquals("Bearer token",h["Authorization"])
            val payload=JSONObject(body!!)
            assertEquals("approve",payload.getString("action"))
            assertEquals("WIN0001",payload.getString("job_id"))
            HttpResponse(200,"{\"status\":\"approved\",\"job_id\":\"WIN0001\"}")
        },"https://test.invalid","public")
        api.approveEmployee(FreshSession("token","user"),FreshMember("org","manager"),"WIN0001")
    }
    @Test fun agentCannotApprove(){
        val api=FreshApi(Transport{_,_,_,_->throw AssertionError("Unexpected request")},"https://test.invalid","public")
        try{api.approveEmployee(FreshSession("token","user"),FreshMember("org","agent"),"WIN0001");fail("Expected rejection")}
        catch(e:FreshError){assertEquals(403,e.status)}
    }
    @Test fun onboardingStatusIsServerDerived(){
        val api=FreshApi(Transport{method,url,headers,body->
            assertEquals("POST",method);assertTrue(url.endsWith("/functions/v1/winflux-employee-provision"))
            assertEquals("Bearer token",headers["Authorization"])
            assertEquals("status",JSONObject(body!!).getString("action"))
            HttpResponse(200,"{\"status\":\"ready\"}")
        },"https://test.invalid","public")
        assertEquals("ready",api.onboardingStatus(FreshSession("token","user",true)))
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

    @Test fun lostReportResponseIsReconciledByExactScopeAndId(){
        val org="11111111-2222-3333-4444-555555555555"
        val user="22222222-3333-4444-5555-666666666666"
        val task="33333333-4444-5555-6666-777777777777"
        val report="44444444-5555-6666-7777-888888888888"
        var posts=0
        val api=FreshApi(Transport{method,url,headers,_->
            assertEquals("Bearer token",headers["Authorization"])
            if(method=="POST"){posts++;HttpResponse(409,"{\"code\":\"40001\"}")}
            else {
                assertTrue(url.contains("id=eq.$report&org_id=eq.$org&task_id=eq.$task&author_id=eq.$user"))
                HttpResponse(200,"[{\"id\":\"$report\"}]")
            }
        },"https://test.invalid","public")
        api.submitOrConfirmReport(FreshSession("token",user),org,JSONObject().put("p_org",org).put("p_task",task).put("p_report",report))
        assertEquals(1,posts)
    }
    @Test(expected=FreshError::class) fun missingReceiptDoesNotReportSuccess(){
        val id="11111111-2222-3333-4444-555555555555"
        val api=FreshApi(Transport{method,_,_,_->if(method=="POST")HttpResponse(409,"{}")else HttpResponse(200,"[]")},"https://test.invalid","public")
        api.submitOrConfirmReport(FreshSession("token",id),id,JSONObject().put("p_org",id).put("p_task",id).put("p_report",id))
    }
}
