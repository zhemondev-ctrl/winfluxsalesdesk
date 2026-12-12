package space.trendflux.winflux.agent.ui
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import space.trendflux.winflux.agent.*
import java.time.Instant
import java.util.UUID
private val FreshNavy = Color(0xFF10243D)
private val FreshGold = Color(0xFFD4B780)
private val FreshChampagne = Color(0xFFF5EBD8)
private val FreshBackground = Color(0xFFF8F9FC)
private val FreshTextMuted = Color(0xFF46566B)
private fun obj(vararg p:Pair<String,Any?>)=JSONObject().apply{p.forEach{(k,v)->put(k,v?:JSONObject.NULL)}}
private fun id()=UUID.randomUUID().toString()
private fun failure(e:Exception)=workspaceRequestMessage(e)
@Composable
fun FreshWinFlux(){
    val api=remember{FreshApi()};val scope=rememberCoroutineScope()
    var s by remember{mutableStateOf<FreshSession?>(null)}
    var m by remember{mutableStateOf<FreshMember?>(null)}
    var members by remember{mutableStateOf<List<FreshMember>>(emptyList())}
    var email by remember{mutableStateOf("")};var password by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")}
    var currentPassword by remember{mutableStateOf("")};var nextPassword by remember{mutableStateOf("")};var confirmPassword by remember{mutableStateOf("")}
    var onboardingState by remember{mutableStateOf("")}
    var loginNotice by remember{mutableStateOf("")}
    fun logout(){val prior=s;s=null;m=null;members=emptyList();password="";currentPassword="";nextPassword="";confirmPassword="";onboardingState="";error="";if(prior!=null)scope.launch{try{withContext(Dispatchers.IO){api.logout(prior)}}catch(e:CancellationException){throw e}catch(_:Exception){}}}
    MaterialTheme(colorScheme=lightColorScheme(
        primary=FreshNavy,onPrimary=Color.White,primaryContainer=FreshChampagne,onPrimaryContainer=FreshNavy,
        secondary=FreshNavy,onSecondary=Color.White,secondaryContainer=FreshChampagne,onSecondaryContainer=FreshNavy,
        background=FreshBackground,onBackground=FreshNavy,surface=Color.White,onSurface=FreshNavy,
        surfaceVariant=FreshChampagne,onSurfaceVariant=FreshTextMuted,error=Color(0xFFB3261E)
    )){
        Surface(Modifier.fillMaxSize(),color=FreshBackground){
            val active=s;val member=m
            if(active!=null&&member!=null&&!active.onboardingPending)key(active.userId,member.org,member.role){Workspace(api,active,member,::logout)}
            else LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(),contentPadding=PaddingValues(23.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(space.trendflux.winflux.agent.R.drawable.ic_mark),
                            contentDescription = null,
                            modifier = Modifier.size(56.dp)
                        )
                        Column {
                            Text("WINSTONE PROPERTIES LTD.", color = FreshNavy, fontWeight = FontWeight.Bold)
                            Text("WinFlux Sales Desk", style = MaterialTheme.typography.headlineMedium)
                        }
                    }
                }
                if(loginNotice.isNotBlank())item{Text(loginNotice,color=FreshTextMuted)}
                if(error.isNotBlank())item{Text(error,color=Danger)}
                if(busy)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
                if(active==null)item{
                    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                        OutlinedTextField(email,{email=it.take(254)},label={Text("Employee ID / Work email")},enabled=!busy,singleLine=true,modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(password,{password=it.take(256)},label={Text("Password")},enabled=!busy,singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
                        Button(enabled=!busy&&employeeLoginAddress(email)!=null&&password.isNotBlank(),modifier=Modifier.fillMaxWidth(),onClick={
                            val entered=password;val address=email;password="";busy=true;error="";loginNotice=""
                            scope.launch{try{val result=withContext(Dispatchers.IO){
                                val a=api.signIn(address,entered)
                                val state=if(a.onboardingPending)api.onboardingStatus(a)else ""
                                val usable=!a.onboardingPending||state=="approved"
                                Triple(if(usable)a.copy(onboardingPending=false)else a,if(usable)api.members(a)else emptyList(),state)
                            };s=result.first;members=result.second;onboardingState=result.third;m=members.singleOrNull()}catch(e:CancellationException){throw e}catch(e:Exception){error=failure(e)}finally{busy=false}}
                        }){Text("Sign in")}
                        Text("Enter your assigned employee ID and private password. Company-provisioned account required.",color=FreshTextMuted)
                        Text("Designed, architected & developed by Zahid Hasan Emon", style = MaterialTheme.typography.bodySmall, color = FreshTextMuted)
                        Text("Head of IT · Brand Architect · Software & System Architect", style = MaterialTheme.typography.bodySmall, color = FreshTextMuted)
                    }
                }else if(active.onboardingPending&&onboardingState=="ready")item{
                    Text("Password changed. Awaiting administrator approval.",color=FreshTextMuted)
                    TextButton(enabled=!busy,onClick=::logout){Text("Sign out and sign in again after approval")}
                }else if(active.onboardingPending&&onboardingState!="pending")item{
                    Text("Onboarding is unavailable. Contact your administrator.",color=FreshTextMuted)
                    TextButton(enabled=!busy,onClick=::logout){Text("Sign out")}
                }else if(active.onboardingPending)item{
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        SectionTitle("First sign-in · Set a private password")
                        Text("Use at least 12 characters with Latin letters and digits. CRM access stays locked until administrator approval.",color=FreshTextMuted)
                        OutlinedTextField(currentPassword,{currentPassword=it.take(256)},label={Text("Current temporary password")},enabled=!busy,singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(nextPassword,{nextPassword=it.take(72)},label={Text("New password")},enabled=!busy,singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(confirmPassword,{confirmPassword=it.take(72)},label={Text("Confirm password")},enabled=!busy,singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
                        Button(enabled=!busy&&currentPassword.isNotEmpty()&&currentPassword!=nextPassword&&validEmployeePassword(nextPassword)&&nextPassword==confirmPassword,modifier=Modifier.fillMaxWidth(),onClick={
                            val old=currentPassword;val entered=nextPassword;currentPassword="";nextPassword="";confirmPassword="";busy=true;error=""
                            scope.launch{try{
                                withContext(Dispatchers.IO){api.changeOnboardingPassword(active,old,entered)}
                                logout()
                                loginNotice="Password changed. Contact your administrator for activation before using CRM."
                            }catch(e:CancellationException){throw e}catch(e:Exception){error=failure(e)}finally{busy=false}}
                        }){Text("Change password")}
                        TextButton(enabled=!busy,onClick=::logout){Text("Sign out")}
                    }
                }else{if(members.isEmpty())item{Text("No active employee membership. Contact administrator.")};items(members){v->Button(onClick={m=v},modifier=Modifier.fillMaxWidth()){Text(v.role+" · "+v.org.take(8))}};item{TextButton(onClick=::logout){Text("Sign out")}}}
            }
        }
    }
}
@Composable
private fun Workspace(api:FreshApi,s:FreshSession,m:FreshMember,exit:()->Unit){
    val scope=rememberCoroutineScope();val context=LocalContext.current;val manager=m.role=="manager"
    var data by remember{mutableStateOf<FreshData?>(null)}
    var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")};var tab by remember{mutableStateOf("Command")}
    var leadQuery by remember{mutableStateOf("")};var taskFilter by remember{mutableStateOf("Open")}
    var providerInfo by remember{mutableStateOf("")}
    var actionNotice by remember{mutableStateOf("")}
    fun hideWorkspace(){data=null;providerInfo=""}
    fun checkProvider(provider:String?=null){
        if(!manager||busy)return
        busy=true;providerInfo=""
        scope.launch{try{
            val result=withContext(Dispatchers.IO){api.providerCheck(s,m,provider)}
            providerInfo=if(provider==null) "OpenAI: "+result.getString("openai").replace("_"," ")+"\nGemini: "+result.getString("gemini").replace("_"," ")+"\nRead-only probes: "+if(result.getBoolean("probes_enabled"))"enabled" else "disabled" else provider+": "+result.getString("status").replace("_"," ")
        }catch(e:CancellationException){throw e}catch(e:Exception){
            if(workspaceAccessRejected(e)){hideWorkspace();error=failure(e)}else providerInfo=failure(e)
        }finally{busy=false}}
    }
    var clock by remember{mutableStateOf(Instant.now())}
    LaunchedEffect(Unit){while(true){clock=Instant.now();delay(30000)}}
    var name by remember{mutableStateOf("")};var phone by remember{mutableStateOf("")};var source by remember{mutableStateOf("")};var consent by remember{mutableStateOf(false)}
    var leadId by remember{mutableStateOf("")};var owner by remember{mutableStateOf("")};var teamMenu by remember{mutableStateOf(false)};var due by remember{mutableStateOf("")};var kind by remember{mutableStateOf("follow_up")}
    var taskId by remember{mutableStateOf("")};var note by remember{mutableStateOf("")};var outcome by remember{mutableStateOf("other")};var next by remember{mutableStateOf("")}
    val speech=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){r->if(r.resultCode==android.app.Activity.RESULT_OK){note=(note+" "+r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()).trim().take(4000)}}
    fun execute(action:()->Unit={},done:()->Unit={},mutating:Boolean=false){
        if(busy)return
        busy=true;error="";actionNotice=""
        scope.launch{
            var acknowledged=false
            try{
                withContext(Dispatchers.IO){action()}
                acknowledged=mutating
                done()
                data=withContext(Dispatchers.IO){api.load(s,m)}
                if(acknowledged)actionNotice="Saved successfully."
            }catch(e:CancellationException){throw e}
            catch(e:Exception){
                hideWorkspace()
                error=workspaceRequestMessage(e,acknowledged,mutating)
            }finally{busy=false}
        }
    }
    fun write(rpc:String,b:JSONObject,done:()->Unit={})=execute({api.rpc(s,rpc,b)},done,true)
    LaunchedEffect(Unit){execute()}
    val d=data;val lead=d?.leads?.firstOrNull{it.optString("id")==leadId};val task=d?.tasks?.firstOrNull{it.optString("id")==taskId}
    val dueAt=parseWorkspaceInstant(due);val nextAt=parseWorkspaceInstant(next)
    val priorities=workspacePriority(d?.tasks.orEmpty(),clock)
    fun dateLabel(value:String):String = parseWorkspaceInstant(value)?.let { DateTimeFormatter.ofPattern("dd MMM, h:mm a",Locale.getDefault()).withZone(ZoneId.systemDefault()).format(it) } ?: "Time unavailable"
    val outbox=remember(context,s.userId,m.org){ReportOutbox(context,s.userId,m.org)}
    var pendingReports by remember {mutableIntStateOf(0)}
    var syncMessage by remember {mutableStateOf("")}
    var retryAutomatically by remember {mutableStateOf(true)}
    fun syncReports(manual:Boolean=false){
        if(manager||busy||(!manual&&!retryAutomatically))return
        busy=true
        scope.launch {
            try {
                val rows=withContext(Dispatchers.IO){outbox.pending()}
                pendingReports=rows.size
                if(rows.isEmpty())return@launch
                var failureHint=""
                var allowRetry=true
                for(row in rows){
                    try {
                        pendingReports=withContext(Dispatchers.IO){
                            api.submitOrConfirmReport(s,m.org,row)
                            outbox.remove(row.getString("p_report"))
                        }
                    } catch(e:CancellationException){throw e}
                    catch(e:Exception){
                        val transient=e is java.io.IOException || (e is FreshError && (e.status==429||e.status>=500))
                        if(!transient)allowRetry=false
                        failureHint=if(transient) "Saved on this phone. Waiting to reconnect." else
                            "Report still saved. Sign in again or ask your manager before retrying."
                        if(workspaceAccessRejected(e)){
                            hideWorkspace();error=failure(e)
                            break
                        }
                    }
                }
                retryAutomatically=allowRetry
                syncMessage=if(pendingReports==0)"Reports synced." else failureHint
                if(pendingReports==0) {
                    try {data=withContext(Dispatchers.IO){api.load(s,m)}}
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){
                        hideWorkspace()
                        error="Reports synced. "+failure(e)
                    }
                }
            } catch(e:CancellationException){throw e}
            catch(_:Exception){retryAutomatically=false;syncMessage="Could not read saved reports. Do not clear storage."}
            finally {busy=false}
        }
    }
    LaunchedEffect(s.userId,m.org){
        if(!manager){
            try {pendingReports=withContext(Dispatchers.IO){outbox.pending().size}}
            catch(e:CancellationException){throw e}
            catch(_:Exception){retryAutomatically=false;syncMessage="Could not read saved reports. Do not clear storage."}
            while(true){
                if(pendingReports>0 && retryAutomatically && !busy)syncReports()
                delay(30000)
            }
        }
    }
    val tabs=if(manager)listOf("Command","Inbox","Review","More")else listOf("Command","Leads","Tasks","More")
    Scaffold(containerColor=FreshBackground,topBar={Column(Modifier.fillMaxWidth().background(FreshNavy).statusBarsPadding().padding(18.dp)){
        Text(if(manager)"MANAGER / WORKSPACE" else "AGENT / WORKSPACE",color=FreshGold,style=MaterialTheme.typography.labelSmall)
        Text(if(manager)"Manager Command" else "Agent Workspace",color=Color.White,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
        Row{TextButton(enabled=!busy,onClick={execute()}){Text("Refresh",color=Color.White)};TextButton(enabled=!busy,onClick=exit){Text("Sign out",color=Color.White)}}
    }},bottomBar={NavigationBar(containerColor=Color.White){tabs.forEach{t->NavigationBarItem(selected=tab==t,onClick={tab=t},icon={Icon(when(t){"Command"->Icons.Filled.Home;"Inbox","Leads"->Icons.AutoMirrored.Filled.List;"Review","Tasks"->Icons.Filled.CheckCircle;else->Icons.Filled.MoreVert},contentDescription=null)},label={Text(t)},colors=NavigationBarItemDefaults.colors(indicatorColor=FreshChampagne))}}}){padding->
        LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding(),contentPadding=PaddingValues(23.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            if(busy)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(error.isNotBlank())item{Panel{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(error,color=Danger)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    OutlinedButton(enabled=!busy,onClick={execute()}){Text("Refresh")}
                    TextButton(enabled=!busy,onClick=exit){Text("Sign in again")}
                }
            }}}
            if(actionNotice.isNotBlank())item{Text(actionNotice,color=FreshTextMuted)}
            if(!manager&&(pendingReports>0||syncMessage.isNotBlank()))item{
                Panel {
                    Column {
                        Text(if(pendingReports>0)"Saved on phone: "+pendingReports else "Report sync",fontWeight=FontWeight.SemiBold)
                        if(syncMessage.isNotBlank())Text(syncMessage,color=FreshTextMuted)
                        if(pendingReports>0)TextButton(enabled=!busy,onClick={syncReports(true)}){Text("Retry sync")}
                    }
                }
            }
            if(d==null)item{Text(if(busy)"Loading…" else "Workspace unavailable. Refresh to retry.")}
            if(d!=null)when(tab){
                "Command"->{
                    item{Surface(color=FreshNavy,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp)){Text(if(d.metrics!=null)"AUTHORIZED TOTALS · SERVER" else "LOADED RECORDS ONLY",color=FreshGold);Text("${d.metrics?.openTasks?:d.tasks.count{it.optString("status") in setOf("assigned","accepted","revision","submitted")}.toLong()} open tasks",color=Color.White,style=MaterialTheme.typography.headlineSmall);Text("${d.metrics?.awaitingReview?:priorities.awaitingReview.toLong()} reviews · ${d.metrics?.visibleLeads?:d.leads.size.toLong()} leads",color=Color.White);Text("${d.metrics?.overdueTasks?:priorities.overdue.toLong()} overdue · ${d.metrics?.due24h?:priorities.dueWithin24h.toLong()} due in 24 hours",color=Color.White);d.metrics?.let{Text("Updated: "+dateLabel(it.asOf),color=Color.White,style=MaterialTheme.typography.bodySmall)}}}}
                    item{SectionTitle("Priority actions")}
                    if(!manager && (priorities.overdue+priorities.dueWithin24h)>0)item{Panel(onClick={taskFilter="Due";tab="Tasks"}){Column{Text("Due and overdue work",fontWeight=FontWeight.Bold);Text("Open your time-sensitive tasks first",color=FreshTextMuted)}}}
                    if(manager && priorities.awaitingReview>0)item{Panel(onClick={tab="Review"}){Column{Text("Reports awaiting review",fontWeight=FontWeight.Bold);Text("${priorities.awaitingReview} visible reports to review",color=FreshTextMuted)}}}
                    item{Panel(onClick={tab=if(manager)"Inbox"else "Leads"}){Column{Text(if(manager)"Central lead inbox"else "My leads",fontWeight=FontWeight.Bold);Text("Authorized records",color=FreshTextMuted)}}}
                    item{Panel(onClick={tab=if(manager)"Inbox"else "Tasks"}){Column{Text(if(manager)"Assignment board"else "My tasks",fontWeight=FontWeight.Bold);Text("Lead and task workflow",color=FreshTextMuted)}}}
                    item{Panel(onClick={tab=if(manager)"Review"else "Tasks"}){Column{Text("Work review",fontWeight=FontWeight.Bold);Text("Reviewed reports",color=FreshTextMuted)}}}
                    item{Button(onClick={tab="More"},modifier=Modifier.fillMaxWidth()){Text("Open operations")};Text(if(d.metrics!=null)"Totals are server-calculated for your access scope. Lists show up to 100 visible records; refresh totals when needed." else "Server totals unavailable. Counts cover up to 100 loaded records only.",color=FreshTextMuted)}
                }
                "Inbox","Leads"->{
                    if(manager)item{Panel{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        SectionTitle("Create lead")
                        OutlinedTextField(name,{name=it.take(150)},label={Text("Name")},modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(phone,{phone=it.take(30)},label={Text("Phone")},modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(source,{source=it.take(100)},label={Text("Source")},modifier=Modifier.fillMaxWidth())
                        Row{Checkbox(consent,{consent=it});Text("Contact permission confirmed",Modifier.padding(top=12.dp))}
                        Button(enabled=!busy&&name.isNotBlank()&&normalizedBusinessPhone(phone)!=null&&source.isNotBlank(),onClick={write("wf_create_lead",obj("p_org" to m.org,"p_id" to id(),"p_name" to name.trim(),"p_phone" to normalizedBusinessPhone(phone),"p_source" to source.trim(),"p_contact_permitted" to consent)){name="";phone="";source="";consent=false}}){Text("Save lead")}
                    }}}
                    item{OutlinedTextField(leadQuery,{leadQuery=it.take(120)},label={Text("Search visible leads")},singleLine=true,modifier=Modifier.fillMaxWidth())}
                    val visibleLeads=d.leads.filter{matchesWorkspaceLead(it,leadQuery)}
                    if(visibleLeads.isEmpty())item{Text(if(leadQuery.isBlank())"No visible leads." else "No matching visible leads.",color=FreshTextMuted)}
                    items(visibleLeads,key={it.getString("id")}){v->Panel{Column{
                        Text(v.optString("name"),fontWeight=FontWeight.Bold);Text(v.optString("stage"),color=FreshTextMuted)
                        if(manager)TextButton(enabled=!busy,onClick={leadId=v.getString("id");owner="";due=""}){Text("Select for assignment")}
                        else if(v.optBoolean("contact_permitted")&&v.optString("stage") !in setOf("closed","lost"))Button(enabled=!busy,onClick={try{context.startActivity(Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",v.getString("phone"),null)))}catch(_:Exception){error="Dialer unavailable."}}){Text("Open dialer")}
                    }}}
                    if(manager&&lead!=null)item{Panel{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        SectionTitle("Assign: "+lead.optString("name"))
                        Text("Assign to active agent",fontWeight=FontWeight.Medium)
                        if(d.team.isEmpty())Text("No active agents. Ask an administrator to provision an agent account.",color=FreshTextMuted)
                        else Box(Modifier.fillMaxWidth()){
                            OutlinedButton(enabled=!busy,onClick={teamMenu=true},modifier=Modifier.fillMaxWidth()){
                                Text(d.team.firstOrNull{it.userId==owner}?.displayName?:"Select agent")
                            }
                            DropdownMenu(expanded=teamMenu,onDismissRequest={teamMenu=false}){
                                d.team.forEach{agent->DropdownMenuItem(text={Text(agent.displayName)},onClick={owner=agent.userId;teamMenu=false})}
                            }
                        }
                        listOf("contact","follow_up","visit","proposal","training","sale_review").forEach{k->Row{RadioButton(kind==k,{kind=k});Text(k,Modifier.padding(top=12.dp))}}
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            OutlinedButton(enabled=!busy,onClick={due=Instant.now().plusSeconds(14400).toString()}){Text("+4 hours")}
                            OutlinedButton(enabled=!busy,onClick={due=Instant.now().plusSeconds(86400).toString()}){Text("+24 hours")}
                        }
                        if(dueAt!=null)Text("Due on this device: "+dateLabel(due),color=FreshTextMuted)
                        OutlinedTextField(due,{due=it.take(35)},label={Text("Advanced: UTC timestamp")},modifier=Modifier.fillMaxWidth())
                        Button(enabled=!busy&&d.team.any{it.userId==owner}&&dueAt?.isAfter(Instant.now())==true,onClick={write("wf_assign_task",obj("p_org" to m.org,"p_lead" to lead.getString("id"),"p_task" to id(),"p_owner" to owner,"p_kind" to kind,"p_due" to dueAt.toString(),"p_version" to lead.getLong("version"))){leadId="";owner="";due=""}}){Text("Assign task")}
                    }}}
                }
                "Review","Tasks"->{
                    if(!manager)item{Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("Open","Due","All").forEach{filter->FilterChip(selected=taskFilter==filter,onClick={taskFilter=filter},label={Text(filter)})}}}
                    val queue=if(manager)d.tasks.filter{it.optString("status")=="submitted"}else workspaceTaskQueue(d.tasks,taskFilter,clock)
                    if(queue.isEmpty())item{Text("No tasks in this queue.",color=FreshTextMuted)}
                    items(queue,key={it.getString("id")}){v->
                        val status=v.optString("status")
                        Panel{Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
                            Text(v.optString("kind")+" · "+status,fontWeight=FontWeight.Bold)
                            Text(d.leads.firstOrNull{it.optString("id")==v.optString("lead_id")}?.optString("name")?:"Lead",color=FreshTextMuted)
                            Text("Due: "+dateLabel(v.optString("due_at")),color=FreshTextMuted)
                            if(!manager && workspaceTaskActionable(v.optString("status"))){
                                val deadline=parseWorkspaceInstant(v.optString("due_at"))
                                if(deadline!=null && deadline.isAfter(clock))TextButton(enabled=!busy,onClick={
                                    try {
                                        val intent=Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI)
                                            .putExtra(CalendarContract.Events.TITLE,"WinFlux work reminder")
                                            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,deadline.toEpochMilli())
                                            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,deadline.plusSeconds(900).toEpochMilli())
                                        context.startActivity(intent)
                                    }catch(_:Exception){error="Calendar app unavailable."}
                                }){Text("Add to calendar (review and save)")}
                            }
                            if(manager){
                                val reports=d.reports.filter{it.optString("task_id")==v.optString("id")}
                                reports.forEach{Text(it.optString("reviewed_note"));Text(it.optString("outcome"),color=FreshTextMuted)}
                                if(reports.isNotEmpty())Row{listOf("completed","revision").forEach{state->TextButton(enabled=!busy,onClick={write("wf_transition_task",obj("p_org" to m.org,"p_task" to v.getString("id"),"p_version" to v.getLong("version"),"p_status" to state))}){Text(if(state=="completed")"Approve"else "Revise")}}}
                            }else if(status in setOf("assigned","revision"))Button(enabled=!busy,onClick={write("wf_transition_task",obj("p_org" to m.org,"p_task" to v.getString("id"),"p_version" to v.getLong("version"),"p_status" to "accepted"))}){Text("Accept")}
                            else if(status=="accepted")TextButton(enabled=!busy,onClick={taskId=v.getString("id");note="";next="";outcome="other"}){Text("Write report")}
                        }}
                    }
                    if(!manager&&task!=null&&task.optString("status")=="accepted")item{Panel{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        SectionTitle("Reviewed report")
                        OutlinedTextField(note,{note=it.take(4000)},label={Text("After-call note")},minLines=3,modifier=Modifier.fillMaxWidth())
                        OutlinedButton(enabled=!busy,onClick={try{speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))}catch(_:Exception){error="Speech service unavailable."}}){Text("Dictate own note")}
                        Text("Review the transcription. Device speech service may process audio.",color=FreshTextMuted)
                        listOf("connected","not_reached","follow_up","declined","other").forEach{o->Row{RadioButton(outcome==o,{outcome=o});Text(o,Modifier.padding(top=12.dp))}}
                        if(outcome=="follow_up"){
                            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                OutlinedButton(enabled=!busy,onClick={next=Instant.now().plusSeconds(14400).toString()}){Text("+4 hours")}
                                OutlinedButton(enabled=!busy,onClick={next=Instant.now().plusSeconds(86400).toString()}){Text("+24 hours")}
                            }
                            if(nextAt!=null)Text("Next action: "+dateLabel(next),color=FreshTextMuted)
                            OutlinedTextField(next,{next=it.take(35)},label={Text("Advanced: UTC timestamp")},modifier=Modifier.fillMaxWidth())
                        }
                        Button(enabled=!busy&&note.isNotBlank()&&(outcome!="follow_up"||nextAt?.isAfter(Instant.now())==true),onClick={
                            val body=obj("p_org" to m.org,"p_task" to task.getString("id"),"p_report" to id(),"p_version" to task.getLong("version"),"p_note" to note.trim(),"p_outcome" to outcome,"p_next" to if(outcome=="follow_up")nextAt.toString()else null)
                            busy=true
                            scope.launch {
                                var saved=false
                                try {
                                    pendingReports=withContext(Dispatchers.IO){outbox.add(body)}
                                    saved=true
                                    taskId="";note="";next="";outcome="other"
                                    syncMessage="Saved on this phone. Sync pending."
                                    retryAutomatically=true
                                } catch(e:CancellationException){throw e}
                                catch(_:ReportAlreadyPending){syncMessage="A report for this task is already saved. Retry sync instead."}
                                catch(_:Exception){syncMessage="Could not save this report. Keep this screen open and try again."}
                                finally{busy=false}
                                if(saved)syncReports()
                            }
                        }){Text("Save and sync report")}
                    }}}
                }
                else->{
                    if(manager)item{EmployeeProvisionPanel(api,s,m,busy)}
                    if(manager)item{Panel{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        SectionTitle("Provider connection checks")
                        Text("Read-only checks. No customer information or AI generation.",color=FreshTextMuted)
                        OutlinedButton(enabled=!busy,onClick={checkProvider()},modifier=Modifier.fillMaxWidth()){Text("Check configuration")}
                        OutlinedButton(enabled=!busy,onClick={checkProvider("openai")},modifier=Modifier.fillMaxWidth()){Text("Check OpenAI connection")}
                        OutlinedButton(enabled=!busy,onClick={checkProvider("gemini")},modifier=Modifier.fillMaxWidth()){Text("Check Gemini connection")}
                        if(providerInfo.isNotBlank())Text(providerInfo,color=FreshTextMuted)
                    }}}
                    item{SectionTitle("Property inventory")}
                    if(d.properties.isEmpty())item{Text("No property records.",color=FreshTextMuted)}
                    items(d.properties,key={it.getString("id")}){v->Panel{Column{Text(v.optString("title"),fontWeight=FontWeight.Bold);Text(v.optString("area")+" · BDT "+v.optString("asking_bdt"));Text(v.optString("status"),color=FreshTextMuted)}}}
                    if(manager){item{SectionTitle("CRM audit")};if(d.audit.isEmpty())item{Text("No audit events.",color=FreshTextMuted)};items(d.audit,key={it.getString("id")}){v->Panel{Column{Text(v.optString("action"));Text(v.optString("created_at"),color=FreshTextMuted)}}}}
                }
            }
        }
    }
}

@Composable
private fun EmployeeProvisionPanel(api:FreshApi,s:FreshSession,m:FreshMember,workspaceBusy:Boolean){
    val scope=rememberCoroutineScope()
    var jobId by remember{mutableStateOf("")}
    var pending by remember{mutableStateOf(false)}
    var notice by remember{mutableStateOf("")}
    var secret by remember{mutableStateOf("")}
    var show by remember{mutableStateOf(false)}
    Panel{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        SectionTitle("Employee account provisioning")
        Text("Create a roster-approved Auth account. CRM access remains disabled until administrator approval.",color=FreshTextMuted)
        OutlinedTextField(jobId,{jobId=it.uppercase(Locale.ROOT).take(7)},label={Text("Employee Job ID")},enabled=!pending&&!workspaceBusy&&secret.isEmpty(),singleLine=true,modifier=Modifier.fillMaxWidth())
        Button(enabled=!pending&&!workspaceBusy&&secret.isEmpty()&&Regex("^WIN[0-9]{4}$").matches(jobId),modifier=Modifier.fillMaxWidth(),onClick={
            val selected=jobId;pending=true;notice="";show=false
            scope.launch{try{
                secret=withContext(Dispatchers.IO){api.provisionEmployee(s,m,selected)}
                notice="Auth account created for "+selected+". Membership remains inactive."
            }catch(e:CancellationException){throw e}catch(e:Exception){notice="Account creation not confirmed. Check Auth before retrying."}finally{pending=false}}
        }){Text("Create employee account")}
        OutlinedButton(enabled=!pending&&!workspaceBusy&&secret.isEmpty()&&Regex("^WIN[0-9]{4}$").matches(jobId),modifier=Modifier.fillMaxWidth(),onClick={
            val selected=jobId;pending=true;notice=""
            scope.launch{try{
                withContext(Dispatchers.IO){api.approveEmployee(s,m,selected)}
                notice="Approved "+selected+". Employee can sign in using their new password."
            }catch(e:CancellationException){throw e}catch(e:Exception){notice="Approval not confirmed. Verify employee completed password change and retry only if needed."}finally{pending=false}}
        }){Text("Approve employee after password change")}
        if(pending)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(notice.isNotBlank())Text(notice,color=FreshTextMuted)
        if(secret.isNotEmpty()){
            Text("Deliver this temporary password privately to the named employee. It is not saved and cannot be displayed again.")
            if(show)Text(secret,fontWeight=FontWeight.Bold)
            OutlinedButton(onClick={show=!show}){Text(if(show)"Hide password" else "Reveal once")}
            TextButton(onClick={secret="";show=false;jobId="";notice="Password dismissed."}){Text("Dismiss password")}
        }
    }}
}
