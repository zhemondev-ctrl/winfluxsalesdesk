package space.trendflux.winflux.agent

import java.time.Duration
import java.time.Instant

/** A time-limited local review, not live call tracking or proof of connection. */
data class CallReviewWindow(val since: Instant, val until: Instant, val outgoingOnly: Boolean) {
    fun accepts(at: Instant, outgoing: Boolean): Boolean =
        !at.isBefore(since) && !at.isAfter(until) && (!outgoingOnly || outgoing)

    companion object {
        fun forRequest(now: Instant, attemptAt: Instant?): CallReviewWindow? {
            val cutoff = now.minus(Duration.ofDays(7))
            if (attemptAt == null) return CallReviewWindow(cutoff, now, false)
            if (attemptAt.isBefore(cutoff) || attemptAt.isAfter(now)) return null
            return CallReviewWindow(maxOf(cutoff, attemptAt.minusSeconds(3)), now, true)
        }
    }
}

/** Automatic foreground detection is limited to a recent CRM dial attempt. Manual review remains available. */
fun automaticReviewAllowed(now: Instant, attemptAt: Instant?): Boolean =
    attemptAt != null && !attemptAt.isAfter(now) && !attemptAt.isBefore(now.minus(Duration.ofMinutes(30)))
