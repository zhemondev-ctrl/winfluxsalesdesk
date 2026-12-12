package space.trendflux.winflux.agent

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class WorkspaceMetricsTest {
    @Test fun authorizedMetricsContract() {
        val org="11111111-2222-3333-4444-555555555555"
        val api=FreshApi(Transport { method,url,headers,body ->
            assertEquals("POST",method)
            assertTrue(url.endsWith("/rest/v1/rpc/wf_workspace_metrics"))
            assertEquals("Bearer token",headers["Authorization"])
            assertEquals(org,JSONObject(body!!).getString("p_org"))
            HttpResponse(200,"""{"visible_leads":151,"open_tasks":120,"overdue_tasks":4,"due_24h":9,"awaiting_review":2,"completed_tasks":12,"as_of":"2026-12-12T08:00:00Z"}""")
        },"https://test.invalid","public")
        val result=api.metrics(FreshSession("token",org),FreshMember(org,"agent"))
        assertEquals(151L,result.visibleLeads)
        assertEquals(120L,result.openTasks)
        assertEquals(4L,result.overdueTasks)
    }

    @Test(expected=FreshError::class) fun forbiddenIsNotZeroMetrics() {
        val org="11111111-2222-3333-4444-555555555555"
        val api=FreshApi(Transport{_,_,_,_->HttpResponse(403,"{}")},"https://test.invalid","public")
        api.metrics(FreshSession("token",org),FreshMember(org,"agent"))
    }
}
