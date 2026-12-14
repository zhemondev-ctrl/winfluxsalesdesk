package space.trendflux.winflux.agent.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.trendflux.winflux.agent.reportVolumeCsv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.trendflux.winflux.agent.AppModel
import space.trendflux.winflux.agent.STAGES
import space.trendflux.winflux.agent.Sync
import space.trendflux.winflux.agent.failureLabel
import space.trendflux.winflux.agent.numberLabel
import space.trendflux.winflux.agent.resultLabel
import space.trendflux.winflux.agent.stageLabel
import space.trendflux.winflux.agent.submittedCallStats
import java.time.Instant
import java.time.ZoneId
import space.trendflux.winflux.agent.ReportFilters
import space.trendflux.winflux.agent.ReportOutcome
import space.trendflux.winflux.agent.filterReports
import space.trendflux.winflux.agent.reportVolume

@Composable
fun CallsScreen(model: AppModel) {
    val bn = LocalBengali.current
    val onCall = model.callMark?.onCall == true
    var days by remember { mutableIntStateOf(7) }
    var outcome by remember { mutableStateOf(ReportOutcome.ALL) }
    var query by remember { mutableStateOf("") }
    val filtered = filterReports(model.recent, ReportFilters(days, outcome, query), Instant.now(), ZoneId.systemDefault())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("এখন কলে আছেন?", "On a call now?"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        tr("আপনি নিজে চাপলে তবেই ম্যানেজার “কলে আছেন” দেখেন। অ্যাপ আপনার ফোনের কল দেখে না, রেকর্ডও করে না।", "Your manager sees “on a call” only when you tap this yourself. The app does not watch or record your phone's calls."),
                        color = Muted, style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = { model.markCall(!onCall) }, enabled = !model.callBusy, modifier = Modifier.fillMaxWidth().height(52.dp).testTag("call-switch"), shape = RoundedCornerShape(14.dp),
                        colors = if (onCall) ButtonDefaults.buttonColors(containerColor = Ink, contentColor = Cream) else ButtonDefaults.buttonColors(),
                    ) { Text(if (onCall) tr("কল শেষ", "End call") else tr("কল শুরু", "Start call"), fontWeight = FontWeight.SemiBold) }
                    model.callFailed?.let { Text(failureLabel(it, "", bn), color = Danger, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        item { CompanyCallDetectionSettings(model) }
        item { SectionTitle(tr("আমার রিপোর্ট — গত ৭ দিন", "My reports — last 7 days")) }
        item { SyncLine(model.recentSync, model.recent.isNotEmpty(), model::refresh) }
        if (model.recent.isEmpty() && model.recentSync is Sync.Done) item {
            EmptyNote(tr("এখনও কোনো রিপোর্ট নেই", "No reports yet"), tr("কোনো লিড খুলে “রিপোর্ট দিন” চাপলে তা এখানে দেখাবে।", "Open a lead and tap “Report”; it will show here."))
        }
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("রিপোর্ট ফিল্টার", "Report filters"), style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = query, onValueChange = { query = it.take(100) },
                        label = { Text(tr("লিডের নাম", "Lead name")) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 3, 7).forEach { count ->
                            FilterChip(selected = days == count, onClick = { days = count },
                                label = { Text(tr("$count দিন", "$count d")) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(ReportOutcome.ALL to tr("সব", "All"),
                            ReportOutcome.CONNECTED to tr("সংযুক্ত", "Connected"),
                            ReportOutcome.OTHER to tr("অন্যান্য", "Other")).forEach { (value, label) ->
                            FilterChip(selected = outcome == value, onClick = { outcome = value }, label = { Text(label) })
                        }
                    }
                    Text(tr("মিল: ${filtered.size}", "Matches: ${filtered.size}"), color = Muted)
                    Text(tr("স্থানীয় তারিখ অনুযায়ী; শুধু জমা দেওয়া রিপোর্ট।", "Local calendar dates; submitted reports only."), color = Muted)
                    if (model.recent.isNotEmpty() && filtered.isEmpty()) Text(tr("কোনো মিল নেই", "No matching reports"))
                }
            }
        }
        items(filtered, key = { it.id }) { contact -> ContactRow(contact, showLead = true, onOpen = { model.open(contact.leadId) }) }
    }
}

// Counts drawn only from what is recorded: this person's own reports and their open leads.
@Composable
fun IntelligenceScreen(model: AppModel) {
    val bn = LocalBengali.current
    val contacts = model.recent
    val reached = contacts.count { it.result == "connected" }
    val moved = contacts.count { it.progressed }
    val now = Instant.now()
    val submitted = submittedCallStats(contacts, now)
    val volume = reportVolume(contacts, now, ZoneId.systemDefault())
    val peak = (volume.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportStatus by remember { mutableStateOf("") }
    var exportBusy by remember { mutableStateOf(false) }
    var exportPayload by remember { mutableStateOf<String?>(null) }
    val exported = tr("CSV সংরক্ষিত হয়েছে", "CSV saved")
    val exportFailed = tr("CSV সংরক্ষণ করা যায়নি", "Could not save CSV")
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val payload = exportPayload
        exportPayload = null
        if (uri == null || payload == null) {
            exportBusy = false
        } else {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("No output stream")
                        stream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    }
                    exportStatus = exported
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { exportStatus = exportFailed }
                finally { exportBusy = false }
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionTitle(tr("গত ৭ দিনে আমার কাজ", "My work in the last 7 days")) }
        item { SyncLine(model.recentSync, contacts.isNotEmpty(), model::refresh) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Figure(numberLabel(contacts.size, bn), tr("যোগাযোগ", "Contacts"), Modifier.weight(1f))
                Figure(numberLabel(reached, bn), tr("সংযুক্ত রিপোর্ট", "Connected reports"), Modifier.weight(1f))
                Figure(numberLabel(moved, bn), tr("বিক্রি এগিয়েছে", "Moved forward"), Modifier.weight(1f))
            }
        }
        if (contacts.isNotEmpty()) item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("ফলাফল অনুযায়ী", "By result"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    contacts.groupingBy { it.result }.eachCount().entries.sortedByDescending { it.value }.forEach { (result, count) ->
                        Row { Text(resultLabel(result, bn), Modifier.weight(1f)); Text(numberLabel(count, bn), fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("জমা দেওয়া কলের তথ্য", "Submitted call-log evidence"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    listOf(
                        tr("আউটগোয়িং", "Outgoing") to submitted.outgoing,
                        tr("ইনকামিং", "Incoming") to submitted.incoming,
                        tr("মিসড", "Missed") to submitted.missed,
                        tr("সংশ্লিষ্ট লিড", "Matched leads") to submitted.leads,
                    ).forEach { (label, count) ->
                        Row { Text(label, Modifier.weight(1f)); Text(numberLabel(count, bn), fontWeight = FontWeight.SemiBold) }
                    }
                    Text(tr("মোট সময়: ${submitted.seconds} সেকেন্ড", "Total duration: ${submitted.seconds} seconds"), fontWeight = FontWeight.Medium)
                    Text(tr("গত ৭ দিনের সংরক্ষিত রিপোর্টের নির্বাচিত কল তথ্য। একই তথ্য একবার গোনা হয়। নোট সম্পাদনাযোগ্য; সার্ভার যাচাই করেনি। তালিকা অসম্পূর্ণ হতে পারে।", "Selected call metadata from saved reports in the last seven days, counted once per matching entry. Notes are editable and not server verified. Coverage may be incomplete."), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("দৈনিক রিপোর্ট — গত ৭ দিন", "Daily report volume — last 7 days"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    volume.forEach { day ->
                        Row {
                            Text(day.date.toString(), Modifier.weight(1f))
                            Text(numberLabel(day.count, bn), fontWeight = FontWeight.SemiBold)
                        }
                        LinearProgressIndicator(progress = { day.count.toFloat() / peak }, modifier = Modifier.fillMaxWidth())
                    }
                    Text(tr("জমা দেওয়া রিপোর্ট; লাইভ কল সংখ্যা নয়।", "Saved reports, not live call counts."), color = Muted)
                    OutlinedButton(onClick = {
                        exportStatus = ""
                        exportPayload = reportVolumeCsv(volume)
                        exportBusy = true
                        try { export.launch("winflux-report-volume.csv") }
                        catch (_: Exception) { exportPayload = null; exportBusy = false; exportStatus = exportFailed }
                    }, enabled = !exportBusy && model.recentSync is Sync.Done) {
                        Text(tr("দৈনিক রিপোর্ট CSV", "Export daily report CSV"))
                    }
                    Text(tr("শুধু তারিখ ও সংখ্যা; নাম, ফোন নম্বর বা নোট নেই।", "Dates and counts only; no names, numbers or notes."), color = Muted)
                    if (exportStatus.isNotBlank()) Text(exportStatus, color = Muted)
                }
            }
        }
        item { SectionTitle(tr("আমার খোলা লিড — ধাপ অনুযায়ী", "My open leads — by stage")) }
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    STAGES.filter { it != "won" && it != "lost" }.forEach { stage ->
                        Row { Text(stageLabel(stage, bn), Modifier.weight(1f)); Text(numberLabel(model.leads.count { it.stage == stage }, bn), fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
        item {
            Text(
                tr("এই সংখ্যাগুলো শুধু সংরক্ষিত রিপোর্ট থেকে গোনা। কলের আগে AI গাইড পেতে কোনো লিড খুলুন।", "These numbers are counted only from saved reports. Open a lead to get the AI guide before a call."),
                color = Muted, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    Panel(modifier) {
        Column {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Ink)
            Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun ProfileScreen(model: AppModel) {
    var changing by rememberSaveable { mutableStateOf(false) }
    val member = model.member
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel {
            Column {
                Text(member?.displayName?.ifBlank { null } ?: tr("আমার প্রোফাইল", "My profile"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (member != null) Text(
                    (if (member.role == "manager") tr("অপারেটর", "Operator") else tr("এজেন্ট", "Agent")) + if (member.orgName.isNotBlank()) " · ${member.orgName}" else "",
                    color = Muted, modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Panel {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("ভাষা", "Language"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(true to "বাংলা", false to "English").forEach { (bengali, name) ->
                        FilterChip(selected = model.bengali == bengali, onClick = { model.chooseLanguage(bengali) }, label = { Text(name) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Emerald, selectedLabelColor = Ink))
                    }
                }
            }
        }
        Panel {
            if (changing) Column {
                ChangePinForm(model, forced = false, onDone = {})
                OutlinedButton(onClick = { changing = false }, modifier = Modifier.padding(top = 8.dp), shape = RoundedCornerShape(12.dp)) { Text(tr("বন্ধ করুন", "Close"), color = Ink) }
            } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("সাইন-ইন পিন", "Sign-in PIN"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                OutlinedButton(onClick = { changing = true }, shape = RoundedCornerShape(12.dp)) { Text(tr("পিন বদলান", "Change PIN"), color = Ink) }
            }
        }
        Panel {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("এই অ্যাপ যা করে না", "What this app does not do"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    tr("অনুমতি ও আপনার অনুরোধে শুধু বর্তমান লিডের কল লগ দেখা যায়। ব্যক্তিগত কল আপলোড বা কল রেকর্ড করা হয় না। কন্টাক্ট, লোকেশন ও মাইক্রোফোন ব্যবহার করা হয় না।", "With permission and your request, the current lead’s call history can be reviewed. No personal call uploads or recording; no contacts, location or microphone access."),
                    color = Muted, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Button(onClick = model::signOut, modifier = Modifier.fillMaxWidth().height(52.dp).testTag("sign-out"), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink, contentColor = Cream)) {
            Text(tr("সাইন আউট", "Sign out"), fontWeight = FontWeight.SemiBold)
        }
        Text("WinFlux 3.0.13", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}
