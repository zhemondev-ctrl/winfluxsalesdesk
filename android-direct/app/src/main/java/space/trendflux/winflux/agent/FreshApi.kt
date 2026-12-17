package space.trendflux.winflux.agent

import org.json.JSONObject
import org.json.JSONArray
import java.util.UUID

// Internal account alias; employee IDs are not credentials.
private val employeeIdPattern = Regex("^WIN[0-9]{4}$", RegexOption.IGNORE_CASE)
fun employeeLoginAddress(input: String): String? {
    val value = input.trim()
    return when {
        employeeIdPattern.matches(value) -> value.lowercase(java.util.Locale.ROOT) + "@staff-login.trendflux.space"
        value.length <= 254 && value.matches(Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) -> value
        else -> null
    }
}

class FreshError(val status: Int, val code: String = "") : Exception("Request rejected")

data class FreshSession(
    val token: String,
    val userId: String,
    val expiresAtSeconds: Long = Long.MAX_VALUE,
    val requiresPasswordChange: Boolean = false
) {
    // A serialized session or refresh token never goes into saved state or logs.
    override fun toString() = "FreshSession(redacted)"

    fun remainingMillis(): Long {
        val expiry = expiresAtSeconds.coerceIn(0, Long.MAX_VALUE / 1000) * 1000
        return (expiry - System.currentTimeMillis()).coerceAtLeast(0)
    }
}

data class FreshMember(val org: String, val role: String)
data class FreshAgent(val userId: String, val displayName: String)
data class FreshData(
    val leads: List<JSONObject>,
    val tasks: List<JSONObject>,
    val reports: List<JSONObject>,
    val properties: List<JSONObject>,
    val audit: List<JSONObject>,
    val team: List<FreshAgent> = emptyList()
)

class FreshApi(
    private val transport: Transport = UrlTransport(),
    private val base: String = Config.DATA_URL,
    private val key: String = Config.PUBLIC_KEY
) {
    private fun request(
        path: String, s: FreshSession? = null, body: JSONObject? = null,
        method: String = if (body == null) "GET" else "POST"
    ): String {
        val headers = mutableMapOf("apikey" to key)
        if (s != null) {
            if (s.remainingMillis() == 0L || s.token.isBlank()) throw FreshError(401)
            if (s.requiresPasswordChange && !path.startsWith("/auth/v1/")) throw FreshError(403)
            headers["Authorization"] = "Bearer " + s.token
        }
        val response = transport.send(method, base + path, headers, body?.toString())
        if (response.status !in 200..299) {
            val code = runCatching { JSONObject(response.body).optString("code") }.getOrDefault("")
            throw FreshError(response.status, code)
        }
        return response.body
    }

    fun signIn(email: String, password: String): FreshSession {
        val address = employeeLoginAddress(email) ?: throw FreshError(400)
        if (password.isBlank()) throw FreshError(400)
        val credentials = JSONObject().put("email", address).put("password", password)
        val result = JSONObject(request("/auth/v1/token?grant_type=password", body = credentials))
        val user = result.getJSONObject("user")
        val userId = UUID.fromString(user.getString("id")).toString()
        val token = result.opt("access_token") as? String ?: throw FreshError(401)
        if (token.isBlank() || token.any { it <= ' ' || it >= '\u007f' }) throw FreshError(401)

        // Only admin-managed app_metadata can indicate a temporary password.
        val metadata = if (user.has("app_metadata")) user.getJSONObject("app_metadata") else null
        val change = when (metadata?.opt("wf_must_change_password")) {
            true -> true
            false, null -> false
            else -> throw FreshError(403)
        }
        val now = System.currentTimeMillis() / 1000
        val expires = when {
            result.has("expires_at") -> result.getLong("expires_at")
            result.has("expires_in") -> now + result.getLong("expires_in")
            else -> throw FreshError(401)
        }
        if (expires <= now) throw FreshError(401)
        return FreshSession(token, userId, expires, change)
    }

    // Supabase Auth updates the password. Only a fresh sign-in can open the workspace.
    fun changePassword(s: FreshSession, newPassword: String) {
        if (newPassword.length !in 12..256 || newPassword.isBlank()) throw FreshError(400)
        val updated = request("/auth/v1/user", s, JSONObject().put("password", newPassword), method = "PUT")
        if (JSONObject(updated).getString("id") != s.userId) throw FreshError(502)
    }

    fun logout(s: FreshSession) {
        request("/auth/v1/logout?scope=local", s, JSONObject())
    }

    private fun rows(s: FreshSession, path: String): List<JSONObject> {
        val array = JSONArray(request("/rest/v1/" + path, s))
        return (0 until array.length()).map { array.getJSONObject(it) }
    }

    fun members(s: FreshSession): List<FreshMember> {
        val user = UUID.fromString(s.userId)
        return rows(s, "wf_members?select=org_id,role&user_id=eq.$user&active=eq.true&limit=100")
            .map { FreshMember(UUID.fromString(it.getString("org_id")).toString(), it.getString("role")) }
            .filter { it.role == "manager" || it.role == "agent" }
    }

    fun team(s: FreshSession, m: FreshMember): List<FreshAgent> {
        if (m.role != "manager") throw FreshError(403)
        val org = UUID.fromString(m.org)
        val array = JSONArray(request("/rest/v1/rpc/wf_team", s, JSONObject().put("p_org", org.toString())))
        return (0 until array.length()).map {
            val row = array.getJSONObject(it)
            FreshAgent(UUID.fromString(row.getString("user_id")).toString(), row.getString("display_name"))
        }.distinctBy { it.userId }
    }

    // Revalidate one lead on tap without reloading the whole dashboard.
    fun confirmDial(s: FreshSession, m: FreshMember, lead: JSONObject): String {
        val phone = dialTarget(lead, s.userId) ?: throw FreshError(403)
        if (m.role != "agent" || m.org != lead.optString("org_id") || m !in members(s)) throw FreshError(403)
        val id = UUID.fromString(lead.getString("id"))
        val fresh = rows(s, "wf_leads?org_id=eq.${UUID.fromString(m.org)}&id=eq.$id" +
            "&owner_id=eq.${UUID.fromString(s.userId)}&contact_permitted=eq.true" +
            "&select=id,org_id,owner_id,stage,contact_permitted,phone&limit=1").singleOrNull()
        if (fresh == null || fresh.optString("id") != id.toString() || fresh.optString("org_id") != m.org ||
            dialTarget(fresh, s.userId) != phone) throw FreshError(403)
        if (s.remainingMillis() == 0L) throw FreshError(401)
        return phone
    }

    fun load(s: FreshSession, m: FreshMember): FreshData {
        if (m !in members(s)) throw FreshError(403)
        val org = UUID.fromString(m.org)
        val manager = m.role == "manager"
        fun read(table: String, query: String = "select=*&order=created_at.desc,id.desc", limit: Int = 100) =
            rows(s, "$table?org_id=eq.$org&$query&limit=$limit").onEach {
                if (it.optString("org_id") != m.org) throw FreshError(403)
            }

        // Read reviews and the latest report for each task in the same snapshot.
        // Two separate reads can pair a stale report with a newer task version.
        val tasks = mutableListOf<JSONObject>()
        if (manager) {
            tasks += read("wf_tasks", "status=eq.submitted&order=due_at.asc,id.asc" +
                "&select=*,wf_reports!wf_reports_org_id_task_id_fkey(*)" +
                "&wf_reports.order=created_at.desc,id.desc&wf_reports.limit=1")
        }
        val reports = if (manager) {
            tasks.mapNotNull { task ->
                val latest = task.getJSONArray("wf_reports").optJSONObject(0)
                task.remove("wf_reports")
                if (latest != null && (latest.optString("org_id") != m.org ||
                        latest.optString("task_id") != task.getString("id"))) throw FreshError(403)
                if (!task.isNull("latest_report_id") &&
                    task.getString("latest_report_id") != latest?.optString("id")) throw FreshError(409, "40001")
                latest
            }
        } else read("wf_reports")

        // Completed work must never crowd active tasks out of the bounded list.
        if (tasks.size < 100) {
            val filter = if (manager) "not.in.(completed,submitted)" else "neq.completed"
            tasks += read("wf_tasks", "select=*&status=$filter&order=due_at.asc,id.asc", 100 - tasks.size)
        }
        if (tasks.size < 100) {
            tasks += read("wf_tasks", "select=*&status=eq.completed&order=due_at.desc,id.desc", 100 - tasks.size)
        }
        return FreshData(
            read("wf_leads"), tasks.distinctBy { it.getString("id") }, reports, read("wf_properties"),
            if (manager) read("wf_audit_events") else emptyList(),
            if (manager) team(s, m) else emptyList()
        )
    }

    // A timeout is ambiguous. Never replay mutations automatically or treat a
    // duplicate/stale response as success. A report retry can succeed only when
    // the server returns the exact original receipt for identical payload/version.
    fun rpc(s: FreshSession, name: String, body: JSONObject): String {
        val expected = when (name) {
            "wf_create_lead", "wf_create_property" -> JSONObject.quote(body.getString("p_id"))
            "wf_assign_task" -> JSONObject.quote(body.getString("p_task"))
            "wf_submit_report" -> JSONObject.quote(body.getString("p_report"))
            "wf_transition_task", "wf_advance_lead" -> (body.getLong("p_version") + 1).toString()
            else -> throw IllegalArgumentException("Unknown operation")
        }
        val receipt = request("/rest/v1/rpc/" + name, s, body).trim()
        if (receipt != expected) throw FreshError(502)
        return receipt
    }
}
