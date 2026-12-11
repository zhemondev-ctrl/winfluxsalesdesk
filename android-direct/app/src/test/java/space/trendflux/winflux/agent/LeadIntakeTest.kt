package space.trendflux.winflux.agent

import org.junit.Assert.*
import org.junit.Test

class LeadIntakeTest {
    @Test fun validatesAndDeduplicates() {
        val p = previewLeadCsv("name,phone,source\r\n\"Example, A\",01712345678,web\r\nB,+8801712345678,web\nBad,123,web".reader())
        assertEquals(1, p.rows.size)
        assertEquals("Example, A", p.rows[0].name)
        assertEquals("+8801712345678", p.rows[0].phone)
        assertEquals(1, p.duplicates)
        assertEquals(1, p.invalid)
    }
    @Test fun comparesVisibleLeads() {
        val p = previewLeadCsv("name,phone\nA,01712345678".reader(), setOf("+8801712345678"))
        assertEquals(1, p.duplicates)
        assertTrue(p.rows.isEmpty())
    }
    @Test(expected=IllegalArgumentException::class) fun rejectsMalformed() {
        previewLeadCsv("name,phone\n\"unterminated,123".reader())
    }
    @Test(expected=IllegalArgumentException::class) fun rejectsTooLarge() {
        previewLeadCsv("x".repeat(524289).reader())
    }
    @Test fun equalDraftIsDeterministic() {
        assertEquals(listOf(AllocationPreview("A", 3), AllocationPreview("B", 2)), previewAllocation(5, listOf("B","A","A")))
    }
}
