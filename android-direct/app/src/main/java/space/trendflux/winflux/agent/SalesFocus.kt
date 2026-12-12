package space.trendflux.winflux.agent

import java.time.Instant
import java.time.ZoneId

enum class LeadFilter { ALL, DUE, NO_PLAN, UPCOMING, BLOCKED }

fun eligibleSalesLead(lead: Lead): Boolean = !lead.doNotContact && !isClosedStage(lead.stage)

fun filterLeads(leads: List<Lead>, filter: LeadFilter, now: Instant, zone: ZoneId): List<Lead> =
    byUrgency(leads, now, zone) { it.nextFollowUpAt }.filter { lead ->
        val status = actionStatus(lead.nextFollowUpAt, now, zone)
        when (filter) {
            LeadFilter.ALL -> true
            LeadFilter.BLOCKED -> lead.doNotContact
            LeadFilter.DUE -> eligibleSalesLead(lead) && status in setOf(ActionStatus.TODAY, ActionStatus.OVERDUE, ActionStatus.ESCALATED)
            LeadFilter.NO_PLAN -> eligibleSalesLead(lead) && status == ActionStatus.NONE
            LeadFilter.UPCOMING -> eligibleSalesLead(lead) && status == ActionStatus.UPCOMING
        }
    }

fun nextFocusLead(leads: List<Lead>, now: Instant, zone: ZoneId): Lead? =
    byUrgency(leads.filter(::eligibleSalesLead), now, zone) { it.nextFollowUpAt }
        .firstOrNull { actionStatus(it.nextFollowUpAt, now, zone) != ActionStatus.UPCOMING }
