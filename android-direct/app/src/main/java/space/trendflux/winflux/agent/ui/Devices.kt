package space.trendflux.winflux.agent.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

// Opens the phone's own dialler with the number filled in. The person presses call themselves;
// the app needs no phone permission and never learns whether a call happened.
fun openDialler(context: Context, phone: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))))
    true
} catch (_: ActivityNotFoundException) {
    false
}

// The phone's own speech-to-text screen, opened only by a tap. The words come back as text for
// the person to read and edit; nothing is recorded or sent by the app.
fun dictationIntent(bengali: Boolean, prompt: String): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (bengali) "bn-BD" else "en-US")
        .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)

fun dictatedText(data: Intent?): String? =
    data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

// Date, then time, with the phone's own pickers.
fun pickDateTime(context: Context, start: Instant, onPicked: (Instant) -> Unit) {
    val zone = ZoneId.systemDefault()
    val from = start.atZone(zone)
    DatePickerDialog(context, { _, year, month, day ->
        TimePickerDialog(context, { _, hour, minute ->
            onPicked(LocalDateTime.of(year, month + 1, day, hour, minute).atZone(zone).toInstant())
        }, from.hour, from.minute, false).show()
    }, from.year, from.monthValue - 1, from.dayOfMonth).apply {
        datePicker.minDate = System.currentTimeMillis() - 1000
        datePicker.maxDate = System.currentTimeMillis() + 14L * 24 * 3_600_000
    }.show()
}
