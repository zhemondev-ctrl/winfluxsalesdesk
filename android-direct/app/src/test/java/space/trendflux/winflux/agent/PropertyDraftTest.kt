package space.trendflux.winflux.agent

import org.junit.Assert.*
import org.junit.Test

class PropertyDraftTest {
    private val a = PropertyDraft("a", "Apartment A", "Dhaka", PropertyKind.APARTMENT, 1200, 5000000)
    private val b = PropertyDraft("b", "Plot B", "Pabna", PropertyKind.PLOT, 2000, 3000000)
    @Test fun validationRejectsInvalidFacts() {
        assertFalse(propertyDraftValid(" ", "Dhaka", 1200, 100))
        assertFalse(propertyDraftValid("A", "Dhaka", 0, 100))
        assertFalse(propertyDraftValid("A", "Dhaka", 1200, null))
        assertTrue(propertyDraftValid("A", "Dhaka", 1200, 100))
    }
    @Test fun matchingUsesAreaBudgetAndType() {
        assertEquals(listOf(a), matchProperties(listOf(a,b), "dhaka", 5000000, PropertyKind.APARTMENT))
        assertEquals(emptyList<PropertyDraft>(), matchProperties(listOf(a,b), "dhaka", 4999999, null))
        assertEquals(listOf(b,a), matchProperties(listOf(a,b), "", null, null))
    }
    @Test fun draftLabelsAskingPriceAndVerification() {
        assertTrue(listingDraft(a, false).contains("Asking price: BDT 5000000"))
        assertTrue(listingDraft(a, false).contains("Verify"))
        assertTrue(listingDraft(a, true).contains("চাওয়া মূল্য"))
    }
}
