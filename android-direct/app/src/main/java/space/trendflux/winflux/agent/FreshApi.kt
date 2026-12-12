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
fun validEmployeePassword(value:String):Boolean =
    value.length>=12 && value.toByteArray(Charsets.UTF_8).size<=72 &&
    value.any{it in 'a'..'z'||it in 'A'..'Z'} && value.any{it in '0'..'9'} &&
    !value.matches(Regex("^A![0-9a-fA-F-]{36}z9$"))
class FreshError(val status:Int,val code:String=""):Exception("Request rejected")
data class FreshSession(val token:String,val userId:String,val onboardingPending:Boolean=false)
data class FreshMember(val org:String,val role:String)
data class FreshAgent(val userId:String,val displayName:String)
data class FreshMetrics(val visibleLeads:Long,val openTasks:Long,val overdueTasks:Long,val due24h:Long,val awaitingReview:Long,val completedTasks:Long,val asOf:String)
data class FreshData(val leads:List<JSONObject>,val tasks:List<JSONObject>,val reports:List<JSONObject>,val properties:List<JSONObject>,val audit:List<JSONObject>,val team:List<FreshAgent> = emptyList(),val metrics:FreshMetrics? = null)
class FreshApi(private val transport:Transport=UrlTransport(),private val base:String=Config.DATA_URL,private val key:String=Config.PUBLIC_KEY) {
    private fun request(path:String,s:FreshSession?=null,body:JSONObject?=null,method:String=if(body==null)"GET" else "POST"):String {
        val h=mutableMapOf("apikey" to key)
        s?.let{h["Authorization"]="Bearer "+it.token}
        val r=transport.send(method,base+path,h,body?.toString())
        if(r.status !in 200..299)throw FreshError(r.status,runCatching{JSONObject(r.body).optString("code")}.getOrDefault(""))
        return r.body
    }
    fun signIn(email:String,password:String):FreshSession{
        val address=employeeLoginAddress(email) ?: throw FreshError(400)
        if(password.isBlank()) throw FreshError(400)
        val j=JSONObject(request("/auth/v1/token?grant_type=password",body=JSONObject().put("email",address).put("password",password)))
        val user=j.getJSONObject("user").getString("id");UUID.fromString(user)
        val token=j.getString("access_token");require(token.isNotBlank())
        return FreshSession(token,user,j.getJSONObject("user").optJSONObject("app_metadata")?.optString("wf_onboarding")=="pending")
    }
    fun provisionEmployee(s:FreshSession,m:FreshMember,jobId:String):String {
        if(m.role!="manager"||s.onboardingPending)throw FreshError(403)
        require(Regex("^WIN[0-9]{4}$").matches(jobId))
        val j=JSONObject(request("/functions/v1/winflux-employee-provision",s,JSONObject().put("job_id",jobId)))
        require(j.getString("job_id")==jobId && j.getBoolean("auth_created") && !j.getBoolean("membership_active") && j.getBoolean("first_login_required"))
        return j.getString("temporary_password").also { require(it.length in 16..72) }
    }
    fun onboardingStatus(s:FreshSession):String{
        val j=JSONObject(request("/functions/v1/winflux-employee-provision",s,JSONObject().put("action","status")))
        return j.getString("status").also { require(it in setOf("pending","ready","approved","unknown")) }
    }
    fun changeOnboardingPassword(s:FreshSession,currentPassword:String,newPassword:String){
        if(!s.onboardingPending)throw FreshError(403)
        require(currentPassword.isNotEmpty()&&currentPassword.length<=256&&newPassword!=currentPassword&&validEmployeePassword(newPassword))
        val j=JSONObject(request("/functions/v1/winflux-employee-provision",s,JSONObject().put("action","change_password").put("current_password",currentPassword).put("password",newPassword)))
        require(j.getString("status")=="ready")
    }
    fun approveEmployee(s:FreshSession,m:FreshMember,jobId:String){
        if(m.role!="manager"||s.onboardingPending)throw FreshError(403)
        require(Regex("^WIN[0-9]{4}$").matches(jobId))
        val j=JSONObject(request("/functions/v1/winflux-employee-provision",s,JSONObject().put("action","approve").put("job_id",jobId)))
        require(j.getString("status")=="approved"&&j.getString("job_id")==jobId)
    }
    fun logout(s:FreshSession){request("/auth/v1/logout?scope=local",s,JSONObject())}
    private fun rows(s:FreshSession,path:String):List<JSONObject>{
        val a=JSONArray(request("/rest/v1/"+path,s));return (0 until a.length()).map{a.getJSONObject(it)}
    }
    fun members(s:FreshSession)=rows(s,"wf_members?select=org_id,role&user_id=eq."+UUID.fromString(s.userId)+"&active=eq.true&limit=100").map{FreshMember(it.getString("org_id"),it.getString("role"))}.filter{it.role in setOf("manager","agent")}
    fun team(s:FreshSession,m:FreshMember):List<FreshAgent>{
        if(m.role!="manager")throw FreshError(403)
        val org=UUID.fromString(m.org)
        val a=JSONArray(request("/rest/v1/rpc/wf_team",s,JSONObject().put("p_org",org.toString())))
        return (0 until a.length()).map {
            val row=a.getJSONObject(it)
            FreshAgent(UUID.fromString(row.getString("user_id")).toString(),row.getString("display_name"))
        }.distinctBy { it.userId }
    }
    fun metrics(s:FreshSession,m:FreshMember):FreshMetrics {
        val org=UUID.fromString(m.org).toString()
        val j=JSONObject(request("/rest/v1/rpc/wf_workspace_metrics",s,JSONObject().put("p_org",org)))
        fun count(name:String)=j.getLong(name).also { require(it>=0) }
        val asOf=j.getString("as_of")
        require(parseWorkspaceInstant(asOf)!=null)
        return FreshMetrics(count("visible_leads"),count("open_tasks"),count("overdue_tasks"),count("due_24h"),count("awaiting_review"),count("completed_tasks"),asOf)
    }
    fun providerCheck(s:FreshSession,m:FreshMember,provider:String?=null):JSONObject {
        if(m.role!="manager")throw FreshError(403)
        require(provider==null || provider in setOf("openai","gemini"))
        val body=JSONObject().put("org_id",UUID.fromString(m.org).toString()).put("action",if(provider==null)"status" else "probe")
        if(provider!=null)body.put("provider",provider)
        return JSONObject(request("/functions/v1/winflux-provider-check",s,body))
    }
    fun load(s:FreshSession,m:FreshMember):FreshData{
        val org=UUID.fromString(m.org);if(m !in members(s))throw FreshError(403)
        fun read(t:String,order:String="created_at.desc")=rows(s,"$t?org_id=eq.$org&select=*&order=$order&limit=100")
        val snapshot=try { metrics(s,m) }
        catch(e:FreshError) { if(e.status==401||e.status==403)throw e else null }
        catch(_:java.io.IOException) { null }
        catch(_:org.json.JSONException) { null }
        catch(_:IllegalArgumentException) { null }
        return FreshData(read("wf_leads"),read("wf_tasks","due_at.asc"),read("wf_reports"),read("wf_properties"),if(m.role=="manager")read("wf_audit_events")else emptyList(),if(m.role=="manager")team(s,m)else emptyList(),snapshot)
    }
    fun submitOrConfirmReport(s:FreshSession,orgId:String,body:JSONObject){
        val org=UUID.fromString(orgId)
        val user=UUID.fromString(s.userId)
        val task=UUID.fromString(body.getString("p_task"))
        val report=UUID.fromString(body.getString("p_report"))
        require(UUID.fromString(body.getString("p_org"))==org)
        try {
            rpc(s,"wf_submit_report",body)
        } catch (failure:Exception) {
            if (failure !is FreshError && failure !is java.io.IOException) throw failure
            val received=try {
                rows(s,"wf_reports?select=id&id=eq.$report&org_id=eq.$org&task_id=eq.$task&author_id=eq.$user&limit=1")
                    .singleOrNull()?.optString("id")==report.toString()
            } catch (_:Exception) { false }
            if (!received) throw failure
        }
    }
    fun rpc(s:FreshSession,name:String,body:JSONObject):String{
        require(name in setOf("wf_create_lead","wf_assign_task","wf_transition_task","wf_submit_report"))
        return request("/rest/v1/rpc/"+name,s,body)
    }
}
