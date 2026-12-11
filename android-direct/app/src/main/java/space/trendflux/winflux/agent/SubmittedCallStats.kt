package space.trendflux.winflux.agent

import java.time.Instant
import java.time.Duration

// Report notes are editable: these figures are agent-submitted evidence, not verified call records.
data class SubmittedCall(val leadId: String, val direction: String, val at: Instant, val seconds: Long)
data class SubmittedCallStats(val incoming: Int, val outgoing: Int, val missed: Int, val seconds: Long, val leads: Int) {
    val total get() = incoming + outgoing + missed
}

private val deviceNote = Regex("""^\[Agent-selected device log; not server verified\] (incoming|outgoing|missed) \| (\S+) \| ([0-9]{1,8})s$""")

fun submittedCallStats(contacts: List<Contact>, now: Instant): SubmittedCallStats {
    val cutoff = now.minus(Duration.ofDays(7))
    val calls = contacts.asSequence().filter { it.channel == "call" && it.leadId.isNotBlank() }
        .flatMap { contact ->
            contact.summary.lineSequence().mapNotNull { line ->
                val match = deviceNote.matchEntire(line.trim()) ?: return@mapNotNull null
                val (direction, rawAt, rawSeconds) = match.destructured
                val at = try { Instant.parse(rawAt) } catch (_: Exception) { return@mapNotNull null }
                val seconds = rawSeconds.toLongOrNull() ?: return@mapNotNull null
                if (at.isBefore(cutoff) || at.isAfter(now) || seconds !in 0L..604800L) return@mapNotNull null
                SubmittedCall(contact.leadId, direction, at, seconds)
            }
        }.distinct().toList()
    return SubmittedCallStats(
        calls.count { it.direction == "incoming" },
        calls.count { it.direction == "outgoing" },
        calls.count { it.direction == "missed" },
        calls.filter { it.direction != "missed" }.sumOf { it.seconds },
        calls.map { it.leadId }.distinct().size,
    )
}
