package space.trendflux.winflux.agent.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.trendflux.winflux.agent.*

@Composable
fun CentralInboxScreen(model: AppModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var consent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<LeadImportPreview?>(null) }
    var staff by remember { mutableStateOf("") }
    var manualOpen by remember { mutableStateOf(false) }
    var manualName by remember { mutableStateOf("") }
    var manualPhone by remember { mutableStateOf("") }
    var manualSource by remember { mutableStateOf("") }
    var manualError by remember { mutableStateOf(false) }
    var allocations by remember { mutableStateOf<List<AllocationPreview>>(emptyList()) }
    val manager = model.member?.role == "manager"
    val authorized = model.leadsSync is Sync.Done && manager
    LaunchedEffect(authorized) {
        if (!authorized) {
            consent = false; preview = null; allocations = emptyList(); staff = ""
            manualOpen = false; manualName = ""; manualPhone = ""; manualSource = ""; manualError = false
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && consent && authorized) {
            busy = true; error = false; preview = null; allocations = emptyList()
            val existing = model.leads.map { it.phone }.toSet()
            scope.launch {
                try {
                    val result = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { previewLeadCsv(it, existing) } ?: error("Cannot read file")
                    }
                    if (model.member?.role == "manager" && model.leadsSync is Sync.Done && consent) preview = result
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { error = true }
                finally { busy = false }
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(tr("সেন্ট্রাল লিড ইনবক্স", "Central Lead Inbox"))
                    Text(tr("ম্যানেজারের অনুমোদিত ব্যবসায়িক লিডের খসড়া। সার্ভারে আপলোড বা লিড তৈরি হয় না।", "Manager-only authorized business lead drafts. No upload or CRM lead creation occurs."), color = Muted)
                    if (!manager) Text(tr("লিড সংগ্রহ ও বণ্টনের জন্য ম্যানেজারের সাথে যোগাযোগ করুন।", "Ask your manager about lead intake and assignment."), color = Muted)
                    SyncLine(model.leadsSync, model.leads.isNotEmpty(), model::refresh)
                    Row { Checkbox(checked = consent, enabled = !busy && authorized, onCheckedChange = { consent = it; if (!it) { preview = null; allocations = emptyList(); staff = ""; error = false; manualOpen = false; manualName = ""; manualPhone = ""; manualSource = ""; manualError = false } }); Text(tr("এই ব্যবসায়িক তথ্য ব্যবহারের অনুমতি আছে", "I am authorized to use this business information"), modifier = Modifier.padding(top = 12.dp)) }
                    Button(onClick = { picker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain")) }, enabled = authorized && consent && !busy, modifier = Modifier.fillMaxWidth()) { Text(tr("CSV নির্বাচন করুন", "Choose CSV")) }
                    Text("name,phone,source  ·  UTF-8  ·  1,000 rows max", color = Muted, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { manualOpen = !manualOpen }, enabled = authorized && consent && !busy, modifier = Modifier.fillMaxWidth()) { Text(tr("একটি লিড খসড়া যোগ করুন", "Add a lead draft")) }
                    if (manualOpen && authorized && consent) {
                        OutlinedTextField(manualName, { manualName = it.take(100); manualError = false }, label = { Text(tr("নাম", "Name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(manualPhone, { manualPhone = it.take(40); manualError = false }, label = { Text(tr("ফোন", "Phone")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(manualSource, { manualSource = it.take(100); manualError = false }, label = { Text(tr("উৎস", "Source")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(enabled = !busy && manualName.isNotBlank() && manualPhone.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                            val row = validatedLeadDraft(manualName, manualPhone, manualSource.ifBlank { "Manual" })
                            val next = row?.let { appendLeadDraft(preview, it, model.leads.map { lead -> lead.phone }.toSet()) }
                            if (next == null) manualError = true else {
                                preview = next; allocations = emptyList(); manualName = ""; manualPhone = ""; manualSource = ""; manualError = false
                            }
                        }) { Text(tr("খসড়ায় যোগ করুন", "Add to review")) }
                        if (manualError) Text(tr("ভুল তথ্য, ডুপ্লিকেট অথবা খসড়ার সীমা পূর্ণ।", "Invalid data, duplicate or draft limit reached."), color = Danger)
                    }
                    Text(tr("PDF, Excel ও ছবি: পরবর্তী parser integration প্রয়োজন।", "PDF, Excel and images require separate parser integration."), color = Muted)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (error) Text(tr("ফাইল পড়া যায়নি। UTF-8 CSV, সঠিক header ও সীমা যাচাই করুন।", "Could not read file. Check UTF-8 CSV, required headers and limits."), color = Danger)
                }
            }
        }
        val result = preview
        if (result != null && consent && authorized) {
            item {
                Panel {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle(tr("পর্যালোচনা", "Review"))
                        Text(tr("গ্রহণযোগ্য: ${result.rows.size} · ভুল: ${result.invalid} · ডুপ্লিকেট: ${result.duplicates}", "Valid: ${result.rows.size} · Invalid: ${result.invalid} · Duplicate: ${result.duplicates}"))
                        Text(tr("ডুপ্লিকেট পরীক্ষা শুধু বর্তমান খসড়া ও দৃশ্যমান লিডের বিরুদ্ধে।", "Deduplication covers this draft and visible leads only."), color = Muted)
                        OutlinedButton(onClick = { preview = null; allocations = emptyList(); staff = "" }, modifier = Modifier.fillMaxWidth()) { Text(tr("খসড়া মুছুন", "Clear draft")) }
                    }
                }
            }
            items(result.rows.take(20), key = { it.phone }) { row ->
                Panel { Column { Text(row.name); Text("••••${row.phone.takeLast(4)} · ${row.source.ifBlank { "CSV" }}", color = Muted) } }
            }
            if (result.rows.size > 20) item { Text(tr("প্রথম ২০টি দেখানো হয়েছে।", "Showing first 20 rows."), color = Muted) }
            if (manager && result.rows.isNotEmpty()) item {
                Panel {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle(tr("লিড বণ্টন খসড়া", "Lead distribution preview"))
                        Text(tr("সমান বণ্টনের খসড়া; টিম সদস্যের যোগ্যতা সার্ভারে যাচাই হয়নি।", "Equal-share draft; staff eligibility is not verified by the server."), color = Muted)
                        OutlinedTextField(staff, { staff = it.take(800); allocations = emptyList() }, label = { Text(tr("কর্মী কোড (কমা দিয়ে)", "Staff codes, comma-separated")) }, modifier = Modifier.fillMaxWidth())
                        val codes = staff.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                        val valid = codes.size in 1..50 && codes.all { it.matches(Regex("[A-Za-z0-9_-]{1,32}")) }
                        Button(enabled = valid, onClick = { allocations = previewAllocation(result.rows.size, codes) }, modifier = Modifier.fillMaxWidth()) { Text(tr("বণ্টন দেখুন", "Preview distribution")) }
                        allocations.forEach { Text("${it.staff}: ${it.count}") }
                        Text(tr("এটি কোনো লিড অ্যাসাইন করে না।", "This does not assign any leads."), color = Muted)
                    }
                }
            }
        }
    }
}

@Composable
fun AssignedDialerScreen(model: AppModel, onDialled: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val allowed = model.leadsSync is Sync.Done && model.member != null
    val candidates = if (allowed) model.leads.filter(::eligibleSalesLead).filter {
        query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) || it.phone.filter(Char::isDigit).contains(query.filter(Char::isDigit).takeIf { q -> q.length >= 3 } ?: "\u0000")
    } else emptyList()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(tr("উইনফ্লাক্স বিজনেস ডায়ালার", "WinFlux Business Dialer"))
                    Text(tr("শুধু আপনার অনুমোদিত লিড। কলের আগে ফোনের নিজস্ব ডায়ালারে নম্বর দেখুন।", "Only your eligible assigned leads. Review the number in the system dialer before calling."), color = Muted)
                    OutlinedTextField(query, { query = it.take(60); failed = false }, label = { Text(tr("নাম বা নম্বর", "Name or number")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    SyncLine(model.leadsSync, model.leads.isNotEmpty(), model::refresh)
                    if (failed) Text(tr("ডায়ালার খোলা যায়নি।", "Could not open the dialer."), color = Danger)
                }
            }
        }
        if (candidates.isEmpty()) item { EmptyNote(tr("কোনো যোগাযোগযোগ্য লিড নেই", "No eligible leads"), tr("লিড হালনাগাদ করুন বা অনুসন্ধান বদলান।", "Refresh leads or change your search.")) }
        items(candidates, key = { it.id }) { lead ->
            LeadRow(lead, onOpen = { onDialled(); model.open(lead.id) }, onCall = {
                val current = model.leads.firstOrNull { it.id == lead.id }
                if (model.leadsSync is Sync.Done && current != null && eligibleSalesLead(current)) {
                    if (openDialler(context, current.phone)) { model.noteDialled(current.id); onDialled() } else failed = true
                }
            })
        }
    }
}
