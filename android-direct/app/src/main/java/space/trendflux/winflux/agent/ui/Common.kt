package space.trendflux.winflux.agent.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.trendflux.winflux.agent.ActionStatus
import space.trendflux.winflux.agent.Lead
import space.trendflux.winflux.agent.Problem
import space.trendflux.winflux.agent.Sync
import space.trendflux.winflux.agent.actionLabel
import space.trendflux.winflux.agent.actionStatus
import space.trendflux.winflux.agent.failureLabel
import space.trendflux.winflux.agent.stageLabel
import space.trendflux.winflux.agent.statusLabel
import space.trendflux.winflux.agent.timeLabel
import space.trendflux.winflux.agent.whenLabel
import java.time.Instant
import java.time.ZoneId

// Winstone corporate navy and gold; legacy color names retained for existing callers.
val Ink = Color(0xFF10243D)
val Cream = Color(0xFFF8F9FC)
val Emerald = Color(0xFFD4B780)
val Lime = Color(0xFFF5EBD8)
val Paper = Color(0xFFFFFFFF)
val Line = Color(0xFFE2E7EE)
val Muted = Color(0xFF526277)
val Danger = Color(0xFFB3261E)
val Amber = Color(0xFF805000)

val WinFluxColors = lightColorScheme(
    primary = Emerald, onPrimary = Ink,
    primaryContainer = Color(0xFFF5EBD8), onPrimaryContainer = Ink,
    secondary = Ink, onSecondary = Cream,
    secondaryContainer = Color(0xFFE8EDF4), onSecondaryContainer = Ink,
    tertiary = Lime, onTertiary = Ink,
    background = Cream, onBackground = Ink,
    surface = Paper, onSurface = Ink,
    surfaceVariant = Color(0xFFEFE9D8), onSurfaceVariant = Muted,
    outline = Color(0xFFB9B29C), outlineVariant = Line,
    error = Danger, onError = Color.White,
    errorContainer = Color(0xFFFBE4E1), onErrorContainer = Color(0xFF5C1410),
)

val LocalBengali = compositionLocalOf { true }

// Bengali first; the same sentence in English when the person chose English.
@Composable
fun tr(bengali: String, english: String): String = if (LocalBengali.current) bengali else english

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(18.dp),
        color = Paper,
        border = BorderStroke(1.dp, Line),
    ) { Box(Modifier.padding(16.dp)) { content() } }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
fun Pill(text: String, background: Color, foreground: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.background(background, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        color = foreground, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1,
    )
}

@Composable
fun StatusPill(status: ActionStatus) {
    val bn = LocalBengali.current
    val (background, foreground) = when (status) {
        ActionStatus.ESCALATED -> Danger to Color.White
        ActionStatus.OVERDUE -> Color(0xFFFBE4E1) to Danger
        ActionStatus.TODAY -> Color(0xFFF5EBD8) to Ink
        ActionStatus.NONE -> Color(0xFFFFEBC7) to Amber
        ActionStatus.UPCOMING -> Color(0xFFEFE9D8) to Muted
    }
    Pill(statusLabel(status, bn), background, foreground)
}

// Says plainly whether the list is loading, current (and as of when), or could not be fetched.
@Composable
fun SyncLine(sync: Sync, hasData: Boolean, onRetry: () -> Unit) {
    val bn = LocalBengali.current
    when (sync) {
        Sync.Idle -> Unit
        Sync.Loading -> Column(Modifier.fillMaxWidth()) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp), color = Emerald, trackColor = Line)
            Text(tr("সার্ভার থেকে আনা হচ্ছে…", "Loading from the server…"), Modifier.padding(top = 4.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        is Sync.Done -> Text(
            tr("হালনাগাদ: ${timeLabel(sync.at, bn)}", "Up to date as of ${timeLabel(sync.at, bn)}"),
            color = Muted, style = MaterialTheme.typography.bodySmall,
        )
        is Sync.Failed -> Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = Danger, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(failureLabel(sync.problem, sync.code, bn), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                    if (hasData && sync.problem == Problem.OFFLINE)
                        Text(tr("নিচের তালিকা আগের, এখনকার নাও হতে পারে।", "The list below is from earlier and may be out of date."), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = onRetry) { Text(tr("আবার চেষ্টা", "Retry"), color = Danger) }
            }
        }
    }
}

@Composable
fun EmptyNote(title: String, body: String) {
    Panel {
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(body, Modifier.padding(top = 4.dp), color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeadRow(lead: Lead, onOpen: () -> Unit, onCall: (() -> Unit)? = null) {
    val bn = LocalBengali.current
    val status = actionStatus(lead.nextFollowUpAt, Instant.now(), ZoneId.systemDefault())
    Panel(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFE8EDF4), modifier = Modifier.size(42.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(lead.name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.ifBlank { "L" }, fontWeight = FontWeight.Bold, color = Ink)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(lead.name.ifBlank { lead.phone }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    actionLabel(lead.nextAction, bn) + if (lead.nextFollowUpAt != null) " · " + whenLabel(lead.nextFollowUpAt, bn) else "",
                    Modifier.padding(top = 2.dp), color = Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusPill(status)
                    Pill(stageLabel(lead.stage, bn), Color(0xFFE8EDF4), Ink)
                    if (lead.doNotContact) Pill(tr("যোগাযোগ নিষেধ", "Do not contact"), Danger, Color.White)
                }
            }
            if (onCall != null && space.trendflux.winflux.agent.eligibleSalesLead(lead)) {
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onCall, shape = CircleShape, contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(48.dp), colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Ink),
                ) { Icon(Icons.Filled.Call, contentDescription = tr("${lead.name}-কে কল করুন", "Call ${lead.name}")) }
            }
        }
    }
}
