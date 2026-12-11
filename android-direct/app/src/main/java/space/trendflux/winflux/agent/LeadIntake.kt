package space.trendflux.winflux.agent

import java.io.Reader

data class LeadImportRow(val name: String, val phone: String, val source: String)
data class LeadImportPreview(val rows: List<LeadImportRow>, val invalid: Int, val duplicates: Int)
data class AllocationPreview(val staff: String, val count: Int)

fun normalizedBusinessPhone(value: String): String? {
    val raw = value.trim().replace(Regex("[ ()-]"), "")
    val canonical = if (raw.startsWith("01") && raw.length == 11) "+88" + raw else raw
    return canonical.takeIf { it.matches(Regex("\\+[1-9][0-9]{7,14}")) }
}

/** Strict bounded CSV reader. Supports quoted fields, escaped quotes and CRLF. Never writes to CRM. */
fun previewLeadCsv(reader: Reader, existingPhones: Set<String> = emptySet()): LeadImportPreview {
    val data = StringBuilder()
    val buffer = CharArray(4096)
    while (true) {
        val n = reader.read(buffer)
        if (n < 0) break
        require(data.length + n <= 524288) { "File exceeds preview limit" }
        data.append(buffer, 0, n)
    }
    val input = data.toString().removePrefix("\uFEFF")
    val records = mutableListOf<List<String>>()
    var record = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var closed = false
    fun finishField() {
        require(record.size < 30) { "Too many columns" }
        record.add(field.toString().trim()); field.setLength(0); closed = false
    }
    fun finishRecord() {
        finishField()
        if (record.any { it.isNotBlank() }) {
            require(records.size < 1001) { "Too many rows" }
            records.add(record.toList())
        }
        record = mutableListOf()
    }
    var i = 0
    while (i < input.length) {
        val ch = input[i++]
        if (quoted) {
            if (ch == '"') {
                if (i < input.length && input[i] == '"') { field.append('"'); i++ }
                else { quoted = false; closed = true }
            } else field.append(ch)
        } else when (ch) {
            ',' -> finishField()
            '\n' -> finishRecord()
            '\r' -> { if (i < input.length && input[i] == '\n') i++; finishRecord() }
            '"' -> { require(!closed && field.isEmpty()) { "Invalid quote" }; quoted = true }
            else -> { require(!closed) { "Invalid field" }; field.append(ch) }
        }
        require(field.length <= 4096) { "Field too long" }
    }
    require(!quoted) { "Unclosed quote" }
    if (field.isNotEmpty() || record.isNotEmpty() || closed) finishRecord()
    require(records.isNotEmpty()) { "Missing header" }
    val header = records.first().map { it.lowercase(java.util.Locale.ROOT) }
    require(header.count { it == "name" } == 1 && header.count { it == "phone" } == 1) { "Expected name,phone header" }
    val nameIndex = header.indexOf("name"); val phoneIndex = header.indexOf("phone"); val sourceIndex = header.indexOf("source")
    val seen = existingPhones.mapNotNull(::normalizedBusinessPhone).toMutableSet()
    val rows = mutableListOf<LeadImportRow>()
    var invalid = 0; var duplicates = 0
    for (r in records.drop(1)) {
        val name = r.getOrNull(nameIndex).orEmpty()
        val phone = normalizedBusinessPhone(r.getOrNull(phoneIndex).orEmpty())
        val source = r.getOrNull(sourceIndex).orEmpty()
        if (r.size != header.size || name.isBlank() || name.length > 100 || name.any { it.isISOControl() } || phone == null || source.length > 100 || source.any { it.isISOControl() }) invalid++
        else if (!seen.add(phone)) duplicates++
        else rows.add(LeadImportRow(name, phone, source))
    }
    return LeadImportPreview(rows, invalid, duplicates)
}

/** Equal-share draft for explicitly supplied staff codes, not a live assignment. */
fun previewAllocation(count: Int, staffCodes: List<String>): List<AllocationPreview> {
    require(count in 0..1000)
    val staff = staffCodes.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    require(staff.size in 1..50 && staff.all { it.matches(Regex("[A-Za-z0-9_-]{1,32}")) })
    return staff.sorted().mapIndexed { i, code -> AllocationPreview(code, count / staff.size + if (i < count % staff.size) 1 else 0) }
}
