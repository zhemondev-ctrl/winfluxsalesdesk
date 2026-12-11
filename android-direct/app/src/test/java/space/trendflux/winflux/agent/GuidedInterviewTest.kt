package space.trendflux.winflux.agent

import org.junit.Assert.*
import org.junit.Test

class GuidedInterviewTest {
    @Test fun asksRelevantQuestionsOnly() {
        assertEquals(listOf("attempt"), interviewQuestions(CallResult.NO_ANSWER).map { it.id })
        assertTrue(interviewQuestions(CallResult.CONNECTED).any { it.id == "budget" })
        assertTrue(interviewQuestions(CallResult.CALLBACK).any { it.id == "callback" })
        assertFalse(interviewQuestions(CallResult.DO_NOT_CONTACT).any { it.id == "budget" })
    }
    @Test fun retainsOtherNotesAndReplacesInterview() {
        val q = interviewQuestions(CallResult.NO_ANSWER)
        val first = mergeInterview("Existing device evidence", q, listOf("First attempt"), false)!!
        val second = mergeInterview(first, q, listOf("Second attempt"), false)!!
        assertTrue(second.contains("Existing device evidence"))
        assertTrue(second.contains("Second attempt"))
        assertFalse(second.contains("First attempt"))
    }
    @Test fun refusesBlankOrOverflow() {
        val q = interviewQuestions(CallResult.NO_ANSWER)
        assertNull(mergeInterview("", q, listOf(""), false))
        assertNull(mergeInterview("x".repeat(SUMMARY_MAX), q, listOf("a"), false))
        assertEquals(q, interviewMissing(q, listOf("")))
    }
}
