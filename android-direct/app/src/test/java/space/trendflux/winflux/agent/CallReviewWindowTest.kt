package space.trendflux.winflux.agent

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class CallReviewWindowTest {
    private val now = Instant.parse("2026-12-09T12:00:00Z")
    @Test fun attemptMatchesOnlyRecentOutgoingRecords() {
        val start = now.minusSeconds(60)
        val window = CallReviewWindow.forRequest(now, start)!!
        assertTrue(window.accepts(start, true))
        assertFalse(window.accepts(start, false))
        assertFalse(window.accepts(start.minusSeconds(4), true))
        assertFalse(window.accepts(now.plusSeconds(1), true))
    }
    @Test fun oldOrFutureAttemptDoesNotBroadenReview() {
        assertNull(CallReviewWindow.forRequest(now, now.minusSeconds(8 * 86400L)))
        assertNull(CallReviewWindow.forRequest(now, now.plusSeconds(1)))
    }
    @Test fun explicitHistoryReviewIsBounded() {
        val window = CallReviewWindow.forRequest(now, null)!!
        assertTrue(window.accepts(now, false))
        assertFalse(window.accepts(now.minusSeconds(8 * 86400L), true))
    }
}
