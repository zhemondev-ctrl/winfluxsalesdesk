package space.trendflux.winflux.agent

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime

data class Membership(val orgName: String, val role: String, val displayName: String)

data class Lead(
    val id: String,
    val name: String,
    val phone: String,
    val source: String,
    val notes: String,
    val stage: String,
    val nextFollowUpAt: Instant?,
    val nextAction: String,
    val lastActivityAt: Instant?,
    val doNotContact: Boolean,
)

data class Contact(
    val id: Long,
    val leadId: String,
    val leadName: String,
    val channel: String,
    val result: String,
    val reason: String,
    val progressed: Boolean,
    val summary: String,
    val at: Instant?,
)

data class Brief(val known: List<String>, val missing: List<String>, val script: String, val expectedAction: String)

data class CallMark(val onCall: Boolean, val reportedAt: Instant?)

fun parseInstant(text: String?): Instant? =
    if (text.isNullOrBlank() || text == "null") null
    else try { OffsetDateTime.parse(text).toInstant() } catch (_: Exception) { null }

private fun JSONObject.text(name: String): String = if (isNull(name)) "" else optString(name, "")

fun leadOf(json: JSONObject) = Lead(
    id = json.text("id"),
    name = json.text("full_name"),
    phone = json.text("phone_e164"),
    source = json.text("source"),
    notes = json.text("notes"),
    stage = json.text("stage").ifBlank { "new" },
    nextFollowUpAt = parseInstant(json.text("next_follow_up_at")),
    nextAction = json.text("next_action"),
    lastActivityAt = parseInstant(json.text("last_activity_at")),
    doNotContact = json.optBoolean("do_not_contact", false),
)

fun contactOf(json: JSONObject) = Contact(
    id = json.optLong("id"),
    leadId = json.text("lead_id"),
    leadName = json.optJSONObject("leads")?.text("full_name") ?: "",
    channel = json.text("channel"),
    // Older entries have no result; their outcome ("spoke" / "no_answer") says the same thing.
    result = json.text("result").ifBlank { if (json.text("outcome") == "spoke") "connected" else json.text("outcome") },
    reason = json.text("reason"),
    progressed = json.optBoolean("progressed", false),
    summary = json.text("summary"),
    at = parseInstant(json.text("created_at")),
)

fun <T> JSONArray.mapObjects(read: (JSONObject) -> T): List<T> =
    (0 until length()).mapNotNull { optJSONObject(it)?.let(read) }

fun JSONArray.strings(): List<String> = (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
