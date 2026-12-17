package space.trendflux.winflux.agent.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.*
import org.json.JSONObject
import space.trendflux.winflux.agent.*
import space.trendflux.winflux.agent.R

internal fun payload(vararg fields: Pair<String, Any?>) = JSONObject().apply {
    fields.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
}

@Composable
private fun feedback(e: Exception) = when {
    e is android.content.ActivityNotFoundException -> tr("ডায়ালার পাওয়া যায়নি।", "Dialer unavailable.")
    e is java.io.IOException -> tr("সংযোগ নেই। আবার চেষ্টা করুন।", "Connection unavailable. Retry.")
    e is FreshError && e.status == 401 -> tr("আবার লগইন করুন।", "Please sign in again.")
    e is FreshError && e.status == 403 -> tr("অ্যাক্সেস নেই।", "Access denied.")
    e is FreshError && e.code == "23505" -> tr("রেকর্ড আগে থেকেই আছে।", "Record already exists.")
    e is FreshError && e.code == "40001" -> tr("তথ্য বদলেছে। রিফ্রেশ করুন।", "Record changed. Refresh first.")
    e is FreshError && e.status == 429 -> tr("একটু পরে চেষ্টা করুন।", "Too many requests. Try later.")
    e is FreshError && e.status == 404 -> tr("এই সেবা এখনো চালু হয়নি।", "Service not available on this server.")
    else -> tr("কাজটি হয়নি। তথ্য ও অনুমতি যাচাই করুন।", "Request unsuccessful. Check details and access.")
}

@Composable
private fun LanguageButton(toggle: () -> Unit) {
    TextButton(onClick = toggle) { Text(tr("English", "বাংলা")) }
}

@Composable
fun FreshWinFlux() {
    val api = remember { FreshApi() }
    val scope = rememberCoroutineScope()
    var bengali by rememberSaveable { mutableStateOf(true) }
    var session by remember { mutableStateOf<FreshSession?>(null) }
    var member by remember { mutableStateOf<FreshMember?>(null) }
    var members by remember { mutableStateOf<List<FreshMember>>(emptyList()) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Exception?>(null) }
    var changed by remember { mutableStateOf(false) }

    fun logout(reason: Exception? = null) {
        val prior = session
        session = null
        member = null
        members = emptyList()
        password = ""
        confirm = ""
        error = reason
        if (prior != null) scope.launch {
            try { withContext(Dispatchers.IO) { api.logout(prior) } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Local sign-out always takes effect. */ }
        }
    }
    val active = session
    val selected = member
    fun expire() { if (active != null && active === session) logout(FreshError(401)) }
    if (active != null) {
        LaunchedEffect(active) {
            delay(active.remainingMillis())
            expire()
        }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            if (active.remainingMillis() == 0L) expire()
        }
    }
    val toggle = { bengali = !bengali }
    CompositionLocalProvider(LocalBengali provides bengali) {
        MaterialTheme(colorScheme = WinFluxColors.copy(
            primary = Ink, onPrimary = Color.White, secondary = Ink, onSecondary = Color.White
        )) {
            Surface(Modifier.fillMaxSize(), color = Cream) {
                if (active != null && selected != null && !active.requiresPasswordChange) {
                    key(active, selected) { Workspace(api, active, selected, { logout() }, ::expire, toggle) }
                } else LazyColumn(
                    Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Image(painterResource(R.drawable.ic_mark), null,
                                Modifier.size(64.dp).background(Ink, RoundedCornerShape(16.dp)))
                            LanguageButton(toggle)
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
                        Text("Winstone Properties Ltd.", color = Muted)
                    }
                    if (changed) item { Text(tr("পাসওয়ার্ড বদলেছে। আবার লগইন করুন।", "Password changed. Sign in again.")) }
                    error?.let { item { Text(feedback(it), color = Danger) } }
                    if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    if (active == null || active.requiresPasswordChange) item {
                        val reset = active != null
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (reset) Text(tr("প্রথম প্রবেশে ১২–২৫৬ অক্ষরের নতুন পাসওয়ার্ড দিন।",
                                "First sign-in requires a new password of 12–256 characters."))
                            else OutlinedTextField(email, { email = it.take(254) }, Modifier.fillMaxWidth(),
                                enabled = !busy, singleLine = true, label = { Text(tr("কর্মী আইডি বা অফিস ইমেইল", "Employee ID / work email")) })
                            PasswordInput(password, !busy, if (reset) tr("নতুন পাসওয়ার্ড", "New password") else tr("পাসওয়ার্ড", "Password")) { password = it }
                            if (reset) PasswordInput(confirm, !busy, tr("আবার লিখুন", "Confirm password")) { confirm = it }
                            Button(
                                enabled = !busy && password.isNotBlank() &&
                                    (if (reset) password == confirm && password.length in 12..256 else employeeLoginAddress(email) != null),
                                modifier = Modifier.fillMaxWidth(), onClick = {
                                    if (busy) return@Button
                                    val entered = password
                                    val address = email
                                    password = ""
                                    confirm = ""
                                    busy = true
                                    error = null
                                    changed = false
                                    scope.launch {
                                        try {
                                            if (active != null) {
                                                withContext(Dispatchers.IO) { api.changePassword(active, entered) }
                                                logout()
                                                changed = true
                                            } else {
                                                val signed = withContext(Dispatchers.IO) { api.signIn(address, entered) }
                                                session = signed
                                                if (!signed.requiresPasswordChange) {
                                                    val roles = withContext(Dispatchers.IO) { api.members(signed) }
                                                    if (session === signed) {
                                                        members = roles
                                                        member = roles.singleOrNull()
                                                    }
                                                }
                                            }
                                        } catch (e: CancellationException) { throw e }
                                        catch (e: Exception) {
                                            if (active == null || (e is FreshError && e.status == 401)) logout(e)
                                            else error = e
                                        } finally { busy = false }
                                    }
                                }
                            ) { Text(if (reset) tr("পাসওয়ার্ড বদলান", "Change password") else tr("লগইন", "Sign in")) }
                            if (!reset) Text(tr("শুধু কোম্পানির অনুমোদিত অ্যাকাউন্ট ব্যবহার করুন।", "Use your company-provisioned account."), color = Muted)
                        }
                    } else if (!busy) {
                        if (members.isEmpty()) item { Text(tr("সক্রিয় সদস্যপদ নেই। অ্যাডমিনের সাথে যোগাযোগ করুন।", "No active membership. Contact your administrator.")) }
                        items(members) { role ->
                            Button({ member = role }, Modifier.fillMaxWidth()) {
                                Text(role.role + " · " + role.org.take(8))
                            }
                        }
                    }
                    if (active != null) item { TextButton({ logout() }, enabled = !busy) { Text(tr("লগআউট", "Sign out")) } }
                }
            }
        }
    }
}

@Composable
private fun PasswordInput(value: String, enabled: Boolean, title: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), enabled = enabled, singleLine = true,
        label = { Text(title) }, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
}

@Composable
private fun Workspace(
    api: FreshApi, s: FreshSession, m: FreshMember,
    exit: () -> Unit, expire: () -> Unit, toggle: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val manager = m.role == "manager"
    val inventory = remember { InventoryDraft() }
    val draft = remember { WorkDraft() }
    var data by remember { mutableStateOf<FreshData?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Exception?>(null) }
    var saved by remember { mutableStateOf(false) }
    var uncertain by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    val list = rememberLazyListState()
    val tabs = listOf(tr("আজ", "Today"), if (manager) tr("ইনবক্স", "Inbox") else tr("লিড", "Leads"),
        if (manager) tr("রিভিউ", "Review") else tr("কাজ", "Tasks"), tr("আরও", "More"))
    val icons = listOf(Icons.Filled.Home, Icons.AutoMirrored.Filled.List, Icons.Filled.CheckCircle, Icons.Filled.MoreVert)

    // A failed reload after a receipt is a read failure. Never replay the write.
    fun execute(mutation: (() -> Unit)? = null, done: () -> Unit = {}) {
        if (busy) return
        busy = true
        error = null
        saved = false
        uncertain = false
        scope.launch {
            try {
                if (mutation != null) {
                    withContext(Dispatchers.IO) { mutation() }
                    saved = true
                    done()
                }
                data = withContext(Dispatchers.IO) { api.load(s, m) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (e is FreshError && e.status == 401) expire()
                else {
                    uncertain = mutation != null && !saved && (e !is FreshError || e.status >= 500)
                    if (saved || mutation == null || uncertain || e is FreshError &&
                        (e.status == 403 || e.code == "40001" || e.code == "23505")) data = null
                    error = e
                }
            } finally { busy = false }
        }
    }
    fun write(name: String, body: JSONObject, done: () -> Unit) =
        execute({ api.rpc(s, name, body) }, done)
    LaunchedEffect(Unit) { execute() }
    LaunchedEffect(tab, draft.leadId, draft.taskId) { list.scrollToItem(0) }
    BackHandler(tab != 0) {
        when {
            tab == 1 && draft.leadId != null -> draft.selectLead(null)
            tab == 2 && draft.taskId != null -> draft.selectTask(null)
            else -> tab = 0
        }
    }
    Scaffold(containerColor = Cream, topBar = {
        Column {
            Row(Modifier.fillMaxWidth().background(Ink).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.app_name), color = Emerald, style = MaterialTheme.typography.labelLarge)
                    Text(if (manager) tr("ম্যানেজার", "Manager") else tr("এজেন্ট", "Agent"),
                        color = Paper, style = MaterialTheme.typography.titleLarge)
                }
                TextButton({ execute() }, enabled = !busy) { Text(tr("রিফ্রেশ", "Refresh"), color = Paper) }
                TextButton(exit) { Text(tr("লগআউট", "Sign out"), color = Paper) }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error != null || saved) {
                Column(Modifier.fillMaxWidth().background(Lime).padding(horizontal = 16.dp, vertical = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }) {
                    if (saved) Text(tr("সার্ভারে সংরক্ষিত।", "Saved on server."))
                    if (uncertain) Text(tr("ফল নিশ্চিত হয়নি। আবার পাঠানোর আগে রিফ্রেশ করে দেখুন।",
                        "Result unknown. Refresh and check before resubmitting."), color = Danger)
                    else error?.let { Text(feedback(it), color = Danger) }
                }
            }
        }
    }, bottomBar = {
        NavigationBar(containerColor = Paper) {
            tabs.forEachIndexed { i, title ->
                NavigationBarItem(tab == i, { tab = i }, icon = { Icon(icons[i], null) },
                    label = { Text(title) }, colors = NavigationBarItemDefaults.colors(indicatorColor = Lime))
            }
        }
    }) { padding ->
        val d = data
        val selected = d?.leads?.find { it.optString("id") == draft.leadId }
        val task = d?.tasks?.find { it.optString("id") == draft.taskId && it.optString("status") == "accepted" }
        LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding(), state = list,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (d == null) item {
                if (busy) Text(tr("তথ্য আসছে…", "Loading workspace…"))
                else Button({ execute() }) { Text(tr("আবার লোড করুন", "Retry loading")) }
            } else when (tab) {
                0 -> {
                    val open = d.tasks.filter { it.optString("status") != "completed" }
                    val reviews = open.count { it.optString("status") == "submitted" }
                    item {
                        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Ink) {
                            Column(Modifier.padding(20.dp)) {
                                Text(tr("চলমান কাজ", "Open work"), color = Emerald)
                                Text(open.size.toString(), style = MaterialTheme.typography.displaySmall, color = Paper)
                                Text(tr("$reviews রিভিউ · ${d.leads.size} লিড", "$reviews reviews · ${d.leads.size} leads"), color = Paper)
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(1, 2).forEach { index ->
                                Button({ tab = index }, Modifier.weight(1f)) { Text(tabs[index]) }
                            }
                        }
                    }
                    item { PipelineSummary(d) }
                    item {
                        Panel { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionTitle(if (manager) tr("অপেক্ষমাণ রিপোর্ট", "Reports awaiting review")
                                else tr("আমার জমা দেওয়া রিপোর্ট", "My submitted reports"))
                            val outcomes = remember(d.reports) { d.reports.groupingBy { it.optString("outcome") }.eachCount() }
                            if (outcomes.isEmpty()) Text(tr("রিপোর্ট নেই।", "No reports."), color = Muted)
                            outcomes.forEach { (code, count) ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(workLabel(code))
                                    Text(count.toString(), fontWeight = FontWeight.Bold)
                                }
                            }
                        } }
                    }
                    item { Text(tr("প্রতি তালিকায় দৃশ্যমান সর্বোচ্চ ১০০টি রেকর্ডের হিসাব।", "Based on up to 100 visible records per list."), color = Muted) }
                    item { LanguageButton(toggle) }
                }
                1 -> {
                    if (manager && selected != null) item {
                        AssignmentForm(m.org, d.team, selected, draft, busy, ::write)
                    } else {
                        if (manager) item { LeadForm(m.org, draft, busy, ::write) }
                        if (d.leads.isEmpty()) item { Text(tr("কোনো লিড নেই।", "No visible leads.")) }
                        items(d.leads, key = { it.getString("id") }) { lead ->
                            Panel { Column {
                                Text(lead.getString("name"), fontWeight = FontWeight.Bold)
                                Text(pipelineLabel(lead.optString("stage")), color = Muted)
                                if (manager && lead.optString("stage") !in setOf("lost", "closed")) {
                                    TextButton({ draft.selectLead(lead.getString("id")) }, enabled = !busy) {
                                        Text(tr("কাজ দিন", "Assign task"))
                                    }
                                    AdvanceLead(m.org, lead, busy, ::write)
                                } else if (!manager) {
                                    val phone = dialTarget(lead, s.userId)
                                    if (phone != null) Button({
                                        // Re-read scope and consent on tap before opening a dialer.
                                        if (busy) return@Button
                                        busy = true
                                        error = null
                                        saved = false
                                        scope.launch {
                                            try {
                                                val target = withContext(Dispatchers.IO) { api.confirmDial(s, m, lead) }
                                                if (tab == 1) context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", target, null)))
                                            } catch (e: CancellationException) { throw e }
                                            catch (e: Exception) {
                                                if (e is FreshError && e.status == 401) expire()
                                                else { data = null; error = e }
                                            } finally { busy = false }
                                        }
                                    }, enabled = !busy) { Text(tr("ডায়ালার খুলুন", "Open dialer")) }
                                    else Text(tr("কল করার অনুমতি নেই।", "Calling unavailable."), color = Muted)
                                }
                            } }
                        }
                    }
                }
                2 -> {
                    if (!manager && task != null) item(key = "report") {
                        ReportForm(s, m, task, draft, busy, ::write, expire)
                    } else {
                        val queue = if (manager) d.tasks.filter { it.optString("status") == "submitted" } else d.tasks
                        if (queue.isEmpty()) item { Text(tr("এখন কোনো কাজ নেই।", "No tasks in this queue.")) }
                        items(queue, key = { it.getString("id") }) { row ->
                            TaskCard(m, row, d, busy, draft, ::write)
                        }
                    }
                }
                else -> {
                    item { SectionTitle(tr("প্রপার্টি তালিকা", "Property inventory")) }
                    if (manager) item { InventoryForm(m.org, busy, ::write, inventory) }
                    if (d.properties.isEmpty()) item { Text(tr("কোনো প্রপার্টি নেই।", "No property records.")) }
                    items(d.properties, key = { it.getString("id") }) { v ->
                        Panel { Column {
                            Text(v.getString("title"), fontWeight = FontWeight.Bold)
                            Text(v.getString("area") + " · " + v.optString("size_sqft") + tr(" বর্গফুট", " ft²"))
                            Text("৳ " + v.optString("asking_bdt") + " · " + v.optString("status"), color = Muted)
                        } }
                    }
                    if (manager) {
                        item { SectionTitle(tr("সিআরএম অডিট", "CRM audit")) }
                        if (d.audit.isEmpty()) item { Text(tr("কোনো পরিবর্তন নেই।", "No audit events.")) }
                        items(d.audit, key = { it.getString("id") }) { event ->
                            Panel { Column {
                                Text(event.optString("action").replace('_', ' '), fontWeight = FontWeight.Bold)
                                Text(event.optString("entity_type") + " · " + event.optString("entity_id").take(8))
                                Text(localTimeLabel(event.optString("created_at")), color = Muted)
                            } }
                        }
                    }
                }
            }
        }
    }
}
