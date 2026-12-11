package space.trendflux.winflux.agent.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import space.trendflux.winflux.agent.AppModel
import space.trendflux.winflux.agent.Sync
import space.trendflux.winflux.agent.LeadFilter
import space.trendflux.winflux.agent.filterLeads
import java.time.Instant
import java.time.ZoneId

@Composable
fun LeadsScreen(model: AppModel) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var filterName by rememberSaveable { mutableStateOf(LeadFilter.ALL.name) }
    val filter = LeadFilter.entries.firstOrNull { it.name == filterName } ?: LeadFilter.ALL
    val wanted = query.trim()
    val digits = wanted.filter(Char::isDigit)
    val shown = filterLeads(model.leads, filter, Instant.now(), ZoneId.systemDefault()).filter {
        wanted.isEmpty() || it.name.contains(wanted, ignoreCase = true) || (digits.length >= 3 && it.phone.filter(Char::isDigit).contains(digits))
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(60) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                label = { Text(tr("নাম বা ফোন নম্বর", "Name or phone")) },
            )
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val options = listOf(
                    LeadFilter.ALL to tr("সব", "All"),
                    LeadFilter.DUE to tr("ফলোআপ বাকি", "Due"),
                    LeadFilter.NO_PLAN to tr("পরিকল্পনা নেই", "No plan"),
                    LeadFilter.UPCOMING to tr("সামনে", "Upcoming"),
                    LeadFilter.BLOCKED to tr("যোগাযোগ নিষেধ", "Do not contact")
                )
                options.forEach { (value, label) ->
                    FilterChip(selected = filter == value, onClick = { filterName = value.name }, label = { Text(label) })
                }
            }
        }
        item { SyncLine(model.leadsSync, model.leads.isNotEmpty(), model::refresh) }
        if (model.leadsSync is Sync.Done) item { Text(tr("${shown.size}টি লিড", "${shown.size} leads"), color = Muted) }
        items(shown, key = { it.id }) { lead ->
            LeadRow(lead, onOpen = { model.open(lead.id) }, onCall = { if (openDialler(context, lead.phone)) model.noteDialled(lead.id) })
        }
        if (shown.isEmpty() && model.leadsSync is Sync.Done) item {
            if (model.leads.isEmpty()) EmptyNote(tr("কোনো খোলা লিড নেই", "No open leads"), tr("আপনাকে দেওয়া খোলা লিডগুলো এখানে দেখাবে।", "Open leads assigned to you appear here."))
            else EmptyNote(tr("মিল পাওয়া যায়নি", "No match"), tr("বর্তমান ফিল্টার বা অনুসন্ধানে লিড নেই।", "No leads match this filter or search."))
        }
    }
}
