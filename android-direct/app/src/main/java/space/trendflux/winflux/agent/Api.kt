package space.trendflux.winflux.agent

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant
import java.util.UUID

enum class Problem { OFFLINE, SIGNED_OUT, REFUSED, SERVER }

sealed interface Reply<out T> {
    data class Ok<T>(val value: T) : Reply<T>
    // `code` is the server's own refusal word (for example "do_not_contact"), empty when unknown.
    data class Fail(val problem: Problem, val code: String = "") : Reply<Nothing>
}

enum class SignInState { OK, PIN_CHANGE_REQUIRED, PIN_EXPIRED, SESSION_ENDED }

// Everything the app asks the WinFlux backend. Sign-in and AI guidance go to the WinFlux server;
// reads and reports go to its data service under the signed-in person's own session, where the
// database decides what that person may see and change. The app holds no privileged key.
class WinFluxApi(
    private val transport: Transport,
    private val store: SessionStore,
    private val appUrl: String = Config.APP_URL,
    private val dataUrl: String = Config.DATA_URL,
    private val publicKey: String = Config.PUBLIC_KEY,
) {
    val session: Session? get() = store.load()

    // Employee ID + PIN. Ok(true) means the starting PIN must be replaced before anything else.
    fun signIn(loginId: String, pin: String): Reply<Boolean> {
        val body = JSONObject().put("loginId", normalizeLoginId(loginId)).put("pin", pin).toString()
        val response = try {
            transport.send("POST", "$appUrl/api/public/mobile/pin-sign-in", emptyMap(), body)
        } catch (_: IOException) {
            return Reply.Fail(Problem.OFFLINE)
        }
        val json = jsonObject(response.body) ?: return Reply.Fail(Problem.SERVER)
        if (!json.optBoolean("ok")) {
            val code = json.optString("code")
            return if (code.isBlank() || response.status >= 500) Reply.Fail(Problem.SERVER) else Reply.Fail(Problem.REFUSED, code)
        }
        if (response.status !in 200..299) return Reply.Fail(Problem.SERVER)
        val access = json.optString("accessToken")
        val refresh = json.optString("refreshToken")
        val userId = userIdOf(access) ?: return Reply.Fail(Problem.SERVER)
        if (refresh.isBlank() || !isUuid(userId)) return Reply.Fail(Problem.SERVER)
        store.save(Session(access, refresh, userId))
        return Reply.Ok(json.optBoolean("mustChange"))
    }

    fun signOut() {
        val current = store.load()
        store.clear()
        if (current != null) try {
            transport.send("POST", "$dataUrl/auth/v1/logout?scope=local", headers(current.accessToken), "{}")
        } catch (_: IOException) {
            // The phone has already forgotten the session; the server copy expires by itself.
        }
    }

    fun signInState(): Reply<SignInState> = rpc("my_sign_in_state", JSONObject()).flatMap { text ->
        when (text.trim().trim('"')) {
            "ok" -> Reply.Ok(SignInState.OK)
            "pin_change_required" -> Reply.Ok(SignInState.PIN_CHANGE_REQUIRED)
            "pin_expired" -> Reply.Ok(SignInState.PIN_EXPIRED)
            "session_ended" -> Reply.Ok(SignInState.SESSION_ENDED)
            else -> Reply.Fail(Problem.SERVER)
        }
    }

    fun changePin(current: String, next: String): Reply<Unit> =
        when (val reply = rpc("agent_login_change_pin", JSONObject().put("p_current", current).put("p_new", next))) {
            is Reply.Fail -> reply
            is Reply.Ok -> when (val verdict = reply.value.trim().trim('"')) {
                "ok" -> Reply.Ok(Unit)
                "locked", "expired" -> Reply.Fail(Problem.REFUSED, verdict)
                else -> Reply.Fail(Problem.REFUSED, "invalid")
            }
        }

    fun membership(): Reply<Membership?> {
        val userId = store.load()?.userId ?: return Reply.Fail(Problem.SIGNED_OUT)
        return get("org_members?select=role,display_name,organizations(name)&user_id=eq.$userId&active=eq.true&limit=1").map { text ->
            JSONArray(text).optJSONObject(0)?.let {
                Membership(it.optJSONObject("organizations")?.optString("name") ?: "", it.optString("role"), it.optString("display_name"))
            }
        }
    }

    // Open leads assigned to the signed-in person. The database returns only leads they may see.
    fun myLeads(): Reply<List<Lead>> {
        val userId = store.load()?.userId ?: return Reply.Fail(Problem.SIGNED_OUT)
        return get("leads?select=$LEAD_COLUMNS&assigned_to=eq.$userId&stage=not.in.(won,lost)&order=next_follow_up_at.asc.nullslast&limit=300")
            .map { JSONArray(it).mapObjects(::leadOf) }
    }

    // One lead, or Ok(null) when it does not exist or this person may not see it.
    fun lead(id: String): Reply<Lead?> {
        if (!isUuid(id)) return Reply.Ok(null)
        return get("leads?select=$LEAD_COLUMNS&id=eq.$id&limit=1").map { JSONArray(it).optJSONObject(0)?.let(::leadOf) }
    }

    fun contacts(leadId: String): Reply<List<Contact>> {
        if (!isUuid(leadId)) return Reply.Ok(emptyList())
        return get("lead_activities?select=$CONTACT_COLUMNS&lead_id=eq.$leadId&order=id.desc&limit=50")
            .map { JSONArray(it).mapObjects(::contactOf) }
    }

    // The signed-in person's own reports since `since`, newest first.
    fun myContacts(since: Instant): Reply<List<Contact>> {
        val userId = store.load()?.userId ?: return Reply.Fail(Problem.SIGNED_OUT)
        val from = URLEncoder.encode(since.toString(), "UTF-8")
        return get("lead_activities?select=$CONTACT_COLUMNS,leads(full_name)&actor_id=eq.$userId&created_at=gte.$from&order=id.desc&limit=200")
            .map { JSONArray(it).mapObjects(::contactOf) }
    }

    // Saves the after-call report, the lead's next action and its history in one step.
    // Ok(true) means this same report was already saved earlier and was not saved twice.
    fun report(leadId: String, reportId: UUID, draft: ReportDraft): Reply<Boolean> {
        val result = draft.result ?: return Reply.Fail(Problem.REFUSED, "invalid_activity")
        val closing = closesLead(draft)
        val body = JSONObject()
            .put("p_lead_id", leadId)
            .put("p_report_id", reportId.toString())
            .put("p_channel", draft.channel.wire)
            .put("p_result", result.wire)
            .put("p_progressed", draft.progressed)
            .put("p_summary", draft.summary.trim())
            .put("p_reason", draft.reason?.wire ?: "")
            .put("p_verified", draft.verified)
            .put("p_stage", draft.stage)
            .put("p_next_action", if (closing) "" else draft.nextAction?.wire ?: "")
        if (!closing && draft.nextDueAt != null) body.put("p_next_due_at", draft.nextDueAt.toString())
        return rpc("lead_report_contact", body).flatMap {
            when (it.trim().trim('"')) {
                "saved" -> Reply.Ok(false)
                "already_saved" -> Reply.Ok(true)
                else -> Reply.Fail(Problem.SERVER)
            }
        }
    }

    // The agent's own "I am on a call" mark, set only by their tap. Never inferred from dialling.
    fun reportCall(onCall: Boolean): Reply<Unit> =
        rpc("call_signal_report", JSONObject().put("p_state", if (onCall) "on_call" else "idle")).map { }

    fun myCallMark(): Reply<CallMark?> {
        val userId = store.load()?.userId ?: return Reply.Fail(Problem.SIGNED_OUT)
        return get("call_signals?select=state,reported_at&user_id=eq.$userId&limit=1").map { text ->
            JSONArray(text).optJSONObject(0)?.let { CallMark(it.optString("state") == "on_call", parseInstant(it.optString("reported_at"))) }
        }
    }

    // Before-call guidance drafted by the WinFlux server's AI from the lead's own record.
    fun callBrief(leadId: String, bengali: Boolean, reviewNote: String? = null, reviewResult: String? = null): Reply<Brief> {
        val payload = JSONObject().put("leadId", leadId).put("language", if (bengali) "bn" else "en")
        if (reviewNote != null) payload.put("review", JSONObject().put("note", reviewNote).put("result", reviewResult))
        val body = payload.toString()
        return authed { token -> transport.send("POST", "$appUrl/api/public/mobile/call-brief", mapOf("Authorization" to "Bearer $token"), body) }
            .flatMap { text ->
                val json = jsonObject(text) ?: return@flatMap Reply.Fail(Problem.SERVER)
                if (!json.optBoolean("ok")) return@flatMap Reply.Fail(Problem.REFUSED, json.optString("reason"))
                if (reviewNote != null && !json.optBoolean("reviewed")) return@flatMap Reply.Fail(Problem.SERVER)
                val brief = json.optJSONObject("brief") ?: return@flatMap Reply.Fail(Problem.SERVER)
                Reply.Ok(
                    Brief(
                        brief.optJSONArray("known")?.strings() ?: emptyList(),
                        brief.optJSONArray("missing")?.strings() ?: emptyList(),
                        brief.optString("script"),
                        brief.optString("expectedAction"),
                    ),
                )
            }
    }

    private fun get(path: String): Reply<String> =
        authed { token -> transport.send("GET", "$dataUrl/rest/v1/$path", headers(token), null) }

    private fun rpc(name: String, body: JSONObject): Reply<String> =
        authed { token -> transport.send("POST", "$dataUrl/rest/v1/rpc/$name", headers(token), body.toString()) }

    private fun headers(token: String) = mapOf("apikey" to publicKey, "Authorization" to "Bearer $token")

    // Runs one request as the signed-in person. An expired session is renewed once and the request
    // repeated; a session the server no longer accepts is forgotten.
    private fun authed(call: (String) -> HttpResponse): Reply<String> {
        val first = store.load() ?: return Reply.Fail(Problem.SIGNED_OUT)
        return try {
            var response = call(first.accessToken)
            if (response.status == 401) {
                val renewed = renew(first.accessToken) ?: return Reply.Fail(Problem.SIGNED_OUT)
                response = call(renewed.accessToken)
                if (response.status == 401) {
                    store.clear()
                    return Reply.Fail(Problem.SIGNED_OUT)
                }
            }
            // A refusal is recognised by the database's own word, whatever status carries it.
            if (response.status in 200..299) Reply.Ok(response.body) else refusal(response.body)
        } catch (_: IOException) {
            Reply.Fail(Problem.OFFLINE)
        } catch (_: org.json.JSONException) {
            Reply.Fail(Problem.SERVER)
        }
    }

    // Swaps the stored session for a fresh one. Returns null (and forgets the session) when the
    // server refuses; throws IOException when it cannot be reached, leaving the session in place.
    @Synchronized
    private fun renew(staleAccessToken: String): Session? {
        val current = store.load() ?: return null
        if (current.accessToken != staleAccessToken) return current // another request already renewed it
        val body = JSONObject().put("refresh_token", current.refreshToken).toString()
        val response = transport.send("POST", "$dataUrl/auth/v1/token?grant_type=refresh_token", mapOf("apikey" to publicKey), body)
        if (response.status >= 500) throw IOException("renew unavailable")
        val json = if (response.status in 200..299) jsonObject(response.body) else null
        val access = json?.optString("access_token").orEmpty()
        val refresh = json?.optString("refresh_token").orEmpty()
        val userId = userIdOf(access)
        if (access.isBlank() || refresh.isBlank() || userId == null) {
            store.clear()
            return null
        }
        return Session(access, refresh, userId).also(store::save)
    }

    private fun refusal(body: String): Reply.Fail {
        val message = jsonObject(body)?.optString("message").orEmpty()
        val code = REFUSALS.firstOrNull { message.contains(it) }
        return if (code != null) Reply.Fail(Problem.REFUSED, code) else Reply.Fail(Problem.SERVER)
    }

    companion object {
        const val LEAD_COLUMNS = "id,full_name,phone_e164,source,notes,stage,next_follow_up_at,next_action,last_activity_at,do_not_contact"
        const val CONTACT_COLUMNS = "id,lead_id,channel,outcome,result,reason,progressed,summary,created_at"

        // Refusal words the database functions raise; longer words first so none hides another.
        val REFUSALS = listOf(
            "wrong_number_unverified", "next_action_required", "summary_required", "reason_required",
            "duplicate_report", "invalid_activity", "do_not_contact", "not_a_member",
            "lead_not_found", "reopen_manager_only", "lead_closed", "invalid_signal", "session_ended", "no_login_id", "weak_pin",
        )

        private val UUID_SHAPE = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
        fun isUuid(text: String) = UUID_SHAPE.matches(text)

        private fun jsonObject(text: String): JSONObject? = try { JSONObject(text) } catch (_: Exception) { null }
    }
}

inline fun <T, R> Reply<T>.map(transform: (T) -> R): Reply<R> = when (this) {
    is Reply.Ok -> try { Reply.Ok(transform(value)) } catch (_: org.json.JSONException) { Reply.Fail(Problem.SERVER) }
    is Reply.Fail -> this
}

inline fun <T, R> Reply<T>.flatMap(transform: (T) -> Reply<R>): Reply<R> = when (this) {
    is Reply.Ok -> transform(value)
    is Reply.Fail -> this
}
