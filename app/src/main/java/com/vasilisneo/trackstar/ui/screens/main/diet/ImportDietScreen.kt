package com.vasilisneo.trackstar.ui.screens.main.diet

// A diet plan someone already has — a nutritionist's PDF, a photo of a printed sheet, a Word or
// text file — read by the AI into the week's meals: its own meals, foods and amounts, with calories
// and macros worked out where the plan doesn't give them. Shown before it's applied.
// iOS: ImportDietSheet.

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vasilisneo.trackstar.data.api.DietMeal
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.community.CommunityStore
import com.vasilisneo.trackstar.data.workout.AiRepository
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.Text as RawText

private const val MaxBytes = 10 * 1024 * 1024
private val WeekDays = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val FileTypes = arrayOf(
    "application/pdf", "image/*", "text/plain",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
)

private sealed interface Phase {
    data object Choose : Phase
    data object Reading : Phase
    data class Done(val week: Map<String, List<DietMeal>>) : Phase
}

@Composable
fun ImportDietScreen(onApply: (Map<String, List<DietMeal>>) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { AiRepository() }
    var phase by remember { mutableStateOf<Phase>(Phase.Choose) }
    var error by remember { mutableStateOf<String?>(null) }

    fun send(bytes: ByteArray?, filename: String, mime: String) {
        when {
            bytes == null -> { error = tr("Couldn't open the file."); return }
            bytes.size > MaxBytes -> { error = tr("The file is too large (10 MB at most)."); return }
        }
        error = null
        phase = Phase.Reading
        scope.launch {
            when (val r = repo.importDietPlan(bytes!!, filename, mime)) {
                is ApiResult.Success -> {
                    val week = weekFrom(r.data.days.orEmpty())
                    if (week.isEmpty()) { error = tr("Couldn't find any meals in this file. Try another file."); phase = Phase.Choose }
                    else phase = Phase.Done(week)
                }
                is ApiResult.Error -> { error = r.message; phase = Phase.Choose }
            }
        }
    }

    fun read(uri: Uri) {
        scope.launch {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: "application/octet-stream"
            val name = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: "plan"
            // A photo goes as JPEG (HEIC made JPEG), upright and shrunk; anything else as it is.
            if (mime.startsWith("image/")) {
                val jpeg = withContext(Dispatchers.IO) { runCatching { CommunityStore.jpeg(context, uri, 2400) }.getOrNull() }
                send(jpeg, "plan.jpg", "image/jpeg")
            } else {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                }
                send(bytes, name, mime)
            }
        }
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::read) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::read) }

    Dialog(onDismissRequest = { if (phase != Phase.Reading) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().trackstarBackground()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (phase != Phase.Reading) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onClose),
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Close, tr("Close"), tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                when (val p = phase) {
                    Phase.Choose -> ChooseView(error,
                        onFile = { pickFile.launch(FileTypes) },
                        onPhoto = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                    Phase.Reading -> ReadingView()
                    is Phase.Done -> ResultView(p.week, onApply = { onApply(p.week) }, onAnother = { phase = Phase.Choose })
                }
            }
        }
    }
}

@Composable
private fun ChooseView(error: String?, onFile: () -> Unit, onPhoto: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 12.dp)) {
            Box(Modifier.size(88.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.DocumentScanner, null, tint = TrackstarAccent, modifier = Modifier.size(42.dp))
            }
            Text("Import a diet", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Have a plan from a nutritionist or coach? Add the PDF, a photo of it, or a Word or text file, and the AI turns it into your week's meals, with calories and macros.",
                fontSize = 15.sp, color = Color.White.copy(alpha = 0.65f), textAlign = TextAlign.Center)
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OptionRow(Icons.Filled.Description, "Choose a file", "PDF, Word (.docx) or text", onFile)
            OptionRow(Icons.Filled.Photo, "Choose a photo", "A photo or screenshot of the plan", onPhoto)
        }
        if (error != null) {
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFFF453A).copy(alpha = 0.2f)).padding(14.dp)) {
                Icon(Icons.Filled.ErrorOutline, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                RawText(error, fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f))
            }
        }
        Text("Your meals, foods and amounts are kept as written. It counts as one of your monthly AI plans.",
            fontSize = 12.sp, color = Color.White.copy(alpha = 0.4f), textAlign = TextAlign.Center)
    }
}

@Composable
private fun OptionRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick).padding(14.dp)) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(TrackstarAccent.copy(alpha = 0.8f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(detail, fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
        }
        Icon(Icons.Filled.ChevronRight, null, tint = Color.White.copy(alpha = 0.35f))
    }
}

@Composable
private fun ReadingView() {
    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        CircularProgressIndicator(color = Color.White)
        Spacer(Modifier.height(24.dp))
        Text("Reading your plan…", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(8.dp))
        Text("This can take up to a minute for a full week.", fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f),
            textAlign = TextAlign.Center)
    }
}

@Composable
private fun ResultView(week: Map<String, List<DietMeal>>, onApply: () -> Unit, onAnother: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF34C759), modifier = Modifier.size(52.dp))
            Text("Plan imported", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Check the week below. Applying it replaces this week's meals.", fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.6f), textAlign = TextAlign.Center)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f))) {
            WeekDays.forEachIndexed { i, day ->
                val meals = week[day].orEmpty()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(day, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
                    if (meals.isEmpty()) Text("No meals", fontSize = 13.sp, color = Color.White.copy(alpha = 0.35f))
                    else RawText("${meals.sumOf { it.totalCalories }} kcal · ${meals.size} ${tr("meals")}", fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.5f))
                }
                if (i < WeekDays.lastIndex) HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            }
        }
        // The first day with meals, so the reading can be checked before applying.
        WeekDays.firstOrNull { week[it].orEmpty().isNotEmpty() }?.let { day ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(day, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f))
                week[day].orEmpty().forEach { meal ->
                    MealCard(meal = meal, canConsume = false, onToggle = {}, onEdit = {}, onDelete = {})
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TrackstarAccent).clickable(onClick = onApply)
                .padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                Text("Apply plan", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
            Text("Use another file", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAnother).padding(8.dp))
        }
    }
}
