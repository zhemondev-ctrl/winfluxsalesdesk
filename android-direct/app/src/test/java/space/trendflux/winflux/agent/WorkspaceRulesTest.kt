package space.trendflux.winflux.agent

import java.time.Instant
import java.time.ZoneId
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class WorkspaceRulesTest {
    @Test fun dialOnlyActiveOwnedConsentedBusinessLeads() {
        val lead = JSONObject().put("stage", "assigned").put("owner_id", "a")
            .put("contact_permitted", true).put("phone", "+8801700000000")
        assertEquals("+8801700000000", dialTarget(lead, "a"))
        assertNull(dialTarget(lead, "b"))
        assertNull(dialTarget(lead.put("contact_permitted", false), "a"))
        assertNull(dialTarget(lead.put("contact_permitted", "true"), "a"))
        lead.put("contact_permitted", true)
        for (stage in listOf("new", "closed", "lost", "unknown")) {
            assertNull(dialTarget(lead.put("stage", stage), "a"))
        }
        assertNull(dialTarget(lead.put("stage", "qualified").put("phone", "tel:*42#"), "a"))
    }

    @Test fun onlyLatestMatchingSubmittedReportCanBeReviewed() {
        val task = JSONObject().put("org_id", "o").put("id", "t").put("owner_id", "a").put("status", "submitted")
        val report = JSONObject().put("org_id", "o").put("task_id", "t").put("author_id", "a").put("reviewed_note", "ok")
        assertTrue(reviewableReport(task, report))
        for (field in listOf("org_id", "task_id", "author_id")) {
            assertFalse(reviewableReport(task, JSONObject(report.toString()).put(field, "other")))
        }
        assertFalse(reviewableReport(task, JSONObject(report.toString()).put("reviewed_note", JSONObject.NULL)))
        assertFalse(reviewableReport(task.put("status", "completed"), report))
    }

    @Test fun scheduleRequiresFutureAndRendersLocalDay() {
        val now = Instant.parse("2026-12-14T18:30:00Z")
        assertNull(futureInstant(now.toString(), now))
        assertNull(futureInstant("tomorrow", now))
        assertNull(futureInstant(now.minusSeconds(1).toString(), now))
        assertEquals(now.plusSeconds(60), futureInstant("2026-12-15T00:31:00+06:00", now))
        assertTrue(localTimeLabel(now.toString(), ZoneId.of("Asia/Dhaka")).contains("00:30"))
        assertEquals("—", localTimeLabel("invalid"))
    }
}
