package space.trendflux.winflux.agent

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.json.JSONObject

/** Only a currently assigned business contact may be passed to ACTION_DIAL. */
internal fun dialTarget(lead: JSONObject, employee: String): String? {
    if (employee.isBlank() || lead.optString("owner_id") != employee ||
        lead.opt("contact_permitted") != true ||
        lead.optString("stage") !in setOf("assigned", "contacted", "qualified", "visit", "proposal")
    ) return null
    return normalizedBusinessPhone(lead.optString("phone"))
}

internal fun futureInstant(value: String, now: Instant = Instant.now()): Instant? =
    runCatching { Instant.parse(value) }.getOrNull()?.takeIf { it.isAfter(now) }

internal fun localTimeLabel(value: String, zone: ZoneId = ZoneId.systemDefault()): String =
    runCatching {
        DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm z").withZone(zone).format(Instant.parse(value))
    }.getOrDefault("—")

internal fun reviewableReport(task: JSONObject, report: JSONObject): Boolean =
    task.optString("status") == "submitted" && task.optString("id").isNotBlank() &&
        task.optString("org_id").isNotBlank() && task.optString("org_id") == report.optString("org_id") &&
        task.optString("id") == report.optString("task_id") &&
        task.optString("owner_id").isNotBlank() && task.optString("owner_id") == report.optString("author_id") &&
        !report.isNull("reviewed_note") && report.optString("reviewed_note").isNotBlank()
