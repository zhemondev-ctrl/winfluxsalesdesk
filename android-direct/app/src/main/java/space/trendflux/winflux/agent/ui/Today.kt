package space.trendflux.winflux.agent.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.trendflux.winflux.agent.ActionStatus
import space.trendflux.winflux.agent.AppModel
import space.trendflux.winflux.agent.Sync
import space.trendflux.winflux.agent.actionStatus
import space.trendflux.winflux.agent.byUrgency
import space.trendflux.winflux.agent.numberLabel
import space.trendflux.winflux.agent.eligibleSalesLead
import space.trendflux.winflux.agent.nextFocusLead
import space.trendflux.winflux.agent.actionLabel
import java.time.Instant
import java.time.ZoneId

@Composable
fun TodayScreen(model: AppModel, onAllLeads: () -> Unit, onInbox: () -> Unit = {}, onDialer: () -> Unit = {}, onProperties: () -> Unit = {}, onInsights: () -> Unit = {}) {
    val bn = LocalBengali.current
    val context = LocalContext.current
    val now = Instant.now()
    val zone = ZoneId.systemDefault()
    val ordered = byUrgency(model.leads.filter(::eligibleSalesLead), now, zone) { it.nextFollowUpAt }
    val focus = nextFocusLead(ordered, now, zone)
    val status = { at: Instant? -> actionStatus(at, now, zone) }
    val late = ordered.count { status(it.nextFollowUpAt).let { s -> s == ActionStatus.OVERDUE || s == ActionStatus.ESCALATED } }
    val today = ordered.count { status(it.nextFollowUpAt) == ActionStatus.TODAY }
    val unplanned = ordered.count { status(it.nextFollowUpAt) == ActionStatus.NONE }
    val tasks = ordered.filter { status(it.nextFollowUpAt) != ActionStatus.UPCOMING }
    val later = ordered.size - tasks.size
    val call = { leadId: String, phone: String -> if (openDialler(context, phone)) model.noteDialled(leadId) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = Ink, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        model.member?.displayName?.takeIf { it.isNotBlank() }?.let { tr("স্বাগতম, $it", "Welcome, $it") } ?: tr("স্বাগতম", "Welcome"),
                        color = Cream, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        when {
                            model.leadsSync !is Sync.Done && model.leads.isEmpty() -> tr("আপনার আজকের কাজ আনা হচ্ছে।", "Fetching your work for today.")
                            tasks.isEmpty() -> tr("এই মুহূর্তে কোনো বাকি কাজ নেই।", "Nothing is waiting on you right now.")
                            else -> tr("${numberLabel(tasks.size, bn)}টি লিডে এখন কাজ বাকি।", "${tasks.size} leads need you now.")
                        },
                        color = Cream.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp),
                    )
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Count(numberLabel(late, bn), tr("দেরি", "Late"), Modifier.weight(1f))
                        Count(numberLabel(today, bn), tr("আজ", "Today"), Modifier.weight(1f))
                        Count(numberLabel(unplanned, bn), tr("পরিকল্পনা নেই", "No plan"), Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("সেলস কমান্ড হাব", "Sales Command Hub"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(tr("নির্ধারিত লিড, ফলোআপ এবং প্রপার্টি এক জায়গায়।", "Assigned leads, follow-ups and properties in one workspace."), color = Muted)
                    Button(onClick = onInbox, modifier = Modifier.fillMaxWidth()) { Text(tr("সেন্ট্রাল লিড ইনবক্স", "Central Lead Inbox")) }
                    Button(onClick = onDialer, modifier = Modifier.fillMaxWidth()) { Text(tr("বিজনেস ডায়ালার", "Business Dialer")) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onProperties, modifier = Modifier.weight(1f)) { Text(tr("প্রপার্টি", "Properties")) }
                        TextButton(onClick = onInsights, modifier = Modifier.weight(1f)) { Text(tr("বিশ্লেষণ", "Insights")) }
                    }
                    Text(tr("ভয়েস নোট ও AI পরামর্শ: নির্ধারিত লিডের রিপোর্ট খুলুন।", "Voice notes and AI coaching: open an assigned lead report."), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { SyncLine(model.leadsSync, model.leads.isNotEmpty(), model::refresh) }
        if (model.memberKnown && model.member == null) item {
            EmptyNote(tr("আপনি এখনও কোনো দলে নেই", "You are not on a team yet"), tr("ম্যানেজারকে বলুন আপনাকে WinFlux-এর দলে যুক্ত করতে।", "Ask your manager to add you to the WinFlux team."))
        }
        if (focus != null && model.leadsSync is Sync.Done) item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("পরবর্তী সেরা কাজ", "Next best action"), color = Muted, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text(focus.name.ifBlank { focus.phone }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(actionLabel(focus.nextAction, bn), style = MaterialTheme.typography.bodyLarge)
                    StatusPill(status(focus.nextFollowUpAt))
                    Text(tr("নির্ধারিত ফলোআপের সময় ও অগ্রাধিকারের ভিত্তিতে।", "Based on recorded follow-up deadlines and priority."), color = Muted, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { model.open(focus.id) }, modifier = Modifier.fillMaxWidth()) { Text(tr("লিড খুলে প্রস্তুতি নিন", "Open lead and prepare")) }
                }
            }
        }
        if (tasks.isNotEmpty()) {
            item { SectionTitle(tr("এখন যা করতে হবে", "Do these now")) }
            items(tasks, key = { it.id }) { lead -> LeadRow(lead, onOpen = { model.open(lead.id) }, onCall = { call(lead.id, lead.phone) }) }
        } else if (model.leadsSync is Sync.Done) item {
            EmptyNote(
                tr("আজকের কাজ শেষ", "All caught up"),
                if (ordered.isEmpty()) tr("এখন যোগাযোগযোগ্য খোলা লিড নেই। সব লিড তালিকায় দেখতে পারেন।", "No contactable open leads right now. Review the full lead list.")
                else tr("সব লিডের পরের ধাপ সামনের দিনে ঠিক করা আছে।", "Every lead has its next step planned for a later day."),
            )
        }
        if (later > 0) item {
            TextButton(onClick = onAllLeads) { Text(tr("সামনের ${numberLabel(later, bn)}টি লিডসহ সব লিড দেখুন", "See all leads, including $later planned for later")) }
        }
    }
}

@Composable
private fun Count(value: String, label: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(14.dp), color = Color(0x1AFFFFFF), modifier = modifier) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, color = Lime, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, color = Cream.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
