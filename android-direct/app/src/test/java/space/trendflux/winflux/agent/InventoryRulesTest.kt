package space.trendflux.winflux.agent

import org.junit.Assert.*
import org.junit.Test

class InventoryRulesTest {
    private fun draft() = InventoryEntry("  Test property  ", " Area ", PropertyKind.PLOT, "১০.২৫", "৯৯৯৯৯৯৯৯৯৯৯৯৯৯.৯৯")

    @Test fun propertyPayloadKeepsExactDecimalsAndUsesTheServerSchema() {
        val request = requireNotNull(draft().payload("org"))
        assertEquals("Test property", request.getString("p_title"))
        assertEquals("Area", request.getString("p_area"))
        assertEquals("plot", request.getString("p_kind"))
        assertEquals("org", request.getString("p_org"))
        assertEquals("10.25", request.getString("p_size_sqft"))
        assertEquals("99999999999999.99", request.getString("p_asking_bdt"))
        assertEquals(7, request.length())
    }

    @Test fun retryUsesOriginalIdAndANewDraftGetsAnotherId() {
        val entry = draft()
        val id = entry.payload("org")!!.getString("p_id")
        assertEquals(id, entry.copy().payload("org")!!.getString("p_id"))
        assertNotEquals(id, draft().payload("org")!!.getString("p_id"))
    }

    @Test fun invalidNumbersAreRejectedWithoutRoundingOrTruncation() {
        for (value in listOf("", " ", "0", "0.00", "-1", "0.001", "50,000", "5.01e5", "NaN", "1..2", "1.")) {
            assertNull(value, draft().copy(size = value).payload("org"))
            assertNull(value, draft().copy(price = value).payload("org"))
        }
        assertNull(draft().copy(size = "10000000000").payload("org"))
        assertNull(draft().copy(price = "100000000000000").payload("org"))
        assertNotNull(draft().copy(size = "9999999999.99", price = "0.01").payload("org"))
    }

    @Test fun propertyLabelsAreRequiredAndBounded() {
        for (value in listOf("", "\t ", "X".repeat(151))) {
            assertNull(draft().copy(title = value).payload("org"))
            assertNull(draft().copy(area = value).payload("org"))
        }
        assertNotNull(draft().copy(title = "X".repeat(150)).payload("org"))
    }

    @Test fun transitionsNeverSkipAssignmentOrPermitUnverifiedSales() {
        assertEquals(listOf("lost"), managerTransitions("new"))
        assertEquals(listOf("contacted", "lost"), managerTransitions("assigned"))
        assertEquals(listOf("qualified", "lost"), managerTransitions("contacted"))
        assertEquals(listOf("visit", "lost"), managerTransitions("qualified"))
        assertEquals(listOf("proposal", "lost"), managerTransitions("visit"))
        assertEquals(listOf("lost"), managerTransitions("proposal"))
        for (stage in listOf("closed", "lost", "unknown")) assertTrue(managerTransitions(stage).isEmpty())
    }
}
