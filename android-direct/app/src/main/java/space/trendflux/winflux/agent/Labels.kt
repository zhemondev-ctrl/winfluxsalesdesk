package space.trendflux.winflux.agent

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Words shown for the values the server stores. Bengali first, English beside it.
private fun pick(bn: Boolean, bengali: String, english: String) = if (bn) bengali else english

fun channelLabel(channel: String, bn: Boolean) = when (channel) {
    "call" -> pick(bn, "ফোন কল", "Phone call")
    "message" -> pick(bn, "মেসেজ", "Message")
    "meeting" -> pick(bn, "মিটিং", "Meeting")
    "site_visit" -> pick(bn, "সাইট ভিজিট", "Site visit")
    else -> channel
}

fun resultLabel(result: String, bn: Boolean) = when (result) {
    "connected" -> pick(bn, "কথা হয়েছে", "Connected")
    "no_answer" -> pick(bn, "ধরেননি", "No answer")
    "phone_off" -> pick(bn, "ফোন বন্ধ", "Phone off")
    "callback" -> pick(bn, "পরে কল করতে বলেছেন", "Callback")
    "not_interested" -> pick(bn, "আগ্রহী নন", "Not interested")
    "wrong_number" -> pick(bn, "ভুল নম্বর", "Wrong number")
    "do_not_contact" -> pick(bn, "যোগাযোগ নিষেধ", "Do not contact")
    else -> pick(bn, "যোগাযোগ", "Contact")
}

fun reasonLabel(reason: String, bn: Boolean) = when (reason) {
    "price" -> pick(bn, "দাম বা বাজেট", "Price or budget")
    "location" -> pick(bn, "লোকেশন", "Location")
    "size" -> pick(bn, "ফ্ল্যাটের আকার", "Flat size")
    "timing" -> pick(bn, "এখন কিনবেন না", "Not buying now")
    "bought_elsewhere" -> pick(bn, "অন্য জায়গায় কিনেছেন", "Bought elsewhere")
    "other" -> pick(bn, "অন্য কারণ", "Other reason")
    "unknown" -> pick(bn, "কারণ জানা যায়নি", "Reason not known")
    else -> reason
}

fun actionLabel(action: String, bn: Boolean) = when (action) {
    "call_back" -> pick(bn, "আবার কল করুন", "Call back")
    "send_details" -> pick(bn, "প্রজেক্টের তথ্য পাঠান", "Send project details")
    "site_visit" -> pick(bn, "সাইট ভিজিট ঠিক করুন", "Arrange site visit")
    "meeting" -> pick(bn, "মিটিং করুন", "Hold meeting")
    "send_offer" -> pick(bn, "মূল্য প্রস্তাব পাঠান", "Send price offer")
    "collect_booking" -> pick(bn, "বুকিং মানি সংগ্রহ করুন", "Collect booking money")
    "other" -> pick(bn, "অন্য ফলো-আপ", "Other follow-up")
    "" -> pick(bn, "পরবর্তী কাজ ঠিক করা নেই", "No next action set")
    else -> pick(bn, "ফলো-আপ", "Follow up")
}

fun stageLabel(stage: String, bn: Boolean) = when (stage) {
    "new" -> pick(bn, "নতুন", "New")
    "contacted" -> pick(bn, "যোগাযোগ হয়েছে", "Contacted")
    "qualified" -> pick(bn, "যোগ্য", "Qualified")
    "proposal" -> pick(bn, "প্রস্তাব", "Proposal")
    "won" -> pick(bn, "সফল", "Won")
    "lost" -> pick(bn, "হারানো", "Lost")
    else -> stage
}

fun statusLabel(status: ActionStatus, bn: Boolean) = when (status) {
    ActionStatus.ESCALATED -> pick(bn, "ম্যানেজারের কাছে গেছে", "Escalated to manager")
    ActionStatus.OVERDUE -> pick(bn, "সময় পার হয়েছে", "Overdue")
    ActionStatus.TODAY -> pick(bn, "আজ", "Today")
    ActionStatus.UPCOMING -> pick(bn, "সামনে", "Upcoming")
    ActionStatus.NONE -> pick(bn, "পরিকল্পনা নেই", "No plan")
}

fun problemLabel(problem: ReportProblem, bn: Boolean) = when (problem) {
    ReportProblem.RESULT_REQUIRED -> pick(bn, "কী হয়েছে তা বেছে নিন।", "Choose what happened.")
    ReportProblem.CALL_ONLY -> pick(bn, "“ফোন বন্ধ” ও “ভুল নম্বর” শুধু ফোন কলের জন্য।", "“Phone off” and “Wrong number” are only for phone calls.")
    ReportProblem.NOTE_REQUIRED -> pick(bn, "ছোট একটি নোট লিখুন। না লিখলে পরে কেউ জানবে না কী কথা হয়েছিল।", "Write a short note. Without it, nobody will know later what was said.")
    ReportProblem.NOTE_TOO_LONG -> pick(bn, "নোটটি বেশি বড় (সর্বোচ্চ ২০০০ অক্ষর)।", "The note is too long (2000 characters at most).")
    ReportProblem.REASON_REQUIRED -> pick(bn, "কারণ বেছে নিন, অথবা “কারণ জানা যায়নি”।", "Choose the reason, or “Reason not known”.")
    ReportProblem.VERIFY_WRONG_NUMBER -> pick(bn, "কেউ ফোন ধরে ভুল নম্বর বললে তবেই টিক দিন। না হলে “ফোন বন্ধ” বা “ধরেননি” বেছে নিন।", "Tick this only if someone answered and said it is the wrong number. Otherwise choose “Phone off” or “No answer”.")
    ReportProblem.NEXT_ACTION_REQUIRED -> pick(bn, "পরবর্তী কাজ বেছে নিন।", "Choose the next action.")
    ReportProblem.DEADLINE_REQUIRED -> pick(bn, "পরবর্তী কাজ কখন করতে হবে তা দিন।", "Choose when the next action must be done.")
    ReportProblem.CALLBACK_TIME_REQUIRED -> pick(bn, "ক্লায়েন্ট যে তারিখ ও সময় বলেছেন তা দিন।", "Enter the date and time the client asked for.")
    ReportProblem.DEADLINE_PAST -> pick(bn, "সময়টি ভবিষ্যতের হতে হবে।", "The time must be in the future.")
    ReportProblem.DEADLINE_TOO_FAR -> pick(bn, "সময়টি ১৪ দিনের মধ্যে হতে হবে।", "The time must be within 14 days.")
}

// What to tell the person when the server did not do what was asked.
fun failureLabel(problem: Problem, code: String, bn: Boolean): String = when (problem) {
    Problem.OFFLINE -> pick(bn, "ইন্টারনেট সংযোগ নেই। সংযোগ এলে আবার চেষ্টা করুন।", "No internet connection. Try again when you are back online.")
    Problem.SIGNED_OUT -> pick(bn, "আপনি সাইন আউট হয়ে গেছেন। আবার সাইন ইন করুন।", "You were signed out. Please sign in again.")
    Problem.SERVER -> pick(bn, "সার্ভারে সমস্যা হয়েছে। একটু পরে আবার চেষ্টা করুন।", "The server had a problem. Try again in a moment.")
    Problem.REFUSED -> when (code) {
        "invalid" -> pick(bn, "আইডি বা পিন সঠিক নয়।", "The ID or PIN is not correct.")
        "locked" -> pick(bn, "অনেকবার ভুল হয়েছে। এই আইডি ১৫ মিনিটের জন্য বন্ধ।", "Too many wrong tries. This ID is locked for 15 minutes.")
        "expired" -> pick(bn, "শুরুর পিন ২৪ ঘণ্টার মধ্যে বদলানো হয়নি, তাই আর কাজ করছে না। ম্যানেজারের কাছ থেকে নতুন পিন নিন।", "Your starting PIN was not changed within 24 hours, so it no longer works. Ask your manager for a new one.")
        "not_enabled" -> pick(bn, "আইডি ও পিন দিয়ে সাইন ইন এখনও চালু হয়নি।", "Signing in with an ID and PIN is not turned on yet.")
        "weak_pin" -> pick(bn, "আরও কঠিন, আগেরটির চেয়ে আলাদা ৬ সংখ্যার পিন দিন।", "Choose a 6-digit PIN that is harder to guess and different from the old one.")
        "no_login_id" -> pick(bn, "আপনার এখনও সাইন-ইন আইডি নেই। ম্যানেজারকে বলুন।", "You don't have a sign-in ID yet. Ask your manager.")
        "session_ended" -> pick(bn, "আপনার পিন রিসেট হয়েছে। নতুন পিন দিয়ে সাইন ইন করুন।", "Your PIN was reset. Sign in with the new PIN from your manager.")
        "do_not_contact" -> pick(bn, "এই ক্লায়েন্টের সাথে যোগাযোগ নিষেধ। শুধু ম্যানেজার এটি তুলতে পারেন।", "This client must not be contacted. Only a manager can lift that.")
        "lead_not_found" -> pick(bn, "লিডটি নেই, অথবা আপনাকে দেওয়া হয়নি।", "This lead doesn't exist or isn't assigned to you.")
        "not_a_member" -> pick(bn, "আপনি কোনো ওয়ার্কস্পেসের সদস্য নন।", "You don't have access to a workspace.")
        "next_action_required" -> pick(bn, "পরবর্তী কাজ ও সময় দিন (১৪ দিনের মধ্যে)।", "Give the next action and a time within 14 days.")
        "summary_required" -> pick(bn, "কী কথা হয়েছে তা লিখুন।", "Write what was discussed.")
        "reason_required" -> pick(bn, "কারণ বেছে নিন।", "Choose the reason.")
        "wrong_number_unverified" -> pick(bn, "ভুল নম্বর নিশ্চিত করে টিক দিন।", "Confirm that it is a wrong number.")
        "reopen_manager_only", "lead_closed" -> pick(bn, "বন্ধ লিড শুধু ম্যানেজার আবার খুলতে পারেন।", "Only a manager can reopen a closed lead.")
        "busy" -> pick(bn, "AI এখন ব্যস্ত। একটু পরে আবার চেষ্টা করুন।", "The AI is busy right now. Try again in a moment.")
        "not_found" -> pick(bn, "লিডটি নেই, অথবা আপনাকে দেওয়া হয়নি।", "This lead doesn't exist or isn't assigned to you.")
        else -> pick(bn, "কাজটি হয়নি। আবার চেষ্টা করুন।", "That didn't work. Please try again.")
    }
}

fun whenLabel(at: Instant?, bn: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
    if (at == null) return pick(bn, "সময় দেওয়া নেই", "No time set")
    val locale = if (bn) Locale("bn", "BD") else Locale.ENGLISH
    val today = Instant.now().atZone(zone).toLocalDate()
    val day = at.atZone(zone).toLocalDate()
    val time = DateTimeFormatter.ofPattern("h:mm a", locale).format(at.atZone(zone))
    return when (day) {
        today -> pick(bn, "আজ $time", "Today $time")
        today.plusDays(1) -> pick(bn, "আগামীকাল $time", "Tomorrow $time")
        today.minusDays(1) -> pick(bn, "গতকাল $time", "Yesterday $time")
        else -> DateTimeFormatter.ofPattern("d MMM, h:mm a", locale).format(at.atZone(zone))
    }
}

fun timeLabel(at: Instant, bn: Boolean): String =
    DateTimeFormatter.ofPattern("h:mm a", if (bn) Locale("bn", "BD") else Locale.ENGLISH).format(at.atZone(ZoneId.systemDefault()))

fun numberLabel(value: Int, bn: Boolean): String =
    if (!bn) value.toString() else value.toString().map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("")
