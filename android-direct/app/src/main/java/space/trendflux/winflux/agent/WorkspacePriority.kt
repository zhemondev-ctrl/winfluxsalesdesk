package space.trendflux.winflux.agent

import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime

internal fun parseWorkspaceInstant(value: String): Instant? =
    runCatching { Instant.parse(value) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(value).toInstant() }.getOrNull()

internal fun workspaceTaskActionable(status: String): Boolean =
    status in setOf("assigned", "accepted", "revision")

internal data class WorkspacePriority(val overdue: Int, val dueWithin24h: Int, val awaitingReview: Int)

internal fun workspacePriority(tasks: List<JSONObject>, now: Instant): WorkspacePriority {
    val deadlines = tasks.filter { workspaceTaskActionable(it.optString("status")) }
        .mapNotNull { parseWorkspaceInstant(it.optString("due_at")) }
    return WorkspacePriority(
        overdue = deadlines.count { it.isBefore(now) },
        dueWithin24h = deadlines.count { !it.isBefore(now) && !it.isAfter(now.plusSeconds(86400)) },
        awaitingReview = tasks.count { it.optString("status") == "submitted" },
    )
}

internal fun workspaceTaskQueue(tasks: List<JSONObject>, filter: String, now: Instant): List<JSONObject> =
    tasks.filter { task ->
        val status = task.optString("status")
        when (filter) {
            "All" -> true
            "Due" -> workspaceTaskActionable(status) &&
                (parseWorkspaceInstant(task.optString("due_at"))?.let { !it.isAfter(now.plusSeconds(86400)) } == true)
            else -> status in setOf("assigned", "accepted", "revision", "submitted")
        }
    }.sortedWith(compareBy<JSONObject> {
        if (workspaceTaskActionable(it.optString("status"))) 0 else 1
    }.thenBy { parseWorkspaceInstant(it.optString("due_at")) ?: Instant.MAX })

internal fun matchesWorkspaceLead(lead: JSONObject, query: String): Boolean {
    val value = query.trim()
    return value.isEmpty() || listOf("name", "stage", "source").any {
        lead.optString(it).contains(value, ignoreCase = true)
    }
}
