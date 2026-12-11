package space.trendflux.winflux.agent

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class SubmittedCallStatsTest {
    private val now = Instant.parse("2026-12-09T12:00:00Z")
    private fun note(direction: String = "outgoing", at: String = "2026-12-09T10:00:00Z", seconds: String = "60") =
        "[Agent-selected device log; not server verified] $direction | $at | ${seconds}s"
    private fun contact(id: Long, text: String, lead: String = "lead-a", channel: String = "call") =
        Contact(id, lead, "", channel, "connected", "", false, text, now)

    @Test fun countsDistinctSubmittedRecords() {
        val stats = submittedCallStats(listOf(
            contact(1, note() + "\n" + note("missed", seconds = "0")),
            contact(2, note()),
            contact(3, note("incoming", seconds = "15"), lead = "lead-b"),
        ), now)
        assertEquals(3, stats.total)
        assertEquals(1, stats.outgoing)
        assertEquals(1, stats.incoming)
        assertEquals(1, stats.missed)
        assertEquals(75L, stats.seconds)
        assertEquals(2, stats.leads)
    }
    @Test fun ignoresInvalidAndUnrelatedNotes() {
        val stats = submittedCallStats(listOf(
            contact(1, note(at = "2026-11-01T10:00:00Z")),
            contact(2, note(at = "2026-12-10T10:00:00Z")),
            contact(3, note(seconds = "-1")),
            contact(4, note(seconds = "99999999")),
            contact(5, note(), channel = "message"),
            contact(6, "ordinary note"),
            contact(7, note(at = "bad")),
        ), now)
        assertEquals(0, stats.total)
        assertEquals(0L, stats.seconds)
    }
}
