package space.trendflux.winflux.agent.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.trendflux.winflux.agent.AppModel
import space.trendflux.winflux.agent.BriefState
import space.trendflux.winflux.agent.Sync
import space.trendflux.winflux.agent.Contact
import space.trendflux.winflux.agent.actionLabel
import space.trendflux.winflux.agent.actionStatus
import space.trendflux.winflux.agent.channelLabel
import space.trendflux.winflux.agent.failureLabel
import space.trendflux.winflux.agent.isClosedStage
import space.trendflux.winflux.agent.reasonLabel
import space.trendflux.winflux.agent.resultLabel
import space.trendflux.winflux.agent.stageLabel
import space.trendflux.winflux.agent.whenLabel
import java.time.Instant
import java.time.ZoneId

@Composable
fun LeadScreen(model: AppModel) {
    val bn = LocalBengali.current
    val context = LocalContext.current
    val lead = model.openLead
    val noDialler = tr("এই ফোনে ডায়ালার পাওয়া যায়নি।", "No dialler was found on this phone.")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SyncLine(model.detailSync, lead != null, model::refresh) }
        if (lead == null) return@LazyColumn
        val closed = isClosedStage(lead.stage)
        item {
            Panel {
                Column {
                    Text(lead.name.ifBlank { lead.phone }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(lead.phone, color = Muted, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 2.dp))
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill(stageLabel(lead.stage, bn), Color(0xFFE3EEE9), Ink)
                        if (!closed) StatusPill(actionStatus(lead.nextFollowUpAt, Instant.now(), ZoneId.systemDefault()))
                    }
                    if (lead.source.isNotBlank()) Text(tr("উৎস: ${lead.source}", "Source: ${lead.source}"), color = Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
                }
            }
        }
        if (lead.doNotContact) item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Text(
                    tr("এই ক্লায়েন্ট যোগাযোগ করতে নিষেধ করেছেন। কল বা মেসেজ করবেন না। শুধু ম্যানেজার এটি তুলতে পারেন।", "This client asked not to be contacted. Do not call or message. Only a manager can lift this."),
                    Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Medium,
                )
            }
        }
        if (!closed) item {
            Panel {
                Column {
                    Text(tr("পরবর্তী কাজ", "Next action"), color = Muted, style = MaterialTheme.typography.labelLarge)
                    Text(actionLabel(lead.nextAction, bn), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                    Text(whenLabel(lead.nextFollowUpAt, bn), color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (model.dialledLeadId == lead.id) item {
            Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFFFEBC7), modifier = Modifier.fillMaxWidth()) {
                Text(
                    tr("ডায়ালার খোলা হয়েছিল। কল হয়ে থাকলে এখনই রিপোর্ট দিন — অ্যাপ নিজে থেকে কল ধরে নেয় না।", "The dialler was opened. If you made the call, report it now — the app does not assume a call happened."),
                    Modifier.padding(14.dp), color = Ink, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { if (openDialler(context, lead.phone)) model.noteDialled(lead.id) else Toast.makeText(context, noDialler, Toast.LENGTH_LONG).show() },
                    enabled = !lead.doNotContact, modifier = Modifier.weight(1f).height(52.dp).testTag("lead-call"), shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                    Text(tr("কল করুন", "Call"), fontWeight = FontWeight.SemiBold)
                }
                // Reopening a closed lead is a manager's decision, made in the web app.
                OutlinedButton(onClick = model::startReport, enabled = !closed && !lead.doNotContact && model.detailSync is Sync.Done, modifier = Modifier.weight(1f).height(52.dp).testTag("lead-report"), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Filled.Create, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                    Text(if (model.hasPendingReport(lead.id)) tr("খসড়া খুলুন", "Resume draft") else tr("রিপোর্ট দিন", "Report"), fontWeight = FontWeight.SemiBold, color = if (closed) Muted else Ink)
                }
            }
        }
        if (lead.notes.isNotBlank()) item {
            Panel { Column { Text(tr("নোট", "Notes"), color = Muted, style = MaterialTheme.typography.labelLarge); Text(lead.notes, Modifier.padding(top = 4.dp)) } }
        }
        if (!closed && !lead.doNotContact) item { BriefCard(model) }
        item { SectionTitle(tr("যোগাযোগের ইতিহাস", "Contact history")) }
        if (model.history.isEmpty()) item {
            Text(tr("এই লিডে এখনও কোনো রিপোর্ট নেই।", "No reports on this lead yet."), color = Muted)
        }
        items(model.history, key = { it.id }) { ContactRow(it, showLead = false) }
    }
}

@Composable
private fun BriefCard(model: AppModel) {
    val bn = LocalBengali.current
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Star, contentDescription = null, tint = Emerald, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                Text(tr("কলের আগে AI গাইড", "AI guide before the call"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            when (val state = model.brief) {
                BriefState.None -> {
                    Text(tr("এই লিডের রেকর্ড থেকে খসড়া পরামর্শ। চাইলে তবেই তৈরি হয়; ক্লায়েন্টের নাম ও নম্বর AI-কে দেওয়া হয় না।", "A draft suggestion from this lead's own record. It is made only when you ask; the client's name and number are not given to the AI."), color = Muted, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = model::askBrief, shape = RoundedCornerShape(12.dp)) { Text(tr("গাইড তৈরি করুন", "Prepare guide"), color = Ink) }
                }
                BriefState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Emerald, strokeWidth = 2.dp); Spacer(Modifier.width(10.dp))
                    Text(tr("তৈরি হচ্ছে…", "Preparing…"), color = Muted)
                }
                is BriefState.Failed -> {
                    Text(failureLabel(state.problem, state.code, bn), color = Danger, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = model::askBrief, shape = RoundedCornerShape(12.dp)) { Text(tr("আবার চেষ্টা", "Retry"), color = Ink) }
                }
                is BriefState.Ready -> {
                    val brief = state.brief
                    BriefList(tr("যা জানা আছে", "Already known"), brief.known, tr("রেকর্ডে এখনও কিছু নেই।", "Nothing in the record yet."))
                    BriefList(tr("যা জানতে হবে", "Find out on this call"), brief.missing, "—")
                    if (brief.script.isNotBlank()) { Text(tr("যেভাবে শুরু করবেন", "How to open"), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge); Text(brief.script) }
                    if (brief.expectedAction.isNotBlank()) { Text(tr("এই কলের লক্ষ্য", "Aim of this call"), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge); Text(brief.expectedAction) }
                    Text(tr("AI-এর খসড়া — নিজে মিলিয়ে নিন।", "Drafted by AI — check it yourself."), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun BriefList(title: String, lines: List<String>, empty: String) {
    Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
    if (lines.isEmpty()) Text(empty, color = Muted) else lines.forEach { Text("• $it") }
}

@Composable
fun ContactRow(contact: Contact, showLead: Boolean, onOpen: (() -> Unit)? = null) {
    val bn = LocalBengali.current
    Panel(onClick = onOpen) {
        Column {
            if (showLead && contact.leadName.isNotBlank()) Text(contact.leadName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(resultLabel(contact.result, bn), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                if (contact.progressed) Pill(tr("বিক্রি এগিয়েছে", "Moved forward"), Color(0xFFD3F4E4), Ink)
            }
            Text(channelLabel(contact.channel, bn) + " · " + whenLabel(contact.at, bn), color = Muted, style = MaterialTheme.typography.bodySmall)
            if (contact.reason.isNotBlank()) Text(tr("কারণ: ${reasonLabel(contact.reason, bn)}", "Reason: ${reasonLabel(contact.reason, bn)}"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            if (contact.summary.isNotBlank()) Text(contact.summary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
