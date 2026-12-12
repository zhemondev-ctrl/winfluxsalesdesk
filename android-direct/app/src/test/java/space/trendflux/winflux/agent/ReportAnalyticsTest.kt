package space.trendflux.winflux.agent

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ReportAnalyticsTest {
    private val now = Instant.parse("2026-12-11T10:00:00Z")
    private val zone = ZoneId.of("Asia/Dhaka")
    private fun report(id: Long, at: String?, result: String = "connected", name: String = "Lead A") =
        Contact(id, "lead-$id", name, "call", result, "", false, "", at?.let(Instant::parse))

    @Test fun localCalendarBoundaryAndInvalidTimes() {
        val contacts = listOf(
            report(1, "2026-12-10T18:00:00Z"),
            report(2, "2026-12-10T17:59:59Z"),
            report(3, null),
            report(4, "2026-12-11T10:00:01Z")
        )
        assertEquals(listOf(1L), filterReports(contacts, ReportFilters(days = 1), now, zone).map { it.id })
    }

    @Test fun searchOutcomeAndDeduplication() {
        val contacts = listOf(
            report(1, "2026-12-11T09:00:00Z", name = "Lead A"),
            report(1, "2026-12-11T09:00:00Z", name = "Lead A"),
            report(2, "2026-12-11T08:00:00Z", "no_answer", "Lead B")
        )
        assertEquals(listOf(1L), filterReports(contacts, ReportFilters(outcome = ReportOutcome.CONNECTED, query = " lead a "), now, zone).map { it.id })
        assertEquals(listOf(2L), filterReports(contacts, ReportFilters(outcome = ReportOutcome.OTHER), now, zone).map { it.id })
    }

    @Test fun volumeZeroFillsAndCountsOnlyUniqueReports() {
        val call = report(1, "2026-12-11T09:00:00Z")
        val days = reportVolume(listOf(call, call), now, zone)
        assertEquals(7, days.size)
        assertEquals(1, days.sumOf { it.count })
        assertEquals(1, days.last().connected)
        assertEquals(0, days.first().count)
    }
    @Test fun exportContainsOnlyAggregateColumns() {
        val days = reportVolume(listOf(report(1, "2026-12-11T09:00:00Z")), now, zone)
        val csv = reportVolumeCsv(days)
        assertEquals("date,reports,connected", csv.lineSequence().first())
        assertEquals("2026-12-11,1,1", csv.lineSequence().filter { it.isNotEmpty() }.last())
        assertEquals(8, csv.lineSequence().count { it.isNotEmpty() })
    }
}
