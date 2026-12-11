package space.trendflux.winflux.agent

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.util.UUID

enum class Phase { STARTING, VERIFY_FAILED, SIGNED_OUT, CHANGE_PIN, READY }

// Why the sign-in screen is showing, when it is not simply the first visit.
enum class Notice { PIN_EXPIRED, SESSION_ENDED, SIGNED_OUT }

// What the screen knows about how fresh its data is. Nothing is shown as saved or current unless
// the server said so.
sealed interface Sync {
    data object Idle : Sync
    data object Loading : Sync
    data class Done(val at: Instant) : Sync
    data class Failed(val problem: Problem, val code: String = "") : Sync
}

sealed interface BriefState {
    data object None : BriefState
    data object Loading : BriefState
    data class Ready(val brief: Brief) : BriefState
    data class Failed(val problem: Problem, val code: String) : BriefState
}

sealed interface SaveState {
    data object Editing : SaveState
    data object Sending : SaveState
    data class Saved(val already: Boolean) : SaveState
    data class Failed(val problem: Problem, val code: String) : SaveState
}

class AppModel(app: Application) : AndroidViewModel(app) {
    private val api = WinFluxApi(UrlTransport(), SecureSessionStore(app))
    private val prefs = app.getSharedPreferences("winflux_prefs", Context.MODE_PRIVATE)

    var bengali by mutableStateOf(prefs.getBoolean("bengali", true)); private set
    var phase by mutableStateOf(Phase.STARTING); private set
    var notice by mutableStateOf<Notice?>(null); private set
    var verificationFailure by mutableStateOf<Reply.Fail?>(null); private set
    var member by mutableStateOf<Membership?>(null); private set
    var memberKnown by mutableStateOf(false); private set

    var leads by mutableStateOf<List<Lead>>(emptyList()); private set
    var leadsSync by mutableStateOf<Sync>(Sync.Idle); private set
    var recent by mutableStateOf<List<Contact>>(emptyList()); private set
    var recentSync by mutableStateOf<Sync>(Sync.Idle); private set

    var openLeadId by mutableStateOf<String?>(null); private set
    var openLead by mutableStateOf<Lead?>(null); private set
    var history by mutableStateOf<List<Contact>>(emptyList()); private set
    var detailSync by mutableStateOf<Sync>(Sync.Idle); private set
    var brief by mutableStateOf<BriefState>(BriefState.None); private set
    // Set when the agent opened the dialler from a lead, only to remind them to report.
    var autoCallDetection by mutableStateOf(false); private set
    fun changeAutoCallDetection(enabled: Boolean) { if (phase == Phase.READY) autoCallDetection = enabled }
    var dialledLeadId by mutableStateOf<String?>(null); private set
    var dialledAt by mutableStateOf<Instant?>(null); private set

    var reporting by mutableStateOf(false); private set
    var draft by mutableStateOf(ReportDraft())
    var save by mutableStateOf<SaveState>(SaveState.Editing); private set
    private var reportId: UUID = UUID.randomUUID()
    private data class PendingReport(val id: UUID, val draft: ReportDraft, val state: SaveState)
    private val pendingReports = mutableStateMapOf<String, PendingReport>()
    fun hasPendingReport(leadId: String): Boolean = pendingReports.containsKey(leadId)

    var callMark by mutableStateOf<CallMark?>(null); private set
    var callBusy by mutableStateOf(false); private set
    var callFailed by mutableStateOf<Problem?>(null); private set
    private var callStartedAt: Instant? = null
    private var heartbeat: Job? = null

    init { start() }

    fun chooseLanguage(useBengali: Boolean) {
        bengali = useBengali
        prefs.edit().putBoolean("bengali", useBengali).apply()
    }

    private fun <T> ask(call: () -> Reply<T>, then: (Reply<T>) -> Unit) {
        viewModelScope.launch {
            val reply = withContext(Dispatchers.IO) { call() }
            if (reply is Reply.Fail && reply.problem == Problem.SIGNED_OUT) leave(Notice.SESSION_ENDED)
            then(reply)
        }
    }

    private fun start() {
        if (api.session == null) { phase = Phase.SIGNED_OUT; return }
        checkState()
    }

    // Asks the server what this session may do. A starting PIN allows nothing but changing it,
    // and the database refuses everything else whatever this screen shows.
    fun retryVerification() {
        if (phase == Phase.VERIFY_FAILED) checkState()
    }

    private fun checkState() {
        phase = Phase.STARTING
        verificationFailure = null
        ask({ api.signInState() }) { reply ->
            when (reply) {
                is Reply.Ok -> when (reply.value) {
                    SignInState.OK -> { phase = Phase.READY; refresh() }
                    SignInState.PIN_CHANGE_REQUIRED -> phase = Phase.CHANGE_PIN
                    SignInState.PIN_EXPIRED -> leave(Notice.PIN_EXPIRED)
                    SignInState.SESSION_ENDED -> leave(Notice.SESSION_ENDED)
                }
                is Reply.Fail -> if (reply.problem != Problem.SIGNED_OUT) {
                    // Do not unlock the workspace without a known server verdict.
                    verificationFailure = reply
                    phase = Phase.VERIFY_FAILED
                }
            }
        }
    }

    fun signIn(loginId: String, pin: String, done: (Reply<Boolean>) -> Unit) {
        ask({ api.signIn(loginId, pin) }) { reply ->
            if (reply is Reply.Ok) { notice = null; checkState() }
            done(reply)
        }
    }

    fun changePin(current: String, next: String, done: (Reply<Unit>) -> Unit) {
        ask({ api.changePin(current, next) }) { reply ->
            if (reply is Reply.Ok && phase == Phase.CHANGE_PIN) checkState()
            if (reply is Reply.Fail && reply.code == "expired") leave(Notice.PIN_EXPIRED)
            if (reply is Reply.Fail && reply.code == "session_ended") leave(Notice.SESSION_ENDED)
            done(reply)
        }
    }

    fun signOut() {
        val wasOnCall = callMark?.onCall == true
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (wasOnCall) api.reportCall(false)
                api.signOut()
            }
            leave(Notice.SIGNED_OUT)
        }
    }

    // Forgets everything shown on screen along with the session.
    private fun leave(why: Notice) {
        if (phase == Phase.SIGNED_OUT) return
        viewModelScope.launch(Dispatchers.IO) { api.signOut() }
        heartbeat?.cancel()
        member = null; memberKnown = false
        leads = emptyList(); recent = emptyList(); history = emptyList()
        leadsSync = Sync.Idle; recentSync = Sync.Idle; detailSync = Sync.Idle
        openLeadId = null; openLead = null; brief = BriefState.None; dismissDialReview()
        reporting = false; draft = ReportDraft(); save = SaveState.Editing; pendingReports.clear(); autoCallDetection = false
        callMark = null; callStartedAt = null; callFailed = null
        verificationFailure = null
        notice = why
        phase = Phase.SIGNED_OUT
    }

    fun refresh() {
        if (phase != Phase.READY) return
        ask({ api.membership() }) { if (it is Reply.Ok) { member = it.value; memberKnown = true } }
        leadsSync = Sync.Loading
        ask({ api.myLeads() }) { reply ->
            leadsSync = when (reply) {
                is Reply.Ok -> { leads = reply.value; Sync.Done(Instant.now()) }
                is Reply.Fail -> Sync.Failed(reply.problem, reply.code)
            }
        }
        recentSync = Sync.Loading
        ask({ api.myContacts(Instant.now().minus(Duration.ofDays(7))) }) { reply ->
            recentSync = when (reply) {
                is Reply.Ok -> { recent = reply.value; Sync.Done(Instant.now()) }
                is Reply.Fail -> Sync.Failed(reply.problem, reply.code)
            }
        }
        ask({ api.myCallMark() }) { reply ->
            if (reply is Reply.Ok) {
                val mark = reply.value
                val live = mark != null && mark.onCall && mark.reportedAt != null &&
                    Duration.between(mark.reportedAt, Instant.now()).seconds in -60..CALL_SIGNAL_MAX_AGE_SECONDS
                // An old mark nobody is keeping alive is not shown as a call in progress.
                if (callStartedAt == null) callMark = if (live) mark else mark?.copy(onCall = false)
            }
        }
        openLeadId?.let(::loadLead)
    }

    fun open(leadId: String) {
        openLeadId = leadId
        openLead = leads.firstOrNull { it.id == leadId }
        history = emptyList()
        brief = BriefState.None
        loadLead(leadId)
    }

    fun closeLead() {
        openLeadId = null; openLead = null; history = emptyList(); brief = BriefState.None
        detailSync = Sync.Idle; reporting = false
    }

    private fun loadLead(leadId: String) {
        detailSync = Sync.Loading
        ask({ api.lead(leadId) }) { reply ->
            if (openLeadId != leadId) return@ask
            when (reply) {
                is Reply.Fail -> detailSync = Sync.Failed(reply.problem, reply.code)
                is Reply.Ok -> {
                    val lead = reply.value
                    if (lead == null) { openLead = null; detailSync = Sync.Failed(Problem.REFUSED, "lead_not_found") }
                    else {
                        openLead = lead
                        ask({ api.contacts(leadId) }) { contacts ->
                            if (openLeadId != leadId) return@ask
                            detailSync = when (contacts) {
                                is Reply.Ok -> { history = contacts.value; Sync.Done(Instant.now()) }
                                is Reply.Fail -> Sync.Failed(contacts.problem, contacts.code)
                            }
                        }
                    }
                }
            }
        }
    }

    fun noteDialled(leadId: String) {
        if (phase == Phase.READY) { dialledAt = Instant.now(); dialledLeadId = leadId }
    }

    fun dismissDialReview() { dialledLeadId = null; dialledAt = null }

    // Opening the system dialler is only a navigation event. Never infer call connection.
    fun openDialReview() {
        val id = dialledLeadId ?: return
        if (phase != Phase.READY || reporting) return
        val current = openLead
        if (openLeadId == id && current != null && detailSync is Sync.Done &&
            !isClosedStage(current.stage) && !current.doNotContact) startReport()
        else if (openLeadId != id) open(id)
    }

    fun askBrief() {
        val leadId = openLeadId ?: return
        brief = BriefState.Loading
        ask({ api.callBrief(leadId, bengali) }) { reply ->
            if (openLeadId != leadId) return@ask
            brief = when (reply) {
                is Reply.Ok -> BriefState.Ready(reply.value)
                is Reply.Fail -> BriefState.Failed(reply.problem, reply.code)
            }
        }
    }

    fun reviewInterview(note: String, result: CallResult, done: (Reply<Brief>) -> Unit) {
        val lead = openLead ?: return
        if (!reporting || result.terminal || lead.doNotContact || note.isBlank() || note.length > SUMMARY_MAX) return
        val id = reportId
        val lang = bengali
        ask({ api.callBrief(lead.id, lang, note, result.wire) }) { reply ->
            if (reporting && reportId == id && openLeadId == lead.id) done(reply)
        }
    }

    // One opened form makes one report id, so a retry or double tap never saves a second report.
    fun startReport() {
        val lead = openLead ?: return
        if (reporting || detailSync !is Sync.Done || isClosedStage(lead.stage) || lead.doNotContact) return
        val pending = pendingReports.remove(lead.id)
        reportId = pending?.id ?: UUID.randomUUID()
        draft = pending?.draft ?: ReportDraft(stage = lead.stage)
        save = pending?.state ?: SaveState.Editing
        reporting = true
    }

    fun cancelReport() {
        if (save == SaveState.Sending) return
        val id = openLeadId
        val wasSaved = save is SaveState.Saved
        if (id != null) {
            if (!wasSaved && (save is SaveState.Failed || draft.hasReportWork())) {
                pendingReports[id] = PendingReport(reportId, draft, save)
            } else pendingReports.remove(id)
        }
        reporting = false
        draft = ReportDraft()
        save = SaveState.Editing
        if (wasSaved) refresh()
    }

    fun sendReport() {
        val lead = openLead ?: return
        if (save == SaveState.Sending || save is SaveState.Saved) return
        if (reportErrors(draft, Instant.now()).isNotEmpty()) return
        // Only "connected" lets the agent move the stage; other results keep the lead where it is.
        val toSend = if (draft.result == CallResult.CONNECTED) draft else draft.copy(stage = lead.stage)
        val id = reportId
        save = SaveState.Sending
        ask({ api.report(lead.id, id, toSend) }) { reply ->
            if (phase != Phase.READY || !reporting || reportId != id || openLeadId != lead.id) return@ask
            save = when (reply) {
                is Reply.Ok -> {
                    if (dialledLeadId == lead.id) dismissDialReview()
                    SaveState.Saved(reply.value)
                }
                is Reply.Fail -> SaveState.Failed(reply.problem, reply.code)
            }
        }
    }

    // The agent's own tap. Dialling a number never sets this.
    fun markCall(onCall: Boolean) {
        if (callBusy) return
        callBusy = true
        callFailed = null
        ask({ api.reportCall(onCall) }) { reply ->
            callBusy = false
            when (reply) {
                is Reply.Fail -> callFailed = reply.problem
                is Reply.Ok -> {
                    callMark = CallMark(onCall, Instant.now())
                    heartbeat?.cancel()
                    if (onCall) {
                        callStartedAt = Instant.now()
                        heartbeat = viewModelScope.launch { keepCallAlive() }
                    } else callStartedAt = null
                }
            }
        }
    }

    // Repeats the mark while the app is running so the roster keeps showing it; stops by itself
    // after an hour in case the agent forgot to end it.
    private suspend fun keepCallAlive() {
        while (true) {
            delay(CALL_HEARTBEAT_MS)
            val started = callStartedAt ?: return
            if (Duration.between(started, Instant.now()).toMinutes() >= CALL_MAX_MINUTES) {
                withContext(Dispatchers.IO) { api.reportCall(false) }
                callMark = CallMark(false, Instant.now())
                callStartedAt = null
                return
            }
            val reply = withContext(Dispatchers.IO) { api.reportCall(true) }
            if (reply is Reply.Ok) callMark = CallMark(true, Instant.now())
        }
    }
}
