package com.vasilisneo.trackstar.ui.screens.main.diet

// The day's meals as a list to drag into order (a snack between breakfast and lunch, a
// post-workout meal before dinner). Each drop is saved. iOS: ArrangeMealsSheet.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vasilisneo.trackstar.data.api.DietMeal
import com.vasilisneo.trackstar.ui.components.DragReorderState
import com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet
import com.vasilisneo.trackstar.ui.components.dragHandle
import com.vasilisneo.trackstar.ui.components.dragReorderItem
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import androidx.compose.material3.Text as RawText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArrangeMealsSheet(meals: List<DietMeal>, onReorder: (List<DietMeal>) -> Unit, onDismiss: () -> Unit) {
    val listState = rememberLazyListState()
    val drag = remember { DragReorderState(meals) { it.id } }
    LaunchedEffect(meals) { drag.syncOrder(meals) }
    TrackstarBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF12121C)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text("Arrange meals", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                Text("Done", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onDismiss).padding(8.dp))
            }
            Text("Hold the handle and drag to put your meals in the order you eat them.", fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 12.dp))
            LazyColumn(state = listState, contentPadding = PaddingValues(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 520.dp)) {
                items(drag.order, key = { it.id }) { meal ->
                    Box(Modifier.dragReorderItem(drag, meal.id)
                        .then(if (drag.draggingKey == meal.id) Modifier else Modifier.animateItem())) {
                        ArrangeRow(meal, Modifier.dragHandle(drag, meal.id, listState, onReorder))
                    }
                }
            }
        }
    }
}

@Composable
private fun ArrangeRow(meal: DietMeal, handle: Modifier) {
    val t = meal.mealType
    Row(verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF1E1E2A)).padding(start = 12.dp)) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(t.color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(t.icon, null, tint = t.color, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            RawText(meal.arrangeTitle(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
        }
        if (meal.totalCalories > 0) {
            RawText("${meal.totalCalories} kcal", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.55f))
        }
        // The handle: long-press and drag (only here, so the list still scrolls).
        Box(handle.size(52.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.DragHandle, tr("Move"), tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(20.dp))
        }
    }
}

/** Its name; one saved without a name is called by its foods (or its type). */
private fun DietMeal.arrangeTitle(): String {
    val n = name.trim()
    if (n.isNotEmpty() && MealType.entries.none { it.label == n }) return n
    val foods = foods.joinToString(", ") { it.name }
    return foods.ifEmpty { tr(mealType.label) }
}
