package space.trendflux.winflux.agent.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.trendflux.winflux.agent.AppModel
import space.trendflux.winflux.agent.CallResult
import space.trendflux.winflux.agent.Channel
import space.trendflux.winflux.agent.NextStep
import space.trendflux.winflux.agent.Reason
import space.trendflux.winflux.agent.ReportField
import space.trendflux.winflux.agent.STAGES
import space.trendflux.winflux.agent.SaveState
import space.trendflux.winflux.agent.actionLabel
import space.trendflux.winflux.agent.channelLabel
import space.trendflux.winflux.agent.closesLead
import space.trendflux.winflux.agent.failureLabel
import space.trendflux.winflux.agent.problemLabel
import space.trendflux.winflux.agent.reasonLabel
import space.trendflux.winflux.agent.reportErrors
import space.trendflux.winflux.agent.resultLabel
import space.trendflux.winflux.agent.resultsFor
import space.trendflux.winflux.agent.stageLabel
import space.trendflux.winflux.agent.suggestAfter
import space.trendflux.winflux.agent.whenLabel
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(model: AppModel) {
    val bn = LocalBengali.current
    val context = LocalContext.current
    val lead = model.openLead ?: return
    val draft = model.draft
    val state = model.save
    val locked = state == SaveState.Sending || state is SaveState.Saved
    var tried by rememberSaveable { mutableStateOf(false) }
    var noSpeech by rememberSaveable { mutableStateOf(false) }
    val errors = reportErrors(draft, Instant.now())
    val closing = draft.result != null && closesLead(draft)
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        dictatedText(result.data)?.let { heard ->
            // The words land in the note for the agent to read and correct before saving.
            if (model.reporting && model.openLeadId == lead.id && model.save != SaveState.Sending && model.save !is SaveState.Saved) {
                model.draft = model.draft.copy(summary = (model.draft.summary.trimEnd() + " " + heard).trim().take(2100))
            }
        }
    }
    val speakPrompt = tr("কী কথা হয়েছে বলুন", "Say what was discussed")

    @Composable
    fun problem(field: ReportField) {
        if (tried) errors[field]?.let { Text(problemLabel(it, bn), color = Danger, style = MaterialTheme.typography.bodySmall) }
    }

    fun choose(result: CallResult, progressed: Boolean) {
        val (action, due) = suggestAfter(result, progressed, Instant.now())
        model.draft = model.draft.copy(result = result, progressed = progressed && result == CallResult.CONNECTED, nextAction = action, nextDueAt = due)
    }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(lead.name.ifBlank { lead.phone }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(tr("কী হলো, আর এরপর কী হবে।", "What happened, and what happens next."), color = Muted)
        Text(tr("ফিরে গেলে রিপোর্টের লেখা এই সেশনে থাকবে। ইন্টারভিউয়ের উত্তর আগে খসড়ায় যুক্ত করুন। লগ আউট বা অ্যাপ বন্ধ হলে অসম্পূর্ণ লেখা হারাতে পারে।", "Going back keeps your report draft in this session. Add interview answers to the draft first. Signing out or closing the app may lose unfinished work."), color = Muted, style = MaterialTheme.typography.bodySmall)
        if (model.dialledLeadId == lead.id) {
            Text(tr("ডায়ালার খোলা হয়েছে; সংযোগ ও কথোপকথনের ফল নিজে নিশ্চিত করুন।", "Dialler opened; confirm whether the call happened and its outcome yourself."), color = Muted, style = MaterialTheme.typography.bodySmall)
        }

        if (draft.channel == Channel.CALL && !locked && !lead.doNotContact) {
            BusinessCallLogPanel(lead.id, lead.phone, draft.summary, attemptAt = model.dialledAt.takeIf { model.dialledLeadId == lead.id }, autoDetect = model.autoCallDetection) { note ->
                model.draft = model.draft.copy(summary = note)
            }
        }

        Label(tr("কীভাবে যোগাযোগ করেছেন?", "How did you contact the client?"))
        Chips(Channel.entries, draft.channel, !locked, { channelLabel(it.wire, bn) }) { model.draft = draft.copy(channel = it) }

        Label(tr("কী হয়েছে?", "What happened?"))
        Chips(resultsFor(draft.channel), draft.result, !locked, { resultLabel(it.wire, bn) }) { choose(it, draft.progressed) }
        problem(ReportField.RESULT)
        if (draft.channel == Channel.CALL && draft.result != null && !locked) {
            GuidedInterviewPanel(model, lead, draft.result!!, locked)
        }

        if (draft.result == CallResult.CONNECTED) {
            Label(tr("বিক্রি কি এগিয়েছে?", "Did the sale move forward?"))
            Chips(listOf(true, false), draft.progressed, !locked, { if (it) tr("হ্যাঁ, এগিয়েছে", "Yes, it moved forward") else tr("না, এগোয়নি", "No progress") }) { choose(CallResult.CONNECTED, it) }
            Label(tr("এই যোগাযোগের পর ধাপ", "Stage after this contact"))
            Chips(STAGES.filter { it != "lost" }, draft.stage, !locked, { stageLabel(it, bn) }) { model.draft = draft.copy(stage = it) }
        }
        if (draft.result == CallResult.NOT_INTERESTED) {
            Label(tr("ক্লায়েন্ট কেন আগ্রহী নন?", "Why is the client not interested?"))
            Chips(Reason.entries, draft.reason, !locked, { reasonLabel(it.wire, bn) }) { model.draft = draft.copy(reason = it) }
            problem(ReportField.REASON)
        }
        if (draft.result == CallResult.WRONG_NUMBER) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = draft.verified, onCheckedChange = { model.draft = draft.copy(verified = it) }, enabled = !locked)
                Text(tr("কেউ ফোন ধরে বলেছেন এটি ভুল নম্বর", "Someone answered and said it is the wrong number"))
            }
            problem(ReportField.VERIFIED)
        }

        if (draft.result != null) {
            Label(tr("ভয়েস ট্রেস ও পর্যালোচনাযোগ্য নোট", "Voice trace & reviewed notes"))
            Text(tr("কল রেকর্ড নয়: কল শেষে নিজের নোট বলুন বা লিখুন। ফোনের speech service অডিও প্রক্রিয়া করতে পারে। সংরক্ষণের আগে লেখা যাচাই করুন।", "Not a call recording: dictate your own note after the call, or type it. Your device speech service may process audio. Review the text before saving."), color = Muted, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = draft.summary, onValueChange = { model.draft = draft.copy(summary = it.take(2100)) }, enabled = !locked,
                label = { Text(if (draft.result == CallResult.CONNECTED) tr("কী কথা হয়েছে?", "What was discussed?") else tr("নোট", "Note")) },
                modifier = Modifier.fillMaxWidth().testTag("report-note"), minLines = 3, shape = RoundedCornerShape(14.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { try { noSpeech = false; speech.launch(dictationIntent(bn, speakPrompt)) } catch (_: ActivityNotFoundException) { noSpeech = true } },
                    enabled = !locked, shape = RoundedCornerShape(12.dp),
                ) { Text(tr("🎤 বলে লিখুন", "🎤 Dictate"), color = Ink) }
                Text(tr("লেখা হলে পড়ে ঠিক করে নিন।", "Read and correct the text after."), color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 10.dp))
            }
            if (noSpeech) Text(tr("এই ফোনে কথা থেকে লেখা পাওয়া যায়নি। হাতে লিখুন।", "Speech-to-text is not available on this phone. Please type."), color = Danger, style = MaterialTheme.typography.bodySmall)
            problem(ReportField.SUMMARY)
        }

        if (closing) Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFFFEBC7), modifier = Modifier.fillMaxWidth()) {
            Text(
                when {
                    draft.result == CallResult.DO_NOT_CONTACT -> tr("এতে লিডটি বন্ধ হবে এবং ম্যানেজার আবার অনুমতি না দেওয়া পর্যন্ত সব যোগাযোগ বন্ধ থাকবে।", "This closes the lead and blocks all further contact until a manager allows it again.")
                    draft.result?.terminal == true -> tr("এতে লিডটি “হারানো” হিসেবে বন্ধ হবে। পরবর্তী কাজ লাগবে না।", "This closes the lead as lost. No next action is needed.")
                    else -> tr("সফল বা হারানো লিডের পরবর্তী কাজ লাগে না।", "A won or lost lead needs no next action.")
                },
                Modifier.padding(14.dp), color = Ink,
            )
        } else if (draft.result != null) {
            val callback = draft.result == CallResult.CALLBACK
            if (!callback) {
                Label(tr("এরপর কী করতে হবে?", "What must happen next?"))
                Chips(NextStep.entries, draft.nextAction, !locked, { actionLabel(it.wire, bn) }) { model.draft = draft.copy(nextAction = it) }
                problem(ReportField.NEXT_ACTION)
            }
            Label(if (callback) tr("ক্লায়েন্ট কখন কল করতে বলেছেন?", "When did the client ask you to call?") else tr("শেষ সময়", "Deadline"))
            Text(whenLabel(draft.nextDueAt, bn), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("report-due"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val now = Instant.now()
                val tomorrowTen = now.atZone(ZoneId.systemDefault()).toLocalDate().plusDays(1).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant()
                listOf(
                    tr("৪ ঘণ্টা পর", "In 4 hours") to now.plus(Duration.ofHours(4)),
                    tr("আগামীকাল ১০টা", "Tomorrow 10 AM") to tomorrowTen,
                    tr("৩ দিন পর", "In 3 days") to now.plus(Duration.ofDays(3)),
                    tr("৭ দিন পর", "In 7 days") to now.plus(Duration.ofDays(7)),
                ).forEach { (label, at) ->
                    OutlinedButton(onClick = { model.draft = draft.copy(nextDueAt = at) }, enabled = !locked, shape = RoundedCornerShape(12.dp)) { Text(label, color = Ink) }
                }
                OutlinedButton(onClick = { pickDateTime(context, draft.nextDueAt ?: now.plus(Duration.ofHours(1))) { model.draft = model.draft.copy(nextDueAt = it) } }, enabled = !locked, shape = RoundedCornerShape(12.dp)) {
                    Text(tr("তারিখ ও সময় বাছুন", "Pick date and time"), color = Ink)
                }
            }
            problem(ReportField.NEXT_DUE)
            Text(tr("১৪ দিনের মধ্যে। ২৪ ঘণ্টার বেশি দেরি হলে ম্যানেজারের কাছে যাবে।", "Within 14 days. More than 24 hours late, it goes to the manager."), color = Muted, style = MaterialTheme.typography.bodySmall)
        }

        when (state) {
            is SaveState.Saved -> Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFD3F4E4), modifier = Modifier.fillMaxWidth().testTag("report-saved")) {
                Text(
                    if (state.already) tr("এই রিপোর্ট আগেই সংরক্ষণ হয়েছে। দুইবার সংরক্ষণ হয়নি।", "This report was already saved. It was not saved twice.")
                    else tr("রিপোর্ট সার্ভারে সংরক্ষণ হয়েছে।", "The report was saved on the server."),
                    Modifier.padding(14.dp), color = Ink, fontWeight = FontWeight.SemiBold,
                )
            }
            is SaveState.Failed -> Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(tr("রিপোর্ট সংরক্ষণ হয়নি।", "The report was not saved."), color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.SemiBold)
                    Text(failureLabel(state.problem, state.code, bn), color = MaterialTheme.colorScheme.onErrorContainer)
                    Text(tr("আপনার লেখা এখানেই আছে। আবার চাপলে একই রিপোর্ট একবারই সংরক্ষণ হবে।", "What you wrote is still here. Sending again saves this same report only once."), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                }
            }
            else -> Unit
        }
        if (state is SaveState.Saved) Button(onClick = model::cancelReport, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) { Text(tr("লিডে ফিরে যান", "Back to the lead"), fontWeight = FontWeight.SemiBold) }
        else Button(
            onClick = { tried = true; if (errors.isEmpty()) model.sendReport() },
            enabled = state != SaveState.Sending, modifier = Modifier.fillMaxWidth().height(52.dp).testTag("report-save"), shape = RoundedCornerShape(14.dp),
        ) {
            Text(
                when (state) {
                    SaveState.Sending -> tr("সার্ভারে পাঠানো হচ্ছে…", "Sending to the server…")
                    is SaveState.Failed -> tr("আবার পাঠান", "Send again")
                    else -> tr("রিপোর্ট সংরক্ষণ করুন", "Save report")
                },
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(options: List<T>, selected: T?, enabled: Boolean, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected, onClick = { onPick(option) }, enabled = enabled, label = { Text(label(option)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Emerald, selectedLabelColor = Ink),
            )
        }
    }
}
