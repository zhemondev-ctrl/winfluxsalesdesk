package space.trendflux.winflux.agent.ui

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import space.trendflux.winflux.agent.AppModel
import space.trendflux.winflux.agent.automaticReviewAllowed
import java.time.Instant

@Composable
internal fun rememberCallReviewForeground(): Boolean {
    val owner = LocalContext.current as? LifecycleOwner
    var active by remember(owner) { mutableStateOf(owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { source, _ ->
            active = source.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    return active
}

// Bounded foreground retries for delayed Android provider writes; never a background observer.
internal suspend fun detectRecentBusinessCalls(context: Context, phone: String, attemptAt: Instant): List<BusinessCall> {
    repeat(3) { index ->
        if (!automaticReviewAllowed(Instant.now(), attemptAt)) return emptyList()
        if (!permitted(context)) throw SecurityException("Call log permission unavailable")
        val records = withContext(Dispatchers.IO) { readLeadCalls(context, phone, attemptAt) }
        if (records.isNotEmpty()) return records
        if (index < 2) delay(750)
    }
    return emptyList()
}

@Composable
fun CompanyCallDetectionSettings(model: AppModel) {
    val context = LocalContext.current
    val foreground = rememberCallReviewForeground()
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        model.changeAutoCallDetection(granted)
    }
    LaunchedEffect(foreground) {
        if (foreground && !permitted(context)) model.changeAutoCallDetection(false)
    }
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("কোম্পানি ফোন: কল শনাক্তকরণ", "Company phone: call detection"))
            Text(tr("সক্রিয় করলে এই সেশনে CRM থেকে ডায়াল করা বর্তমান লিডের সাম্প্রতিক কল লগ অ্যাপে ফেরার পর খোঁজা হবে। কোনো অডিও, সম্পূর্ণ ফোন ইতিহাস বা ব্যাকগ্রাউন্ড সংগ্রহ নয়। রিপোর্ট পাঠানোর আগে আপনি তথ্য বাছাই করবেন।", "When enabled for this session, the app checks recent matching call metadata for the current CRM-dialled lead when you return. No audio, full phone history, or background collection. You select evidence before submitting a report."), color = Muted)
            if (model.autoCallDetection) {
                OutlinedButton(onClick = { model.changeAutoCallDetection(false) }) { Text(tr("শনাক্তকরণ বন্ধ করুন", "Turn detection off")) }
            } else {
                Button(onClick = {
                    if (permitted(context)) { denied = false; model.changeAutoCallDetection(true) }
                    else permission.launch(Manifest.permission.READ_CALL_LOG)
                }) { Text(tr("শনাক্তকরণ চালু করুন", "Enable detection")) }
            }
            if (denied) Text(tr("Android অনুমতি দেয়নি। ম্যানুয়াল রিপোর্ট ব্যবহার করুন।", "Android denied call-log access. Use manual reports."), color = Muted)
        }
    }
}

@Composable
fun CompanyCallDetectionStatus(leadId: String, phone: String, attemptAt: Instant?) {
    val context = LocalContext.current
    val foreground = rememberCallReviewForeground()
    var count by remember(leadId, phone, attemptAt, foreground) { mutableStateOf<Int?>(null) }
    var unavailable by remember(leadId, phone, attemptAt, foreground) { mutableStateOf(false) }
    LaunchedEffect(leadId, phone, attemptAt, foreground) {
        if (!foreground || !automaticReviewAllowed(Instant.now(), attemptAt) || phone.isBlank()) return@LaunchedEffect
        if (!permitted(context)) { unavailable = true; return@LaunchedEffect }
        try {
            val records = detectRecentBusinessCalls(context, phone, requireNotNull(attemptAt))
            if (permitted(context)) count = records.size else unavailable = true
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { unavailable = true }
    }
    when {
        unavailable -> Text(tr("কল লগ পাওয়া যায়নি; ম্যানুয়াল রিপোর্ট দিন।", "Call log unavailable; use manual report."), color = Muted)
        count == 0 -> Text(tr("এখনও মিল পাওয়া যায়নি।", "No matching record yet."), color = Muted)
        count != null -> Text(tr("ডিভাইসে মিল পাওয়া গেছে। রিপোর্টে যাচাই করুন।", "Matching device record found. Review it in the report."), color = Muted)
    }
}
