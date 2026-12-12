package space.trendflux.winflux.agent

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class WorkspacePriorityTest {
    private val now = Instant.parse("2026-12-12T08:00:00Z")
    private fun task(status: String, due: String) = JSONObject().put("status", status).put("due_at", due)

    @Test fun actionableDueCountsExcludeReviewedAndInvalidRows() {
        val tasks = listOf(
            task("assigned", "2026-12-12T07:00:00Z"),
            task("accepted", "2026-12-12T14:00:00+06:00"),
            task("revision", "2026-12-13T08:00:00Z"),
            task("submitted", "2026-12-11T08:00:00Z"),
            task("completed", "2026-12-11T08:00:00Z"),
            task("assigned", "invalid"),
            task("assigned", "2026-12-14T08:00:00Z")
        )
        assertEquals(WorkspacePriority(1, 2, 1), workspacePriority(tasks, now))
        assertEquals(3, workspaceTaskQueue(tasks, "Due", now).size)
        assertEquals(6, workspaceTaskQueue(tasks, "Open", now).size)
        assertEquals(7, workspaceTaskQueue(tasks, "All", now).size)
        assertEquals(tasks.first(), workspaceTaskQueue(tasks, "Due", now).first())
    }

    @Test fun localOffsetAndBadTimestamp() {
        assertEquals(now, parseWorkspaceInstant("2026-12-12T14:00:00+06:00"))
        assertNull(parseWorkspaceInstant("unknown"))
    }

    @Test fun searchUsesVisibleBusinessFieldsOnly() {
        val lead = JSONObject().put("name", "Test Lead").put("source", "Site Visit").put("stage", "new").put("phone", "01234567890")
        assertTrue(matchesWorkspaceLead(lead, "  TEST "))
        assertTrue(matchesWorkspaceLead(lead, "site"))
        assertTrue(matchesWorkspaceLead(lead, ""))
        assertFalse(matchesWorkspaceLead(lead, "01234567890"))
        assertFalse(matchesWorkspaceLead(lead, "missing"))
    }
}
