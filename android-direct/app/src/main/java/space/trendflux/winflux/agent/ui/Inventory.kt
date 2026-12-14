package space.trendflux.winflux.agent.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import space.trendflux.winflux.agent.*

class InventoryDraft {
    internal var entry by mutableStateOf(InventoryEntry())
    internal var expanded by mutableStateOf(false)
}

@Composable
fun InventoryForm(
    org: String,
    busy: Boolean,
    write: (String, JSONObject, () -> Unit) -> Unit,
    draft: InventoryDraft = remember(org) { InventoryDraft() },
) {
    if (!draft.expanded) {
        OutlinedButton(onClick = { draft.expanded = true }, enabled = !busy) {
            Text(tr("প্রপার্টি যোগ করুন", "Add property"))
        }
        return
    }
    val entry = draft.entry
    val payload = remember(entry, org) { entry.payload(org) }
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(tr("নতুন প্রপার্টি", "New property"))
            Text(tr("সংরক্ষণ করলে এজেন্টরা এটি দেখতে পাবেন।", "Agents can see this listing once saved."), color = Muted)
            OutlinedTextField(
                entry.title, { draft.entry = draft.entry.copy(title = it) },
                label = { Text(tr("প্রপার্টির নাম", "Property title")) },
                isError = entry.title.trim().length > 150, enabled = !busy,
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                entry.area, { draft.entry = draft.entry.copy(area = it) },
                label = { Text(tr("এলাকা", "Area")) },
                isError = entry.area.trim().length > 150, enabled = !busy,
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            if (entry.title.trim().length > 150 || entry.area.trim().length > 150) {
                Text(tr("নাম ও এলাকা প্রতিটি সর্বোচ্চ ১৫০ অক্ষর।", "Use up to 150 characters per field."), color = Danger)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PropertyKind.entries.forEach { kind ->
                    FilterChip(
                        selected = entry.kind == kind, enabled = !busy,
                        onClick = { draft.entry = draft.entry.copy(kind = kind) },
                        label = { Text(tr(kind.bengali, kind.english)) }
                    )
                }
            }
            val sizeError = entry.size.isNotEmpty() && entry.sizeValue == null
            val priceError = entry.price.isNotEmpty() && entry.priceValue == null
            OutlinedTextField(
                entry.size, { draft.entry = draft.entry.copy(size = it) },
                label = { Text(tr("আয়তন (বর্গফুট)", "Size (sq ft)")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = sizeError, enabled = !busy, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                entry.price, { draft.entry = draft.entry.copy(price = it) },
                label = { Text(tr("চাওয়া মূল্য (টাকা)", "Asking price (BDT)")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = priceError, enabled = !busy, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            if (sizeError || priceError) {
                Text(tr("শূন্যের বেশি সংখ্যা দিন। দশমিকের আগে আয়তনে ১০, মূল্যে ১৪ এবং পরে সর্বোচ্চ ২ অঙ্ক।",
                    "Enter a positive value with up to 10 digits for size or 14 for price, plus up to 2 decimals."),
                    color = Danger)
            }
            Button(enabled = !busy && payload != null, modifier = Modifier.fillMaxWidth(), onClick = {
                if (payload != null) write("wf_create_property", payload) {
                    draft.entry = InventoryEntry()
                    draft.expanded = false
                }
            }) { Text(tr("বিক্রয়ের জন্য সংরক্ষণ করুন", "Save as available")) }
            TextButton(enabled = !busy, onClick = {
                draft.entry = InventoryEntry()
                draft.expanded = false
            }) { Text(tr("খসড়া বাতিল করুন", "Discard draft")) }
        }
    }
}

@Composable
fun pipelineLabel(stage: String): String = when (stage) {
    "assigned" -> tr("দায়িত্ব দেওয়া হয়েছে", "Assigned")
    "visit" -> tr("পরিদর্শন", "Visit")
    "closed" -> tr("সমাপ্ত", "Closed")
    else -> stageLabel(stage, LocalBengali.current)
}

@Composable
fun AdvanceLead(
    org: String,
    lead: JSONObject,
    busy: Boolean,
    write: (String, JSONObject, () -> Unit) -> Unit,
) {
    val id = lead.optString("id")
    val version = lead.optLong("version", -1)
    val stage = lead.optString("stage")
    val choices = managerTransitions(stage)
    if (id.isBlank() || version < 0 || choices.isEmpty()) return
    var pending by remember(org, id, version, stage) { mutableStateOf<String?>(null) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { target ->
            val label = pipelineLabel(target)
            TextButton(enabled = !busy, onClick = { pending = target }) {
                if (target == "lost") Text(tr("হারানো হিসেবে চিহ্নিত করুন", "Mark lost"), color = Danger)
                else Text(tr("পরবর্তী ধাপ · $label", "Move to $label"))
            }
        }
    }
    val target = pending ?: return
    AlertDialog(
        onDismissRequest = { pending = null },
        title = { Text(tr("লিডের ধাপ পরিবর্তন করবেন?", "Change lead stage?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(lead.optString("name"))
                Text(pipelineLabel(stage) + " → " + pipelineLabel(target))
                if (target == "lost") Text(
                    tr("আগে বাকি কাজ শেষ করুন। এই পরিবর্তনের পর আর কাজ দেওয়া যাবে না।",
                        "Finish any open tasks first. You cannot assign more work to a lost lead."), color = Danger
                )
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                pending = null
                write("wf_advance_lead", JSONObject()
                    .put("p_org", org).put("p_lead", id)
                    .put("p_version", version).put("p_stage", target)) {}
            }) { Text(tr("নিশ্চিত করুন", "Confirm")) }
        },
        dismissButton = {
            TextButton(onClick = { pending = null }) { Text(tr("বাতিল", "Cancel")) }
        }
    )
}

@Composable
fun PipelineSummary(data: FreshData) {
    val counts = remember(data.leads) { data.leads.groupingBy { it.optString("stage") }.eachCount() }
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionTitle(tr("বিক্রয়ের ধাপ", "Sales pipeline"))
            if (counts.isEmpty()) Text(tr("এখনো কোনো লিড দেখা যাচ্ছে না।", "No visible leads yet."), color = Muted)
            else {
                Text(tr("দৃশ্যমান ${data.leads.size}টি লিড", "${data.leads.size} visible leads"), color = Muted)
                pipelineStages.forEach { stage ->
                    val count = counts[stage] ?: return@forEach
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(pipelineLabel(stage))
                        Text(count.toString(), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}
