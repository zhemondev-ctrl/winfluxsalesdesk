package space.trendflux.winflux.agent

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

// After-call report and sign-in rules for instant feedback on the phone. They mirror
// src/lib/call-report.ts, next-action.ts and pin-login.ts in the web app; the database functions
// (`lead_report_contact`, `pin_login_verify`) enforce the same rules whatever the phone sends.

enum class Channel(val wire: String) { CALL("call"), MESSAGE("message"), MEETING("meeting"), SITE_VISIT("site_visit") }

enum class CallResult(val wire: String) {
    CONNECTED("connected"), NO_ANSWER("no_answer"), PHONE_OFF("phone_off"), CALLBACK("callback"),
    NOT_INTERESTED("not_interested"), WRONG_NUMBER("wrong_number"), DO_NOT_CONTACT("do_not_contact");

    // These results end the lead: it is closed as lost and needs no next action.
    val terminal get() = this == WRONG_NUMBER || this == NOT_INTERESTED || this == DO_NOT_CONTACT
}

enum class Reason(val wire: String) {
    PRICE("price"), LOCATION("location"), SIZE("size"), TIMING("timing"),
    BOUGHT_ELSEWHERE("bought_elsewhere"), OTHER("other"), UNKNOWN("unknown")
}

enum class NextStep(val wire: String) {
    CALL_BACK("call_back"), SEND_DETAILS("send_details"), SITE_VISIT("site_visit"), MEETING("meeting"),
    SEND_OFFER("send_offer"), COLLECT_BOOKING("collect_booking"), OTHER("other")
}

val STAGES = listOf("new", "contacted", "qualified", "proposal", "won", "lost")
fun isClosedStage(stage: String) = stage == "won" || stage == "lost"

const val NEXT_ACTION_MAX_DAYS = 14L
const val ESCALATE_AFTER_HOURS = 24L
const val SUMMARY_MAX = 2000

// "Phone off" and "Wrong number" only describe a phone call.
fun resultsFor(channel: Channel): List<CallResult> = CallResult.entries.filter {
    channel == Channel.CALL || (it != CallResult.PHONE_OFF && it != CallResult.WRONG_NUMBER)
}

data class ReportDraft(
    val channel: Channel = Channel.CALL,
    val result: CallResult? = null,
    val progressed: Boolean = false,
    val summary: String = "",
    val reason: Reason? = null,
    val verified: Boolean = false,
    val stage: String = "new",
    val nextAction: NextStep? = null,
    val nextDueAt: Instant? = null,
)

// A paused, unsent draft is retained in memory only until session end.
fun ReportDraft.hasReportWork(): Boolean =
    result != null || summary.isNotBlank() || channel != Channel.CALL ||
        reason != null || verified || progressed || nextAction != null || nextDueAt != null

enum class ReportField { RESULT, SUMMARY, REASON, VERIFIED, NEXT_ACTION, NEXT_DUE }
enum class ReportProblem {
    RESULT_REQUIRED, CALL_ONLY, NOTE_REQUIRED, NOTE_TOO_LONG, REASON_REQUIRED, VERIFY_WRONG_NUMBER,
    NEXT_ACTION_REQUIRED, DEADLINE_REQUIRED, CALLBACK_TIME_REQUIRED, DEADLINE_PAST, DEADLINE_TOO_FAR
}

fun closesLead(draft: ReportDraft): Boolean = draft.result?.terminal == true || isClosedStage(draft.stage)

// Field-by-field problems; an empty map means the report can be sent.
fun reportErrors(draft: ReportDraft, now: Instant): Map<ReportField, ReportProblem> {
    val errors = LinkedHashMap<ReportField, ReportProblem>()
    val result = draft.result
    if (result == null) {
        errors[ReportField.RESULT] = ReportProblem.RESULT_REQUIRED
        return errors
    }
    val summary = draft.summary.trim()
    if (result !in resultsFor(draft.channel)) errors[ReportField.RESULT] = ReportProblem.CALL_ONLY
    if (result == CallResult.WRONG_NUMBER && !draft.verified) errors[ReportField.VERIFIED] = ReportProblem.VERIFY_WRONG_NUMBER
    if (result == CallResult.NOT_INTERESTED && draft.reason == null) errors[ReportField.REASON] = ReportProblem.REASON_REQUIRED
    val needsNote = result == CallResult.CONNECTED || result == CallResult.DO_NOT_CONTACT ||
        (result == CallResult.NOT_INTERESTED && draft.reason == Reason.OTHER)
    if (needsNote && summary.isEmpty()) errors[ReportField.SUMMARY] = ReportProblem.NOTE_REQUIRED
    else if (summary.length > SUMMARY_MAX) errors[ReportField.SUMMARY] = ReportProblem.NOTE_TOO_LONG
    if (closesLead(draft)) return errors

    val callback = result == CallResult.CALLBACK
    if (!callback && draft.nextAction == null) errors[ReportField.NEXT_ACTION] = ReportProblem.NEXT_ACTION_REQUIRED
    val due = draft.nextDueAt
    if (due == null) errors[ReportField.NEXT_DUE] =
        if (callback) ReportProblem.CALLBACK_TIME_REQUIRED else ReportProblem.DEADLINE_REQUIRED
    else if (!due.isAfter(now)) errors[ReportField.NEXT_DUE] = ReportProblem.DEADLINE_PAST
    else if (due.isAfter(now.plus(Duration.ofDays(NEXT_ACTION_MAX_DAYS)))) errors[ReportField.NEXT_DUE] = ReportProblem.DEADLINE_TOO_FAR
    return errors
}

// The next action and deadline proposed after a result. A callback has no proposed time: the
// agent must enter the time the client asked for.
fun suggestAfter(result: CallResult, progressed: Boolean, now: Instant): Pair<NextStep?, Instant?> = when {
    result.terminal -> null to null
    result == CallResult.CALLBACK -> NextStep.CALL_BACK to null
    result == CallResult.NO_ANSWER -> NextStep.CALL_BACK to now.plus(Duration.ofHours(4))
    result == CallResult.PHONE_OFF -> NextStep.CALL_BACK to now.plus(Duration.ofHours(24))
    progressed -> NextStep.SEND_DETAILS to now.plus(Duration.ofHours(24))
    else -> NextStep.CALL_BACK to now.plus(Duration.ofHours(72))
}

enum class ActionStatus { NONE, ESCALATED, OVERDUE, TODAY, UPCOMING }

// Where an open lead's next action stands. ESCALATED means it is late enough to reach the manager.
fun actionStatus(at: Instant?, now: Instant, zone: ZoneId): ActionStatus {
    if (at == null) return ActionStatus.NONE
    if (at.isBefore(now)) {
        return if (Duration.between(at, now) > Duration.ofHours(ESCALATE_AFTER_HOURS)) ActionStatus.ESCALATED
        else ActionStatus.OVERDUE
    }
    val endOfDay = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
    return if (at.isBefore(endOfDay)) ActionStatus.TODAY else ActionStatus.UPCOMING
}

private val URGENCY = listOf(ActionStatus.ESCALATED, ActionStatus.OVERDUE, ActionStatus.TODAY, ActionStatus.NONE, ActionStatus.UPCOMING)

// Most urgent first: latest-running deadlines, then leads with no plan, then what comes later.
fun <T> byUrgency(leads: List<T>, now: Instant, zone: ZoneId, due: (T) -> Instant?): List<T> =
    leads.sortedWith(compareBy<T> { URGENCY.indexOf(actionStatus(due(it), now, zone)) }.thenBy { due(it) ?: Instant.MAX })

fun normalizeLoginId(text: String) = text.trim().lowercase()
fun loginIdOk(text: String) = Regex("^[a-z0-9]{4,12}$").matches(normalizeLoginId(text))
// Normalize localized keyboard digits before validating the existing ASCII-only server contract.
fun pinInput(text: String): String = text.mapNotNull { it.digitToIntOrNull() }.take(6).joinToString("")
fun pinShapeOk(pin: String) = Regex("^[0-9]{6}$").matches(pin)

// Same rule as the database function `pin_is_acceptable`.
fun pinStrongEnough(pin: String): Boolean =
    pinShapeOk(pin) && pin.toSet().size > 1 && pin !in setOf("123456", "654321", "012345", "543210")

// A live "on a call" mark is believed only this long after the phone last reported it.
const val CALL_SIGNAL_MAX_AGE_SECONDS = 90L
const val CALL_HEARTBEAT_MS = 45_000L
const val CALL_MAX_MINUTES = 60L
