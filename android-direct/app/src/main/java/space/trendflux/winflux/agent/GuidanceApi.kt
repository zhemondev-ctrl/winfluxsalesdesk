package space.trendflux.winflux.agent

import org.json.JSONObject

internal data class GuidanceDraft(
    val preparation: String = "",
    val summary: String = "",
    val followUp: String = ""
)

internal class GuidanceApi(private val transport: Transport = UrlTransport()) {
    // The Supabase gateway mounts the mobile API under /functions/v1.
    fun request(
        session: FreshSession, member: FreshMember, taskId: String, bengali: Boolean,
        reviewedNote: String? = null, outcome: String? = null
    ): GuidanceDraft {
        if (session.remainingMillis() == 0L || session.token.isBlank()) throw FreshError(401)
        if (session.requiresPasswordChange || member.role != "agent") throw FreshError(403)
        val body = JSONObject()
            .put("org", member.org)
            .put("task", taskId)
            .put("language", if (bengali) "bn" else "en")
            .put("reviewed", true)
            .put("mode", if (reviewedNote == null) "prepare" else "report")
        if (reviewedNote != null) {
            require(reviewedNote.isNotBlank() && reviewedNote.length <= 4000 && !outcome.isNullOrBlank())
            body.put("note", reviewedNote.trim()).put("outcome", outcome)
        }
        val result = transport.send(
            "POST", Config.DATA_URL + "/functions/v1/api/public/mobile/guidance",
            mapOf("apikey" to Config.PUBLIC_KEY, "Authorization" to "Bearer " + session.token),
            body.toString()
        )
        if (result.status != 200) throw FreshError(result.status)
        val data = JSONObject(result.body)
        require(data.opt("review_required") == true)
        fun field(name: String): String {
            val value = data.get(name) as String
            require(value.isNotBlank() && value.length <= 2000)
            return value.trim()
        }
        return if (reviewedNote == null) GuidanceDraft(preparation = field("preparation"))
        else GuidanceDraft(summary = field("summary"), followUp = field("follow_up"))
    }
}
