package space.trendflux.winflux.agent.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import space.trendflux.winflux.agent.AppModel
import space.trendflux.winflux.agent.Notice
import space.trendflux.winflux.agent.Phase
import space.trendflux.winflux.agent.Reply
import space.trendflux.winflux.agent.failureLabel
import space.trendflux.winflux.agent.loginIdOk
import space.trendflux.winflux.agent.pinShapeOk
import space.trendflux.winflux.agent.pinInput
import space.trendflux.winflux.agent.pinStrongEnough

@Composable
fun WinFluxApp(model: AppModel) {
    MaterialTheme(colorScheme = WinFluxColors) {
        CompositionLocalProvider(LocalBengali provides model.bengali) {
            Surface(Modifier.fillMaxSize(), color = Cream) {
                when (model.phase) {
                    Phase.STARTING -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(space.trendflux.winflux.agent.R.drawable.ic_mark), contentDescription = null, modifier = Modifier.size(88.dp))
                        Text("WinFlux Sales Desk", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Winstone Properties Ltd.", style = MaterialTheme.typography.bodyMedium)
                        CircularProgressIndicator(color = Emerald)
                    }
                    Phase.VERIFY_FAILED -> Column(
                        Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    ) {
                        Text(tr("সেশন যাচাই করা যায়নি", "Session could not be verified"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        model.verificationFailure?.let { Text(failureLabel(it.problem, it.code, model.bengali)) }
                        Text(tr("সার্ভারের অনুমোদন না পাওয়া পর্যন্ত কর্মক্ষেত্র খুলবে না।", "The workspace stays locked until the server confirms your session."), color = Muted)
                        Button(onClick = model::retryVerification, modifier = Modifier.fillMaxWidth()) { Text(tr("আবার চেষ্টা করুন", "Try again")) }
                        TextButton(onClick = model::signOut) { Text(tr("সাইন আউট", "Sign out")) }
                    }
                    Phase.SIGNED_OUT -> SignInScreen(model)
                    Phase.CHANGE_PIN -> Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
                        ChangePinForm(model, forced = true, onDone = {})
                        TextButton(onClick = model::signOut, modifier = Modifier.padding(top = 8.dp)) { Text(tr("সাইন আউট", "Sign out")) }
                    }
                    Phase.READY -> Shell(model)
                }
            }
        }
    }
}

@Composable
private fun LanguageSwitch(model: AppModel, tint: Color) {
    TextButton(onClick = { model.chooseLanguage(!model.bengali) }) {
        Text(if (model.bengali) "English" else "বাংলা", color = tint, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SignInScreen(model: AppModel) {
    val bn = model.bengali
    var loginId by rememberSaveable { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(Ink).statusBarsPadding().padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("WinFlux Sales Desk", color = Cream, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                LanguageSwitch(model, Lime)
            }
            Text(tr("প্রতিটি লিডের একটি পরের ধাপ থাকে।", "Every lead gets a next step."), color = Cream, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 20.dp, end = 12.dp))
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            model.notice?.let { notice ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(
                        when (notice) {
                            Notice.PIN_EXPIRED -> failureLabel(space.trendflux.winflux.agent.Problem.REFUSED, "expired", bn)
                            Notice.SESSION_ENDED -> tr("আপনার সেশন শেষ হয়েছে। আবার সাইন ইন করুন।", "Your session ended. Please sign in again.")
                            Notice.SIGNED_OUT -> tr("আপনি সাইন আউট করেছেন।", "You signed out.")
                        },
                        Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Text(tr("কর্মী আইডি ও পিন দিয়ে সাইন ইন", "Sign in with Employee ID and PIN"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = loginId, onValueChange = { loginId = it.take(12); error = null }, singleLine = true,
                label = { Text(tr("কর্মী আইডি", "Employee ID")) }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().testTag("login-id"), shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            )
            OutlinedTextField(
                value = pin, onValueChange = { pin = pinInput(it); error = null }, singleLine = true,
                label = { Text(tr("৬ সংখ্যার পিন", "6-digit PIN")) }, enabled = !busy,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().testTag("login-pin"), shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            )
            error?.let { Text(it, color = Danger, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("login-error")) }
            val wrongShape = tr("আইডি ৪–১২ অক্ষর বা সংখ্যা, পিন ঠিক ৬ সংখ্যা।", "The ID is 4 to 12 letters or numbers, and the PIN exactly 6 digits.")
            Button(
                onClick = {
                    if (!loginIdOk(loginId) || !pinShapeOk(pin)) error = wrongShape
                    else {
                        busy = true
                        model.signIn(loginId, pin) { reply ->
                            busy = false
                            pin = ""
                            if (reply is Reply.Fail) error = failureLabel(reply.problem, reply.code, model.bengali)
                        }
                    }
                },
                enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp).testTag("login-submit"), shape = RoundedCornerShape(14.dp),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Ink, strokeWidth = 2.dp)
                else Text(tr("লগ ইন", "Log in"), fontWeight = FontWeight.SemiBold)
            }
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("প্রথমবার অ্যাপ সেটআপ", "First-time app setup"), fontWeight = FontWeight.SemiBold)
                    Text(tr("১. ম্যানেজারের কাছ থেকে কর্মী আইডি ও অস্থায়ী পিন নিন।", "1. Get your employee ID and temporary PIN from your manager."))
                    Text(tr("২. লগ ইন করে নিজের নতুন ৬ সংখ্যার পিন ঠিক করুন।", "2. Log in and set your own six-digit PIN."))
                    Text(tr("৩. সার্ভার যাচাই শেষে আপনার নির্ধারিত লিড ও কাজ দেখুন।", "3. After server verification, view your assigned leads and tasks."))
                    Text(tr("আইডি নেই বা পিন কাজ করছে না? ম্যানেজারের সঙ্গে যোগাযোগ করুন।", "No ID or PIN not working? Contact your manager."), style = MaterialTheme.typography.bodySmall)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Designed to serve Winstone Properties Ltd.", fontWeight = FontWeight.SemiBold)
                Text("Designed, architected & developed by Zahid Hasan Emon", style = MaterialTheme.typography.bodySmall)
                Text("Head of IT | Brand Architect | Software & System Architect", style = MaterialTheme.typography.bodySmall)
                Text("© 2026 WinFlux Sales Desk. All rights reserved.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = Muted, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    tr("পিন ফোনে রাখা হয় না। আইডি ও পিন ম্যানেজারের কাছ থেকে নিন।", "Your PIN is not kept on this phone. Get your ID and PIN from your manager."),
                    color = Muted, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

// Changing the PIN. `forced` is the first sign-in with a starting PIN: until it is replaced the
// server lets this session do nothing else.
@Composable
fun ChangePinForm(model: AppModel, forced: Boolean, onDone: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var done by rememberSaveable { mutableStateOf(false) }
    val weak = tr("আরও কঠিন ৬ সংখ্যার পিন দিন (যেমন ১২৩৪৫৬ বা একই সংখ্যা নয়)।", "Choose a 6-digit PIN that is harder to guess (not 123456 or one repeated digit).")
    val mismatch = tr("নতুন পিন দুইবার একই হতে হবে।", "Enter the same new PIN twice.")
    val same = tr("নতুন পিন আগেরটির চেয়ে আলাদা হতে হবে।", "The new PIN must differ from the current one.")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (forced) tr("নিজের পিন ঠিক করুন", "Choose your own PIN") else tr("পিন বদলান", "Change PIN"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (forced) Text(
            tr("ম্যানেজারের দেওয়া শুরুর পিন ২৪ ঘণ্টা পর্যন্ত চলে। কাজ শুরুর আগে নিজের পিন দিন।", "The starting PIN from your manager works for 24 hours. Set your own PIN before you start work."),
            color = Muted, style = MaterialTheme.typography.bodyMedium,
        )
        @Composable
        fun pinField(value: String, label: String, tag: String, onChange: (String) -> Unit) = OutlinedTextField(
            value = value, onValueChange = { onChange(pinInput(it)); error = null }, singleLine = true, enabled = !busy && !done,
            label = { Text(label) }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().testTag(tag), shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        )
        pinField(current, if (forced) tr("শুরুর পিন", "Starting PIN") else tr("এখনকার পিন", "Current PIN"), "pin-current") { current = it }
        pinField(next, tr("নতুন পিন", "New PIN"), "pin-new") { next = it }
        pinField(again, tr("নতুন পিন আবার", "New PIN again"), "pin-again") { again = it }
        error?.let { Text(it, color = Danger, style = MaterialTheme.typography.bodyMedium) }
        if (done) Text(tr("পিন বদলানো হয়েছে।", "Your PIN was changed."), color = Ink, fontWeight = FontWeight.SemiBold)
        else Button(
            onClick = {
                when {
                    !pinShapeOk(current) || !pinStrongEnough(next) -> error = weak
                    next != again -> error = mismatch
                    next == current -> error = same
                    else -> {
                        busy = true
                        model.changePin(current, next) { reply ->
                            busy = false
                            when (reply) {
                                is Reply.Ok -> { current = ""; next = ""; again = ""; done = true; onDone() }
                                is Reply.Fail -> error = failureLabel(reply.problem, reply.code, model.bengali)
                            }
                        }
                    }
                }
            },
            enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
        ) { Text(if (busy) tr("সংরক্ষণ হচ্ছে…", "Saving…") else tr("পিন সংরক্ষণ করুন", "Save PIN"), fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun Shell(model: AppModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var propertyOpen by rememberSaveable { mutableStateOf(false) }
    var inboxOpen by rememberSaveable { mutableStateOf(false) }
    var dialerOpen by rememberSaveable { mutableStateOf(false) }
    val workspaceOpen = propertyOpen || inboxOpen || dialerOpen
    fun closeWorkspace() { propertyOpen = false; inboxOpen = false; dialerOpen = false }
    var properties by remember { mutableStateOf<List<space.trendflux.winflux.agent.PropertyDraft>>(emptyList()) }
    val inLead = model.openLeadId != null
    BackHandler(enabled = model.reporting) { model.cancelReport() }
    BackHandler(enabled = inLead && !model.reporting) { model.closeLead() }
    BackHandler(enabled = !inLead && !workspaceOpen && tab != 0) { tab = 0 }
    BackHandler(enabled = workspaceOpen && !inLead && !model.reporting) { closeWorkspace() }
    val titles = listOf(tr("হাব", "Hub"), tr("লিড", "Leads"), tr("কল", "Calls"), tr("বিশ্লেষণ", "Insights"), tr("প্রোফাইল", "Profile"))
    val icons = listOf(Icons.Filled.Home, Icons.AutoMirrored.Filled.List, Icons.Filled.Call, Icons.Filled.Star, Icons.Filled.Person)
    Scaffold(
        containerColor = Cream,
        topBar = {
            Row(Modifier.fillMaxWidth().background(Ink).statusBarsPadding().padding(start = 4.dp, end = 4.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                if (inLead || workspaceOpen) IconButton(onClick = { if (model.reporting) model.cancelReport() else if (inLead) model.closeLead() else closeWorkspace() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("ফিরে যান", "Back"), tint = Cream)
                } else Spacer(Modifier.width(12.dp))
                Text(
                    when {
                        model.reporting -> tr("কল-পরবর্তী রিপোর্ট", "After-call report")
                        inLead -> tr("লিড", "Lead")
                        propertyOpen -> tr("প্রপার্টি", "Properties")
                        inboxOpen -> tr("সেন্ট্রাল ইনবক্স", "Central inbox")
                        dialerOpen -> tr("ডায়ালার", "Dialer")
                        else -> "WinFlux · ${titles[tab]}"
                    },
                    color = Cream, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                )
                if (!inLead && !model.reporting && !workspaceOpen) TextButton(onClick = { propertyOpen = true }) {
                    Text(tr("প্রপার্টি", "Property"), color = Lime)
                }
                if (!model.reporting && !workspaceOpen) IconButton(onClick = model::refresh) { Icon(Icons.Filled.Refresh, contentDescription = tr("আবার আনুন", "Refresh"), tint = Cream) }
            }
        },
        bottomBar = {
            if (!model.reporting && !workspaceOpen) NavigationBar(containerColor = Paper) {
                titles.forEachIndexed { index, title ->
                    NavigationBarItem(
                        selected = tab == index && !inLead,
                        onClick = { model.closeLead(); tab = index },
                        icon = { Icon(icons[index], contentDescription = null) },
                        label = { Text(title, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Color(0xFFF5EBD8), selectedIconColor = Ink, selectedTextColor = Ink, unselectedIconColor = Muted, unselectedTextColor = Muted),
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (model.callMark?.onCall == true && !model.reporting) CallBanner(model)
            if (model.dialledLeadId != null && !model.reporting) PendingCallReviewBanner(model)
            Box(Modifier.weight(1f)) {
                when {
                    model.reporting -> ReportScreen(model)
                    inLead -> LeadScreen(model)
                    propertyOpen -> PropertyWorkspace(properties, onChange = { properties = it })
                    inboxOpen -> CentralInboxScreen(model)
                    dialerOpen -> AssignedDialerScreen(model) { closeWorkspace() }
                    tab == 0 -> TodayScreen(model, onAllLeads = { tab = 1 }, onInbox = { inboxOpen = true }, onDialer = { dialerOpen = true }, onProperties = { propertyOpen = true }, onInsights = { tab = 3 })
                    tab == 1 -> LeadsScreen(model)
                    tab == 2 -> CallsScreen(model)
                    tab == 3 -> IntelligenceScreen(model)
                    else -> ProfileScreen(model)
                }
            }
        }
    }
}

@Composable
private fun CallBanner(model: AppModel) {
    Row(Modifier.fillMaxWidth().background(Emerald).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("আপনি “কলে আছেন” হিসেবে চিহ্নিত", "You are marked as on a call"), color = Ink, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { model.markCall(false) }, enabled = !model.callBusy) { Text(tr("কল শেষ", "End call"), color = Ink, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun PendingCallReviewBanner(model: AppModel) {
    val pending = model.dialledLeadId ?: return
    val current = model.openLead
    val opened = model.openLeadId == pending
    val eligible = opened && current != null && model.detailSync is space.trendflux.winflux.agent.Sync.Done &&
        !current.doNotContact && !space.trendflux.winflux.agent.isClosedStage(current.stage)
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(tr("ডায়ালার খোলা হয়েছিল", "Dialler was opened"), fontWeight = FontWeight.SemiBold)
            Text(tr("কল হয়েছে কি না নিশ্চিত নয়। কল শেষ হলে রিপোর্ট দিন।", "Call connection is unknown. Review after the call."), style = MaterialTheme.typography.bodySmall)
            if (eligible && current != null && model.autoCallDetection) CompanyCallDetectionStatus(current.id, current.phone, model.dialledAt)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = model::openDialReview, enabled = !opened || eligible) {
                    Text(if (eligible) tr("ইন্টারভিউ শুরু", "Start interview") else tr("লিড খুলুন", "Open lead"))
                }
                TextButton(onClick = model::dismissDialReview) { Text(tr("বাদ দিন", "Dismiss")) }
            }
        }
    }
}
