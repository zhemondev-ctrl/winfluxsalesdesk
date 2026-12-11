package space.trendflux.winflux.agent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AutomaticCallReviewTest {
    private val now = Instant.parse("2026-12-11T10:00:00Z")
    @Test fun recentAttemptOnly() {
        assertTrue(automaticReviewAllowed(now, now.minusSeconds(1800)))
        assertFalse(automaticReviewAllowed(now, now.minusSeconds(1801)))
        assertFalse(automaticReviewAllowed(now, now.plusSeconds(1)))
        assertFalse(automaticReviewAllowed(now, null))
    }
}
