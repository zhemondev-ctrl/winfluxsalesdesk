package space.trendflux.winflux.agent

data class InterviewQuestion(val id: String, val bn: String, val en: String)
private val discussion = InterviewQuestion("discussion", "কী আলোচনা হয়েছে?", "What was discussed?")
private val requirement = InterviewQuestion("requirement", "কী ধরনের ফ্ল্যাট বা লোকেশন চান?", "What property type or location do they want?")
private val budget = InterviewQuestion("budget", "বাজেট ও কেনার সময়সীমা জানা গেছে?", "Was the budget or buying timeline established?")
private val objection = InterviewQuestion("objection", "কোনো আপত্তি বা প্রশ্ন ছিল?", "Any objection or question?")
private val opening = InterviewQuestion("opening", "কথা কীভাবে শুরু করেছিলেন?", "How did you open the conversation?")
private val closing = InterviewQuestion("closing", "কথা কীভাবে শেষ করেছেন? কী ঠিক হয়েছে?", "How did you close? What was agreed?")
private val callback = InterviewQuestion("callback", "কেন ও কখন আবার কল করতে বলেছেন?", "Why and when did they request a callback?")
private val attempt = InterviewQuestion("attempt", "কলের চেষ্টা সম্পর্কে কী জানা গেছে?", "What happened on the call attempt?")
private val reason = InterviewQuestion("reason", "গ্রাহক কী কারণ বলেছেন?", "What reason did the client give?")

fun interviewQuestions(result: CallResult): List<InterviewQuestion> = when (result) {
    CallResult.CONNECTED -> listOf(opening, discussion, requirement, budget, objection, closing)
    CallResult.CALLBACK -> listOf(opening, discussion, callback, closing)
    CallResult.NOT_INTERESTED -> listOf(reason, closing)
    CallResult.DO_NOT_CONTACT, CallResult.WRONG_NUMBER -> listOf(discussion, closing)
    CallResult.NO_ANSWER, CallResult.PHONE_OFF -> listOf(attempt)
}

private const val START = "[Guided interview / agent report]"
private const val END = "[End guided interview]"

// Preserve other notes and device evidence; never silently truncate, duplicate, or manufacture answers.
fun mergeInterview(existing: String, questions: List<InterviewQuestion>, answers: List<String>, bn: Boolean): String? {
    val clean = answers.map { it.trim() }
    if (questions.size != clean.size || clean.none { it.isNotBlank() }) return null
    if (clean.any { it.contains(START) || it.contains(END) }) return null
    val block = questions.zip(clean).filter { it.second.isNotBlank() }.joinToString("\n") { (q, answer) ->
        (if (bn) q.bn else q.en) + " " + answer
    }
    val begin = existing.indexOf(START)
    val end = if (begin >= 0) existing.indexOf(END, begin + START.length) else -1
    val original = if (begin >= 0 && end >= 0) existing.removeRange(begin, end + END.length).trim() else existing.trim()
    val combined = listOf(original, "$START\n$block\n$END").filter { it.isNotBlank() }.joinToString("\n\n")
    return combined.takeIf { it.length <= SUMMARY_MAX }
}

fun interviewMissing(questions: List<InterviewQuestion>, answers: List<String>): List<InterviewQuestion> =
    questions.filterIndexed { index, _ -> answers.getOrNull(index).isNullOrBlank() }
