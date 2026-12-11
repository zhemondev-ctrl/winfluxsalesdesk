package space.trendflux.winflux.agent.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.trendflux.winflux.agent.*
import java.util.UUID

@Composable
fun PropertyWorkspace(inventory: List<PropertyDraft>, onChange: (List<PropertyDraft>) -> Unit) {
    val bn = LocalBengali.current
    var title by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var size by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(PropertyKind.APARTMENT) }
    var search by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("") }
    var matchKind by remember { mutableStateOf<PropertyKind?>(null) }
    var selected by remember { mutableStateOf<PropertyDraft?>(null) }
    var removing by remember { mutableStateOf<PropertyDraft?>(null) }
    val budgetValue = budget.toLongOrNull()
    val budgetInvalid = budget.isNotBlank() && (budgetValue == null || budgetValue <= 0)
    val matches = if (budgetInvalid) emptyList() else matchProperties(inventory, search, budgetValue, matchKind)
    val valid = propertyDraftValid(title, area, size.toLongOrNull(), price.toLongOrNull())
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(tr("রিয়েল এস্টেট ওয়ার্কস্পেস", "Real estate workspace"))
                    Text(tr("এই সেশনের খসড়া তালিকা। সার্ভারে সংরক্ষিত নয়; সেশন বন্ধ হলে হারাবে। ব্যক্তিগত তথ্য দেবেন না।", "Session-only draft catalog. Not synced to the server; cleared when the session ends. Do not enter personal information."), color = Muted)
                    Text(tr("খসড়া: ${inventory.size}", "Draft properties: ${inventory.size}"))
                }
            }
        }
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(tr("নতুন প্রপার্টি খসড়া", "New property draft"))
                    OutlinedTextField(title, { title = it.take(100) }, label = { Text(tr("প্রপার্টির নাম", "Property title")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(area, { area = it.take(100) }, label = { Text(tr("এলাকা", "Area")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PropertyKind.entries.forEach { option -> FilterChip(selected = kind == option, onClick = { kind = option }, label = { Text(if (bn) option.bengali else option.english) }) }
                    }
                    OutlinedTextField(size, { size = it.filter { ch -> ch in '0'..'9' }.take(9) }, label = { Text(tr("আয়তন (বর্গফুট)", "Size (sq ft)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(price, { price = it.filter { ch -> ch in '0'..'9' }.take(13) }, label = { Text(tr("চাওয়া মূল্য (BDT)", "Asking price (BDT)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(enabled = valid && inventory.size < 100, modifier = Modifier.fillMaxWidth(), onClick = {
                        val s = size.toLongOrNull()
                        val p = price.toLongOrNull()
                        if (s != null && p != null && propertyDraftValid(title, area, s, p) && inventory.size < 100) {
                            onChange(inventory + PropertyDraft(UUID.randomUUID().toString(), title.trim(), area.trim(), kind, s, p))
                            title = ""; area = ""; size = ""; price = ""
                        }
                    }) { Text(tr("খসড়া যোগ করুন", "Add draft")) }
                    if (inventory.size >= 100) Text(tr("খসড়ার সীমা পূর্ণ।", "Draft limit reached."), color = Muted)
                }
            }
        }
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(tr("চাহিদা অনুযায়ী খুঁজুন", "Match by requirements"))
                    OutlinedTextField(search, { search = it.take(100) }, label = { Text(tr("এলাকা অনুসন্ধান", "Search area")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(budget, { budget = it.filter { ch -> ch in '0'..'9' }.take(13) }, label = { Text(tr("সর্বোচ্চ বাজেট (BDT)", "Maximum budget (BDT)")) }, isError = budgetInvalid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = matchKind == null, onClick = { matchKind = null }, label = { Text(tr("সব", "All")) })
                        PropertyKind.entries.forEach { option -> FilterChip(selected = matchKind == option, onClick = { matchKind = option }, label = { Text(if (bn) option.bengali else option.english) }) }
                    }
                    Text(tr("মিল: ${matches.size}", "Matches: ${matches.size}"), color = Muted)
                }
            }
        }
        if (matches.isEmpty()) item { EmptyNote(tr("কোনো মিল নেই", "No matching properties"), tr("যাচাইকৃত তথ্য থেকে খসড়া যোগ করুন বা ফিল্টার পরিবর্তন করুন।", "Add a draft from verified facts or change the filters.")) }
        items(matches, key = { it.id }) { property ->
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(property.title, style = MaterialTheme.typography.titleMedium)
                    Text("${property.area} · ${if (bn) property.kind.bengali else property.kind.english}", color = Muted)
                    Text("${property.sizeSqft} sq ft · BDT ${property.askingBdt}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { selected = property }) { Text(tr("লিস্টিং খসড়া", "Listing draft")) }
                        TextButton(onClick = { removing = property }) { Text(tr("মুছুন", "Remove"), color = Danger) }
                    }
                }
            }
        }
    }
    selected?.let { property ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(tr("পর্যালোচনার জন্য খসড়া", "Draft for review")) }, text = { Text(listingDraft(property, bn)) }, confirmButton = { TextButton(onClick = { selected = null }) { Text(tr("বন্ধ করুন", "Close")) } })
    }
    removing?.let { property ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text(tr("খসড়া মুছবেন?", "Remove draft?")) }, text = { Text(property.title) }, confirmButton = { TextButton(onClick = { onChange(inventory.filterNot { it.id == property.id }); removing = null }) { Text(tr("মুছুন", "Remove")) } }, dismissButton = { TextButton(onClick = { removing = null }) { Text(tr("বাতিল", "Cancel")) } })
    }
}
