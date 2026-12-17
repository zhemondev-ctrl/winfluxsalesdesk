package space.trendflux.winflux.agent.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import space.trendflux.winflux.agent.*

@Composable
internal fun GuidancePanel(
    session: FreshSession, member: FreshMember, taskId: String, note: String,
    outcome: String, enabled: Boolean, onExpired: () -> Unit, applySummary: (String) -> Unit
) {
    val bengali = LocalBengali.current
    // An edited note, new task or session invalidates consent and cancels stale replies.
    key(session, member, taskId, note, outcome, bengali) {
        val scope = rememberCoroutineScope()
        var consent by remember { mutableStateOf(false) }
        var pending by remember { mutableStateOf(false) }
        var failure by remember { mutableStateOf<Int?>(null) }
        var draft by remember { mutableStateOf<GuidanceDraft?>(null) }
        var reviewed by remember { mutableStateOf(false) }

        fun generate(report: Boolean) {
            if (pending || !enabled || (report && !consent)) return
            pending = true
            failure = null
            draft = null
            reviewed = false
            scope.launch {
                try {
                    draft = withContext(Dispatchers.IO) {
                        GuidanceApi().request(
                            session, member, taskId, bengali,
                            if (report) note else null, if (report) outcome else null
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: FreshError) {
                    if (e.status == 401) onExpired() else failure = e.status
                } catch (_: Exception) {
                    failure = 0
                } finally {
                    pending = false
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("WinFlux AI · ঐচ্ছিক", "WinFlux AI · Optional"), style = MaterialTheme.typography.titleMedium)
            Text(tr("প্রস্তুতির জন্য শুধু কাজের ধরন ও বিক্রির ধাপ OpenAI-তে যাবে।",
                "Preparation sends only task type and sales stage to OpenAI."))
            OutlinedButton(enabled = enabled && !pending, onClick = { generate(false) }) {
                Text(tr("কলের প্রস্তুতি", "Prepare for call"))
            }
            if (note.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(consent, { consent = it }, enabled = enabled && !pending)
                    Text(tr("নাম, ফোন ও ব্যক্তিগত তথ্য সরিয়েছি। নোট ও ফলাফলও OpenAI-তে পাঠানোর অনুমতি আছে।",
                        "I removed names, phone numbers and private details. I am authorized to share the note and outcome with OpenAI too."))
                }
                OutlinedButton(enabled = enabled && !pending && consent, onClick = { generate(true) }) {
                    Text(tr("সারাংশ ও পরামর্শ নিন", "Draft summary and next step"))
                }
            }
            if (pending) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (failure != null) Text(when (failure) {
                400 -> tr("ব্যক্তিগত তথ্য সরিয়ে আবার চেষ্টা করুন।", "Remove identifying details and try again.")
                403 -> tr("এই কাজে AI ব্যবহারের অনুমতি নেই।", "AI is unavailable for this assignment.")
                429 -> tr("অনুরোধের সীমা শেষ। পরে চেষ্টা করুন।", "Request limit reached. Retry later.")
                else -> tr("AI পাওয়া যাচ্ছে না। আবার চেষ্টা করুন অথবা নিজে লিখুন।",
                    "AI unavailable. Try again or continue manually.")
            }, color = MaterialTheme.colorScheme.error)
            draft?.let { suggestion ->
                Text(tr("AI খসড়া যাচাই করুন। কিছু সংরক্ষণ বা নির্ধারণ করা হয়নি।",
                    "Check this AI draft. Nothing has been saved or scheduled."), style = MaterialTheme.typography.titleSmall)
                if (suggestion.summary.isBlank()) Text(suggestion.preparation)
                else {
                    Text(suggestion.summary)
                    Text(tr("প্রস্তাবিত পরবর্তী পদক্ষেপ", "Suggested next step"), style = MaterialTheme.typography.titleSmall)
                    Text(suggestion.followUp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(reviewed, { reviewed = it }, enabled = enabled)
                        Text(tr("মূল নোটের সঙ্গে সারাংশ মিলিয়েছি।", "I verified the summary against my note."))
                    }
                    Button(enabled = enabled && reviewed, onClick = { applySummary(suggestion.summary) }) {
                        Text(tr("নোটের বদলে যাচাইকৃত সারাংশ নিন", "Replace note with reviewed summary"))
                    }
                }
                TextButton(onClick = { draft = null }) { Text(tr("খসড়া বাদ দিন", "Discard draft")) }
            }
        }
    }
}
