package space.trendflux.winflux.agent.ui

import android.content.ActivityNotFoundException
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.trendflux.winflux.agent.*

@Composable
fun GuidedInterviewPanel(model: AppModel, lead: Lead, result: CallResult, locked: Boolean) {
    val bn = LocalBengali.current
    val questions = interviewQuestions(result)
    var answers by rememberSaveable(lead.id, result.name) { mutableStateOf<List<String>>(List(questions.size) { "" }) }
    var step by rememberSaveable(lead.id, result.name) { mutableIntStateOf(0) }
    var voiceStep by remember(lead.id, result.name) { mutableIntStateOf(-1) }
    var status by remember(lead.id, result.name) { mutableStateOf("") }
    var review by remember(lead.id, result.name) { mutableStateOf<BriefState>(BriefState.None) }
    var reviewedNote by remember(lead.id, result.name) { mutableStateOf("") }
    val index = step.coerceIn(0, questions.lastIndex)
    val q = questions[index]
    val question = if (bn) q.bn else q.en
    val context = LocalContext.current.applicationContext
    var speaker by remember { mutableStateOf<TextToSpeech?>(null) }
    var speakerReady by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        var disposed = false
        val main = Handler(Looper.getMainLooper())
        val engine = TextToSpeech(context) { code ->
            main.post { if (!disposed) speakerReady = code == TextToSpeech.SUCCESS }
        }
        speaker = engine
        onDispose {
            disposed = true
            speakerReady = false
            engine.stop()
            engine.shutdown()
            speaker = null
        }
    }
    LaunchedEffect(question, locked) { speaker?.stop() }
    val readError = tr("এই ভাষায় প্রশ্ন শোনার সুবিধা নেই। প্রশ্নটি পড়ে উত্তর দিন।", "Question playback is unavailable in this language. Read the question instead.")
    val voiceError = tr("ভয়েস সুবিধা নেই। লিখে উত্তর দিন।", "Voice input unavailable. Type your answer.")
    val merged = mergeInterview(model.draft.summary, questions, answers, bn)
    val applied = merged != null && merged == model.draft.summary
    val canReview = !result.terminal && !lead.doNotContact && !isClosedStage(model.draft.stage)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { response ->
        val target = voiceStep
        voiceStep = -1
        if (!locked && target in answers.indices) dictatedText(response.data)?.let { text ->
            answers = ArrayList(answers).apply { this[target] = text.take(220) }
            status = ""
        }
    }
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("কল-পরবর্তী গাইডেড ইন্টারভিউ", "Guided after-call interview"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(tr("একটি করে উত্তর দিন। না জানলে ফাঁকা রাখুন। এটি আপনার নিজের বর্ণনা, কল রেকর্ডিং নয়।", "Answer one question at a time. Leave unknown answers blank. This is your account, not a call recording."), color = Muted)
            Text("${index + 1} / ${questions.size}", color = Muted)
            Text(question, fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = {
                val engine = speaker
                val locale = if (bn) Locale.forLanguageTag("bn-BD") else Locale.US
                val voice = engine?.voices?.firstOrNull { it.locale.language == locale.language && !it.isNetworkConnectionRequired }
                if (engine == null || voice == null || engine.setVoice(voice) != TextToSpeech.SUCCESS ||
                    engine.speak(question, TextToSpeech.QUEUE_FLUSH, null, "interview-question") != TextToSpeech.SUCCESS) {
                    status = readError
                } else status = ""
            }, enabled = speakerReady && !locked && voiceStep == -1) { Text(tr("প্রশ্ন শুনুন", "Hear question")) }
            if (!speakerReady) Text(tr("প্রশ্ন পড়ে উত্তর দিতে পারবেন।", "You can still read and answer the question."), color = Muted, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = answers[index],
                onValueChange = { value -> answers = ArrayList(answers).apply { this[index] = value.take(220) }; status = "" },
                enabled = !locked, modifier = Modifier.fillMaxWidth(),
                label = { Text(tr("উত্তর", "Answer")) }, minLines = 2,
            )
            OutlinedButton(onClick = {
                speaker?.stop()
                voiceStep = index
                try { launcher.launch(dictationIntent(bn, question)) }
                catch (_: ActivityNotFoundException) { voiceStep = -1; status = voiceError }
            }, enabled = !locked && voiceStep == -1) { Text(tr("বলে উত্তর দিন", "Speak answer")) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { step = index - 1 }, enabled = index > 0 && !locked) { Text(tr("আগের প্রশ্ন", "Previous")) }
                OutlinedButton(onClick = { step = index + 1 }, enabled = index < questions.lastIndex && !locked) { Text(tr("পরের প্রশ্ন", "Next")) }
            }
            val missing = interviewMissing(questions, answers)
            if (missing.isNotEmpty()) Text(tr("অনুত্তরিত: ${missing.size}", "Unanswered: ${missing.size}"), color = Muted)
            val savedLabel = tr("উত্তর রিপোর্টে যুক্ত হয়েছে। নিচে যাচাই করুন।", "Answers added to the draft. Review below.")
            val limitLabel = tr("উত্তর দিন বা নোটের দৈর্ঘ্য কমান।", "Enter an answer or shorten the report note.")
            Button(onClick = {
                if (merged != null) {
                    model.draft = model.draft.copy(summary = merged)
                    status = savedLabel
                } else status = limitLabel
            }, enabled = !locked && !applied, modifier = Modifier.fillMaxWidth()) { Text(tr("রিপোর্ট খসড়া তৈরি করুন", "Build report draft")) }
            if (status.isNotBlank()) Text(status, color = Muted)
            if (canReview && applied && !locked) {
                Text(tr("AI পরামর্শের জন্য এই খসড়া ও প্রাসঙ্গিক CRM ইতিহাস সার্ভারে বিশ্লেষণ করা হবে। ব্যক্তিগত তথ্য বা অপ্রয়োজনীয় নম্বর লিখবেন না।", "AI coaching uses this draft and relevant CRM history on the server. Do not include unnecessary personal details or numbers."), color = Muted, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = {
                    val note = model.draft.summary
                    reviewedNote = note
                    review = BriefState.Loading
                    model.reviewInterview(note, result) { reply ->
                        review = when (reply) {
                            is Reply.Ok -> BriefState.Ready(reply.value)
                            is Reply.Fail -> BriefState.Failed(reply.problem, reply.code)
                        }
                    }
                }, enabled = review != BriefState.Loading, modifier = Modifier.fillMaxWidth()) { Text(tr("AI কোচিং নিন", "Get AI coaching")) }
            }
            if (canReview && applied && reviewedNote == model.draft.summary) when (val state = review) {
                BriefState.None -> Unit
                BriefState.Loading -> Text(tr("বিশ্লেষণ হচ্ছে…", "Analysing…"))
                is BriefState.Failed -> Text(tr("AI এখন পাওয়া যাচ্ছে না। খসড়া যাচাই করে রিপোর্ট দিতে পারবেন।", "AI unavailable. You can review and submit the draft."), color = Danger)
                is BriefState.Ready -> {
                    Text(tr("সারাংশ — আপনার বর্ণনা অনুযায়ী", "Summary — based on your account"), fontWeight = FontWeight.Bold)
                    state.brief.known.forEach { Text("• $it") }
                    Text(tr("যা জানা বাকি", "What is still missing"), fontWeight = FontWeight.Bold)
                    state.brief.missing.forEach { Text("• $it") }
                    Text(tr("পরের কথোপকথনের গাইড", "Next conversation guide"), fontWeight = FontWeight.Bold)
                    Text(state.brief.script)
                    Text(state.brief.expectedAction)
                    Text(tr("AI পরামর্শ; বাস্তব কলের স্বাধীন যাচাই নয়। নিজে সিদ্ধান্ত নিন।", "AI suggestions, not independent verification of the call. Use your judgment."), color = Muted)
                }
            }
        }
    }
}
