package space.trendflux.winflux.agent

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class SalesFocusTest {
    private val now = Instant.parse("2026-12-09T10:00:00Z")
    private val zone = ZoneId.of("Asia/Dhaka")
    private fun lead(id: String, due: Instant?, blocked: Boolean = false, stage: String = "new") =
        Lead(id, id, "", "", "", stage, due, "", null, blocked)

    @Test fun focusNeverRecommendsBlockedClosedOrFutureLeads() {
        val blocked = lead("blocked", now.minusSeconds(100000), true)
        val closed = lead("closed", now.minusSeconds(100000), stage = "won")
        val next = lead("next", now.plusSeconds(200000))
        val valid = lead("valid", now.minusSeconds(60))
        assertEquals(valid, nextFocusLead(listOf(blocked, closed, next, valid), now, zone))
        assertNull(nextFocusLead(listOf(blocked, closed, next), now, zone))
    }
    @Test fun filtersKeepBlockedSeparateAndDoNotDropFromAll() {
        val blocked = lead("blocked", null, true)
        val unplanned = lead("unplanned", null)
        val due = lead("due", now.minusSeconds(60))
        val all = listOf(blocked, unplanned, due)
        assertEquals(listOf(due), filterLeads(all, LeadFilter.DUE, now, zone))
        assertEquals(listOf(unplanned), filterLeads(all, LeadFilter.NO_PLAN, now, zone))
        assertEquals(listOf(blocked), filterLeads(all, LeadFilter.BLOCKED, now, zone))
        assertEquals(3, filterLeads(all, LeadFilter.ALL, now, zone).size)
    }
}
