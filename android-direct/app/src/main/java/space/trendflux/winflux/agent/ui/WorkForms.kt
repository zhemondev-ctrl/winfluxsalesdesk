package space.trendflux.winflux.agent.ui

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import space.trendflux.winflux.agent.*
import java.time.Instant
import java.time.ZonedDateTime
import java.util.UUID

internal typealias WriteAction = (String, JSONObject, () -> Unit) -> Unit

// Never persist employee drafts in the saved activity state. Retain request IDs on I/O failure.
internal class WorkDraft {
    var name by mutableStateOf("")
    var phone by mutableStateOf("")
    var source by mutableStateOf("")
    var consent by mutableStateOf(false)
    var createId = UUID.randomUUID().toString()
    var leadId by mutableStateOf<String?>(null)
    var owner by mutableStateOf("")
    var due by mutableStateOf("")
    var kind by mutableStateOf("contact")
    var assignmentId = UUID.randomUUID().toString()
    var taskId by mutableStateOf<String?>(null)
    var reportId = UUID.randomUUID().toString()
    var note by mutableStateOf("")
    var outcome by mutableStateOf("other")
    var next by mutableStateOf("")

    fun selectLead(id: String?) {
        leadId = id
        due = ""
        owner = ""
        kind = "contact"
        assignmentId = UUID.randomUUID().toString()
    }

    fun selectTask(id: String?) {
        taskId = id
        reportId = UUID.randomUUID().toString()
        note = ""
        outcome = "other"
        next = ""
    }
}

@Composable
private fun CheckLine(text: String, checked: Boolean, enabled: Boolean, update: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Checkbox, update),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, null, enabled = enabled)
        Spacer(Modifier.width(10.dp))
        Text(text)
    }
}

@Composable
internal fun LeadForm(org: String, draft: WorkDraft, busy: Boolean, write: WriteAction) {
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(tr("নতুন লিড", "New lead"))
            OutlinedTextField(draft.name, { draft.name = it.take(150) }, Modifier.fillMaxWidth(), enabled = !busy,
                label = { Text(tr("নাম", "Name")) }, singleLine = true)
            OutlinedTextField(draft.phone, { draft.phone = it.take(30) }, Modifier.fillMaxWidth(), enabled = !busy,
                label = { Text(tr("ফোন", "Phone")) }, singleLine = true)
            val number = normalizedBusinessPhone(draft.phone)
            if (draft.phone.isNotBlank() && number == null) Text(tr("দেশের কোডসহ নম্বর দিন।", "Include country code."), color = Danger)
            OutlinedTextField(draft.source, { draft.source = it.take(100) }, Modifier.fillMaxWidth(), enabled = !busy,
                label = { Text(tr("উৎস", "Source")) }, singleLine = true)
            CheckLine(tr("যোগাযোগের অনুমতি নিশ্চিত", "Contact permission confirmed"), draft.consent, !busy) { draft.consent = it }
            Button({
                write("wf_create_lead", payload("p_org" to org, "p_id" to draft.createId,
                    "p_name" to draft.name.trim(), "p_phone" to number, "p_source" to draft.source.trim(),
                    "p_contact_permitted" to draft.consent)) {
                    draft.name = ""
                    draft.phone = ""
                    draft.source = ""
                    draft.consent = false
                    draft.createId = UUID.randomUUID().toString()
                }
            }, enabled = !busy && number != null && draft.name.isNotBlank() && draft.source.isNotBlank()) {
                Text(tr("লিড সংরক্ষণ", "Save lead"))
            }
        }
    }
}

@Composable
private fun ChoiceField(value: String, options: Map<String, String>, enabled: Boolean, choose: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ expanded = true }, Modifier.fillMaxWidth(), enabled = enabled) { Text(value) }
        DropdownMenu(expanded && enabled, { expanded = false }) {
            options.forEach { (code, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; choose(code) })
            }
        }
    }
}

@Composable
private fun Schedule(value: String, busy: Boolean, update: (String) -> Unit) {
    val context = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(4L, 24L).forEach { hours ->
            OutlinedButton({ update(Instant.now().plusSeconds(hours * 3600).toString()) }, enabled = !busy) {
                Text(tr("+$hours ঘণ্টা", "+$hours hours"))
            }
        }
    }
    OutlinedButton({
        val base = ZonedDateTime.now().plusHours(1)
        DatePickerDialog(context, { _, year, month, day ->
            TimePickerDialog(context, { _, hour, minute ->
                update(ZonedDateTime.of(year, month + 1, day, hour, minute, 0, 0, base.zone).toInstant().toString())
            }, base.hour, base.minute, true).show()
        }, base.year, base.monthValue - 1, base.dayOfMonth).apply {
            datePicker.minDate = System.currentTimeMillis()
        }.show()
    }, enabled = !busy) { Text(tr("তারিখ ও সময় বাছুন", "Choose date and time")) }
    if (value.isNotBlank()) {
        Text(localTimeLabel(value))
        if (futureInstant(value) == null) Text(tr("ভবিষ্যতের সময় দিন।", "Choose a future time."), color = Danger)
    }
}

@Composable
internal fun workLabel(code: String) = when (code) {
    "contact" -> tr("যোগাযোগ", "Contact")
    "follow_up" -> tr("ফলো-আপ", "Follow-up")
    "visit" -> tr("ভিজিট", "Visit")
    "proposal" -> tr("প্রস্তাব", "Proposal")
    "training" -> tr("প্রশিক্ষণ", "Training")
    "sale_review" -> tr("বিক্রয় পর্যালোচনা", "Sale review")
    "assigned" -> tr("অর্পিত", "Assigned")
    "accepted" -> tr("গৃহীত", "Accepted")
    "submitted" -> tr("জমা হয়েছে", "Submitted")
    "revision" -> tr("সংশোধন", "Revision")
    "completed" -> tr("সম্পন্ন", "Completed")
    "connected" -> tr("কথা হয়েছে", "Connected")
    "not_reached" -> tr("যোগাযোগ হয়নি", "Not reached")
    "declined" -> tr("অনাগ্রহী", "Declined")
    else -> tr("অন্যান্য", "Other")
}

@Composable
internal fun AssignmentForm(org: String, team: List<FreshAgent>, lead: JSONObject, draft: WorkDraft, busy: Boolean, write: WriteAction) {
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(lead.getString("name"))
            Text(tr("সক্রিয় এজেন্টকে কাজ দিন", "Assign to an active agent"))
            if (team.isEmpty()) Text(tr("কোনো সক্রিয় এজেন্ট নেই।", "No active agents."), color = Muted)
            else {
                val agents = team.associate { it.userId to (it.displayName + " · " + it.userId.take(8)) }
                ChoiceField(agents[draft.owner] ?: tr("এজেন্ট বাছুন", "Select agent"), agents, !busy) { draft.owner = it }
                val kinds = if (lead.optBoolean("contact_permitted")) listOf("contact", "follow_up", "visit", "proposal", "training", "sale_review")
                    else listOf("training", "sale_review")
                val options = linkedMapOf<String, String>()
                kinds.forEach { options[it] = workLabel(it) }
                ChoiceField(options[draft.kind] ?: tr("কাজ বাছুন", "Choose task"), options, !busy) { draft.kind = it }
                Schedule(draft.due, busy) { draft.due = it }
                Button({
                    write("wf_assign_task", payload("p_org" to org, "p_lead" to lead.getString("id"),
                        "p_task" to draft.assignmentId, "p_owner" to draft.owner, "p_kind" to draft.kind,
                        "p_due" to draft.due, "p_version" to lead.getLong("version"))) { draft.selectLead(null) }
                }, enabled = !busy && draft.owner in agents && draft.kind in kinds && futureInstant(draft.due) != null) {
                    Text(tr("কাজ দিন", "Assign task"))
                }
            }
            TextButton({ draft.selectLead(null) }, enabled = !busy) { Text(tr("ফিরে যান", "Back to leads")) }
        }
    }
}

@Composable
internal fun TaskCard(member: FreshMember, task: JSONObject, data: FreshData, busy: Boolean, draft: WorkDraft, write: WriteAction) {
    val id = task.getString("id")
    val status = task.getString("status")
    fun transition(target: String) {
        write("wf_transition_task", payload("p_org" to member.org, "p_task" to id,
            "p_version" to task.getLong("version"), "p_status" to target)) {}
    }
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(workLabel(task.getString("kind")) + " · " + workLabel(status), fontWeight = FontWeight.Bold)
            Text(data.leads.find { it.optString("id") == task.optString("lead_id") }?.optString("name")
                ?: tr("লিড", "Lead") + " · " + task.optString("lead_id").take(8))
            Text(localTimeLabel(task.optString("due_at")), color = Muted)
            if (member.role == "manager") {
                val latest = data.reports.singleOrNull { reviewableReport(task, it) }
                if (latest == null) Text(tr("রিপোর্ট পাওয়া যায়নি। রিফ্রেশ করুন।", "Missing report. Refresh first."), color = Danger)
                else {
                    Text(data.team.find { it.userId == task.optString("owner_id") }?.displayName ?: task.optString("owner_id").take(8))
                    Text(tr("সর্বশেষ রিপোর্ট", "Latest report") + " · " + workLabel(latest.optString("outcome")))
                    Text(latest.getString("reviewed_note"))
                    val follow = latest.optString("outcome") == "follow_up"
                    val next = latest.optString("next_action_at")
                    if (follow) {
                        Text(tr("ফলো-আপ", "Follow-up") + " · " + localTimeLabel(next))
                        if (futureInstant(next) == null) Text(tr("সময় পেরিয়েছে। সংশোধন চান।", "Time passed. Request revision."), color = Danger)
                    }
                    Button({ transition("completed") }, enabled = !busy && (!follow || futureInstant(next) != null)) {
                        Text(tr("অনুমোদন", "Approve"))
                    }
                    TextButton({ transition("revision") }, enabled = !busy) { Text(tr("সংশোধন চান", "Request revision")) }
                }
            } else if (status in setOf("assigned", "revision")) {
                Button({ transition("accepted") }, enabled = !busy) { Text(tr("গ্রহণ করুন", "Accept")) }
            } else if (status == "accepted") {
                TextButton({ draft.selectTask(id) }, enabled = !busy) { Text(tr("রিপোর্ট লিখুন", "Write report")) }
            }
        }
    }
}

@Composable
internal fun ReportForm(s: FreshSession, m: FreshMember, task: JSONObject, draft: WorkDraft, busy: Boolean, write: WriteAction, expire: () -> Unit) {
    val taskId = task.getString("id")
    var unavailable by remember { mutableStateOf(false) }
    var pendingSpeech by remember { mutableStateOf<String?>(null) }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingSpeech == draft.reportId && !busy) {
            val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            draft.note = (draft.note + " " + text).trim().take(4000)
        }
        pendingSpeech = null
    }
    var reviewed by remember(draft.reportId, draft.note, draft.outcome, draft.next) { mutableStateOf(false) }
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(tr("কল রিপোর্ট", "Call report"))
            OutlinedTextField(draft.note, { draft.note = it.take(4000) }, Modifier.fillMaxWidth(),
                enabled = !busy, minLines = 3, label = { Text(tr("কলের পর নিজের নোট", "After-call note")) })
            Text(tr("শুধু নিজের বক্তব্য দিন। ফোনের স্পিচ সেবা অডিও প্রক্রিয়া করতে পারে।",
                "Dictate only your own note. The device speech service may process audio."), color = Muted)
            OutlinedButton({
                try {
                    unavailable = false
                    pendingSpeech = draft.reportId
                    speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
                } catch (_: Exception) { unavailable = true; pendingSpeech = null }
            }, enabled = !busy) { Text(tr("মুখে বলুন", "Dictate note")) }
            if (unavailable) Text(tr("স্পিচ সেবা নেই। লিখে দিন।", "Speech unavailable. Type instead."), color = Danger)
            val outcomes = linkedMapOf<String, String>()
            listOf("connected", "not_reached", "follow_up", "declined", "other").forEach { outcomes[it] = workLabel(it) }
            ChoiceField(workLabel(draft.outcome), outcomes, !busy) { draft.outcome = it }
            val follow = draft.outcome == "follow_up"
            if (follow) Schedule(draft.next, busy) { draft.next = it }
            if (task.optString("kind") in setOf("contact", "follow_up", "visit", "proposal")) {
                GuidancePanel(s, m, taskId, draft.note, draft.outcome, !busy, expire) { draft.note = it }
            }
            CheckLine(tr("রিপোর্ট ও ফলাফল যাচাই করেছি", "I reviewed the note and outcome"), reviewed, !busy) { reviewed = it }
            Button({
                write("wf_submit_report", payload("p_org" to m.org, "p_task" to taskId, "p_report" to draft.reportId,
                    "p_version" to task.getLong("version"), "p_note" to draft.note.trim(), "p_outcome" to draft.outcome,
                    "p_next" to if (follow) draft.next else null)) { draft.selectTask(null) }
            }, enabled = !busy && reviewed && draft.note.isNotBlank() && (!follow || futureInstant(draft.next) != null)) {
                Text(tr("রিপোর্ট জমা দিন", "Submit report"))
            }
            TextButton({ draft.selectTask(null) }, enabled = !busy) { Text(tr("খসড়া বাদ দিন", "Discard draft")) }
        }
    }
}
