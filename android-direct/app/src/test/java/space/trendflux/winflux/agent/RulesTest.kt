package space.trendflux.winflux.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class RulesTest {
    private val now = Instant.parse("2026-12-09T06:00:00Z")
    private val dhaka = ZoneId.of("Asia/Dhaka")
    private fun inHours(hours: Long) = now.plus(Duration.ofHours(hours))

    @Test fun `a result must be chosen`() {
        assertEquals(mapOf(ReportField.RESULT to ReportProblem.RESULT_REQUIRED), reportErrors(ReportDraft(), now))
    }

    @Test fun `an open lead is never saved without a next action and deadline`() {
        val errors = reportErrors(ReportDraft(result = CallResult.NO_ANSWER), now)
        assertEquals(ReportProblem.NEXT_ACTION_REQUIRED, errors[ReportField.NEXT_ACTION])
        assertEquals(ReportProblem.DEADLINE_REQUIRED, errors[ReportField.NEXT_DUE])
        val complete = ReportDraft(result = CallResult.NO_ANSWER, nextAction = NextStep.CALL_BACK, nextDueAt = inHours(4))
        assertTrue(reportErrors(complete, now).isEmpty())
    }

    @Test fun `connected needs a note about what was said`() {
        val draft = ReportDraft(result = CallResult.CONNECTED, nextAction = NextStep.SEND_DETAILS, nextDueAt = inHours(24))
        assertEquals(ReportProblem.NOTE_REQUIRED, reportErrors(draft, now)[ReportField.SUMMARY])
        assertTrue(reportErrors(draft.copy(summary = "Wants a 3-bed flat"), now).isEmpty())
        assertEquals(ReportProblem.NOTE_TOO_LONG, reportErrors(draft.copy(summary = "x".repeat(2001)), now)[ReportField.SUMMARY])
    }

    @Test fun `a callback needs the time the client asked for but no chosen action`() {
        val errors = reportErrors(ReportDraft(result = CallResult.CALLBACK), now)
        assertEquals(mapOf(ReportField.NEXT_DUE to ReportProblem.CALLBACK_TIME_REQUIRED), errors)
    }

    @Test fun `the deadline is in the future and within 14 days`() {
        val draft = ReportDraft(result = CallResult.NO_ANSWER, nextAction = NextStep.CALL_BACK)
        assertEquals(ReportProblem.DEADLINE_PAST, reportErrors(draft.copy(nextDueAt = now), now)[ReportField.NEXT_DUE])
        assertEquals(ReportProblem.DEADLINE_TOO_FAR, reportErrors(draft.copy(nextDueAt = inHours(14 * 24 + 1)), now)[ReportField.NEXT_DUE])
        assertTrue(reportErrors(draft.copy(nextDueAt = inHours(14 * 24)), now).isEmpty())
    }

    @Test fun `wrong number must be verified and closes the lead`() {
        val draft = ReportDraft(result = CallResult.WRONG_NUMBER)
        assertEquals(mapOf(ReportField.VERIFIED to ReportProblem.VERIFY_WRONG_NUMBER), reportErrors(draft, now))
        assertTrue(reportErrors(draft.copy(verified = true), now).isEmpty())
        assertTrue(closesLead(draft))
    }

    @Test fun `not interested needs a reason and other needs a note`() {
        val draft = ReportDraft(result = CallResult.NOT_INTERESTED)
        assertEquals(ReportProblem.REASON_REQUIRED, reportErrors(draft, now)[ReportField.REASON])
        assertTrue(reportErrors(draft.copy(reason = Reason.PRICE), now).isEmpty())
        assertEquals(ReportProblem.NOTE_REQUIRED, reportErrors(draft.copy(reason = Reason.OTHER), now)[ReportField.SUMMARY])
    }

    @Test fun `do not contact needs a note and no next action`() {
        val draft = ReportDraft(result = CallResult.DO_NOT_CONTACT)
        assertEquals(mapOf(ReportField.SUMMARY to ReportProblem.NOTE_REQUIRED), reportErrors(draft, now))
        assertTrue(reportErrors(draft.copy(summary = "Asked us to stop calling"), now).isEmpty())
    }

    @Test fun `phone off and wrong number only describe a phone call`() {
        assertFalse(CallResult.PHONE_OFF in resultsFor(Channel.MESSAGE))
        assertFalse(CallResult.WRONG_NUMBER in resultsFor(Channel.MEETING))
        assertEquals(7, resultsFor(Channel.CALL).size)
        val draft = ReportDraft(channel = Channel.MESSAGE, result = CallResult.PHONE_OFF, nextAction = NextStep.CALL_BACK, nextDueAt = inHours(4))
        assertEquals(ReportProblem.CALL_ONLY, reportErrors(draft, now)[ReportField.RESULT])
    }

    @Test fun `suggestions follow the result`() {
        assertEquals(NextStep.CALL_BACK to inHours(4), suggestAfter(CallResult.NO_ANSWER, false, now))
        assertEquals(NextStep.CALL_BACK to inHours(24), suggestAfter(CallResult.PHONE_OFF, false, now))
        assertEquals(NextStep.CALL_BACK to null, suggestAfter(CallResult.CALLBACK, false, now))
        assertEquals(NextStep.SEND_DETAILS to inHours(24), suggestAfter(CallResult.CONNECTED, true, now))
        assertEquals(NextStep.CALL_BACK to inHours(72), suggestAfter(CallResult.CONNECTED, false, now))
        assertEquals(null to null, suggestAfter(CallResult.DO_NOT_CONTACT, false, now))
    }

    @Test fun `a deadline more than 24 hours late is escalated`() {
        assertEquals(ActionStatus.NONE, actionStatus(null, now, dhaka))
        assertEquals(ActionStatus.OVERDUE, actionStatus(inHours(-24), now, dhaka))
        assertEquals(ActionStatus.ESCALATED, actionStatus(inHours(-25), now, dhaka))
        // 06:00 UTC is noon in Dhaka: eleven hours later is still today, thirteen is tomorrow.
        assertEquals(ActionStatus.TODAY, actionStatus(inHours(11), now, dhaka))
        assertEquals(ActionStatus.UPCOMING, actionStatus(inHours(13), now, dhaka))
    }

    @Test fun `most urgent lead comes first`() {
        val order = byUrgency(listOf(inHours(30), null, inHours(-1), inHours(-48), inHours(2)), now, dhaka) { it }
        assertEquals(listOf(inHours(-48), inHours(-1), inHours(2), null, inHours(30)), order)
    }

    @Test fun `ID and PIN shapes`() {
        assertTrue(loginIdOk(" Soniya1 "))
        assertFalse(loginIdOk("abc"))
        assertFalse(loginIdOk("has space"))
        assertTrue(pinStrongEnough("482913"))
        assertFalse(pinStrongEnough("111111"))
        assertFalse(pinStrongEnough("123456"))
        assertFalse(pinStrongEnough("48291"))
        assertNull(userIdOf("not-a-token"))
    }

    @Test fun `PIN keyboard accepts Bengali and ASCII digits without changing server format`() {
        assertEquals("482913", pinInput("৪৮২৯১৩"))
        assertEquals("482913", pinInput("4৮ 2৯-1৩"))
        assertEquals("123456", pinInput("123456789"))
        assertEquals("", pinInput("abc"))
        assertTrue(pinShapeOk(pinInput("৪৮২৯১৩")))
        assertFalse(pinStrongEnough(pinInput("১২৩৪৫৬")))
    }


    @Test fun `only meaningful unfinished report work needs retention`() {
        assertFalse(ReportDraft(stage = "qualified").hasReportWork())
        assertTrue(ReportDraft(summary = "Client requested details").hasReportWork())
        assertTrue(ReportDraft(result = CallResult.NO_ANSWER).hasReportWork())
        assertTrue(ReportDraft(channel = Channel.MEETING).hasReportWork())
    }

}
