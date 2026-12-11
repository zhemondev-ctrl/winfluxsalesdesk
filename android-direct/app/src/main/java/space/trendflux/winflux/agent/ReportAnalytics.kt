package space.trendflux.winflux.agent

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class ReportOutcome { ALL, CONNECTED, OTHER }

data class ReportFilters(val days: Int = 7, val outcome: ReportOutcome = ReportOutcome.ALL, val query: String = "") {
    init { require(days in 1..7) }
}
data class ReportDay(val date: LocalDate, val count: Int, val connected: Int)

private fun reportDate(at: Instant, zone: ZoneId) = at.atZone(zone).toLocalDate()

// Input is the authenticated agent's already loaded report list. No device query or network.
fun filterReports(contacts: List<Contact>, filters: ReportFilters, now: Instant, zone: ZoneId): List<Contact> {
    val first = reportDate(now, zone).minusDays(filters.days.toLong() - 1)
    val query = filters.query.trim()
    return contacts.asSequence()
        .filter { contact ->
            val at = contact.at ?: return@filter false
            !at.isAfter(now) && !reportDate(at, zone).isBefore(first) &&
                when (filters.outcome) {
                    ReportOutcome.ALL -> true
                    ReportOutcome.CONNECTED -> contact.result == "connected"
                    ReportOutcome.OTHER -> contact.result != "connected"
                }
        }
        .filter { query.isBlank() || it.leadName.contains(query, ignoreCase = true) }
        .distinctBy { it.id }
        .sortedByDescending { it.at }
        .toList()
}

// Seven local calendar-day buckets including today; missing days are explicitly zero.
fun reportVolume(contacts: List<Contact>, now: Instant, zone: ZoneId): List<ReportDay> {
    val byDay = filterReports(contacts, ReportFilters(), now, zone)
        .groupBy { reportDate(requireNotNull(it.at), zone) }
    val today = reportDate(now, zone)
    return (6 downTo 0).map { offset ->
        val date = today.minusDays(offset.toLong())
        val reports = byDay[date].orEmpty()
        ReportDay(date, reports.size, reports.count { it.result == "connected" })
    }
}

// Aggregate-only export. No customer identifiers, phone numbers, free text or raw device history.
fun reportVolumeCsv(days: List<ReportDay>): String = buildString {
    append("date,reports,connected\r\n")
    days.sortedBy { it.date }.forEach { day ->
        append(day.date).append(',').append(day.count).append(',').append(day.connected).append("\r\n")
    }
}
