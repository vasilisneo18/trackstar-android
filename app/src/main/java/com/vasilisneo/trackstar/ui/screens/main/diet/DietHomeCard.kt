@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vasilisneo.trackstar.ui.screens.main.diet

// The Diet card on Home: the day's planned calories in a ring split by protein / carbs / fat, the
// macros beside it, and "N meals" that drops the day's meals down under the card (tap one for its
// ingredients). Half width (beside another widget) shows the calories and macros only. With no
// meals for the day it's the green plate backdrop and a prompt. Ports iOS DietToolCard.swift.

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.data.api.DietMeal
import com.vasilisneo.trackstar.data.api.FoodItem
import com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet
import com.vasilisneo.trackstar.ui.components.loadingShimmer
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.util.rememberBooleanPref
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val CardFill = Color.White.copy(alpha = 0.06f)
private val ProteinColor = Color(0xFF0A84FF)
private val CarbsColor = Color(0xFF64D2FF)
private val FatColor = Color(0xFFFF9500)
private val TileHeight = 164.dp

/**
 * @param half beside another widget: calories, then the macros one under another.
 * @param preview the Add widget gallery: the card as on Home, with the meals kept closed; with no
 *   meals on any day, an intro (what it's for, Tap to add, and the card with sample meals).
 * @param sample made-up meals in place of the plan — the picture inside the intro.
 * @param onLongPress the widget menu (the meals and Show meals take their own taps).
 */
@Composable
fun DietHomeCard(
    onOpen: () -> Unit,
    date: LocalDate = LocalDate.now(),
    half: Boolean = false,
    preview: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    sample: List<DietMeal>? = null,
    viewModel: DietViewModel = viewModel(),
) {
    // Prefer the plan published by whichever DietViewModel edited it last (the Diet screen has its
    // own instance); read the day straight from the plan — viewModel.currentDay belongs to Diet.
    val plan = DietRefreshSignal.latestPlan ?: viewModel.weeklyPlan
    val meals = sample ?: plan[date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)].orEmpty()
    val loading = sample == null && !viewModel.hasFetched
    val planIsEmpty = preview && sample == null && !loading && plan.values.all { it.isEmpty() }
    if (half) HalfCard(meals, loading, onOpen, onLongPress)
    else FullCard(meals, date, loading, preview || sample != null, planIsEmpty, onOpen, onLongPress)
}

@Composable
private fun HalfCard(meals: List<DietMeal>, loading: Boolean, onOpen: () -> Unit, onLongPress: (() -> Unit)?) {
    Tile(meals.isEmpty(), loading, half = true, onOpen = onOpen, onLongPress = onLongPress) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Header(dayLabel = null)
            if (meals.isEmpty()) {
                Text("No meals planned. Tap to plan your meals.", fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.75f))
            } else {
                Calories(meals.sumOf { it.totalCalories }, 20)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    MacroLine("P", meals.sumOf { it.totalProtein }, ProteinColor)
                    MacroLine("C", meals.sumOf { it.totalCarbs }, CarbsColor)
                    MacroLine("F", meals.sumOf { it.totalFat }, FatColor)
                }
            }
        }
    }
}

/** Full width: the macros beside the ring; Show meals opens the day's meals as cards under it,
 *  grouped with the card like an open session on Home. */
@Composable
private fun FullCard(meals: List<DietMeal>, date: LocalDate, loading: Boolean, preview: Boolean, intro: Boolean,
                     onOpen: () -> Unit, onLongPress: (() -> Unit)?) {
    var expanded by rememberBooleanPref("dietCardExpanded", false)
    var openMeal by remember { mutableStateOf<DietMeal?>(null) }
    val isOpen = expanded && meals.isNotEmpty() && !preview
    val isToday = date == LocalDate.now()
    val dayLabel = if (isToday) tr("Today") else date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val shape = RoundedCornerShape(26.dp)

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
            .then(if (isOpen) Modifier.clip(shape).background(TrackstarAccent.copy(alpha = 0.06f))
                .border(1.dp, TrackstarAccent.copy(alpha = 0.35f), shape).padding(8.dp) else Modifier),
    ) {
        Tile(meals.isEmpty() && !intro, loading, half = false, onOpen = onOpen, onLongPress = onLongPress,
            footer = if (meals.isEmpty()) null else { {
                ShowMealsRow(meals.size, open = isOpen) { if (!preview) expanded = !expanded }
            } }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Header(dayLabel)
                if (intro) Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxSize()) {
                        Text("Plan your week's meals and see calories and macros at a glance.", fontSize = 13.sp,
                            fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.65f))
                        Spacer(Modifier.weight(1f))
                        com.vasilisneo.trackstar.ui.components.IntroStartLabel()
                    }
                    // The card itself in use, small and tilted, running off the edge like a promo.
                    Box(Modifier.width(140.dp)) {
                        com.vasilisneo.trackstar.ui.components.PromoPreview(height = TileHeight + 30.dp,
                            modifier = Modifier.offset(x = 26.dp, y = (-4).dp)) {
                            DietHomeCard(onOpen = {}, sample = DietSample.meals)
                        }
                    }
                } else if (meals.isEmpty()) {
                    RawText(trf("No meals planned for %s. Tap to plan your meals.", if (isToday) tr("today") else dayLabel),
                        fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.75f))
                } else {
                    val protein = meals.sumOf { it.totalProtein }
                    val carbs = meals.sumOf { it.totalCarbs }
                    val fat = meals.sumOf { it.totalFat }
                    val macroKcal = protein * 4 + carbs * 4 + fat * 9
                    fun share(kcal: Double) = if (macroKcal > 0) kcal / macroKcal else 0.0
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize()) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            MacroLine("Protein", protein, ProteinColor, share(protein * 4))
                            MacroLine("Carbs", carbs, CarbsColor, share(carbs * 4))
                            MacroLine("Fat", fat, FatColor, share(fat * 9))
                        }
                        Spacer(Modifier.width(8.dp))
                        MacroDonut(meals.sumOf { it.totalCalories }, share(protein * 4).toFloat(), share(carbs * 4).toFloat(), macroKcal > 0)
                    }
                }
            }
        }
        AnimatedVisibility(isOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                meals.forEach { meal -> HomeMealCard(meal, onClick = { openMeal = meal }, onLongPress = onLongPress) }
            }
        }
    }
    openMeal?.let { MealIngredientsSheet(it) { openMeal = null } }
}

/** The card's look, like Cardio and Slopes: the green backdrop inset in the card while the day has no
 *  meals, the content on it; `footer` sits under the tappable part (Show meals). */
@Composable
private fun Tile(empty: Boolean, loading: Boolean, half: Boolean, onOpen: () -> Unit, onLongPress: (() -> Unit)?,
                 footer: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).loadingShimmer(loading).padding(10.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().height(TileHeight - 20.dp).clip(RoundedCornerShape(14.dp))
                .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
        ) {
            if (empty) DietBackdrop(if (half) 50.dp else 64.dp, Modifier.matchParentSize())
            Box(Modifier.fillMaxSize().padding(10.dp)) { content() }
        }
        footer?.invoke()
    }
}

/** The title beside the icon, like the other cards (and the day on the right). */
@Composable
private fun Header(dayLabel: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Restaurant, null, tint = TrackstarAccent, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text("Diet", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
        if (dayLabel != null) RawText(dayLabel.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.55f), letterSpacing = 1.sp)
    }
}

/** "2,100 kcal" — the day's plan. */
@Composable
private fun Calories(kcal: Int, size: Int) {
    Row(verticalAlignment = Alignment.Bottom) {
        RawText(java.text.NumberFormat.getIntegerInstance().format(kcal), fontSize = size.sp, fontWeight = FontWeight.Bold,
            color = Color.White, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Text("kcal", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.65f),
            modifier = Modifier.padding(bottom = 2.dp))
    }
}

/** "● Protein 120 g", with its share of the calories when given ("· 30%"). */
@Composable
private fun MacroLine(label: String, grams: Double, color: Color, share: Double? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
        RawText("${grams.toInt()} g", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
        if (share != null) RawText("· ${Math.round(share * 100)}%", fontSize = 12.sp, fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.45f), maxLines = 1)
    }
}

/** The day's calories in the middle of a ring split into protein, carbs and fat by their share. */
@Composable
private fun MacroDonut(kcal: Int, protein: Float, carbs: Float, hasMacros: Boolean) {
    val p by animateFloatAsState(protein, tween(400), label = "donutP")
    val c by animateFloatAsState(carbs, tween(400), label = "donutC")
    Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawCircle(Color.White.copy(alpha = 0.08f), radius = (size.minDimension - stroke) / 2, style = Stroke(stroke))
            if (!hasMacros) return@Canvas
            val gap = 0.012f
            listOf(Triple(0f, p, ProteinColor), Triple(p, p + c, CarbsColor), Triple(p + c, 1f, FatColor)).forEach { (from, to, color) ->
                if (to - from > gap) drawArc(color, startAngle = -90f + (from + gap / 2) * 360f,
                    sweepAngle = (to - from - gap) * 360f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 12.dp)) {
            RawText(java.text.NumberFormat.getIntegerInstance().format(kcal), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                color = Color.White, maxLines = 1)
            Text("kcal", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f))
        }
    }
}

/** "5 meals" on the left, the chevron on the right — like a session's "N exercises" row. */
@Composable
private fun ShowMealsRow(count: Int, open: Boolean, onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "mealsChevron")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle)
            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 2.dp),
    ) {
        RawText(if (count == 1) tr("1 meal") else "$count " + tr("meals"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
        Icon(Icons.Filled.KeyboardArrowDown, tr(if (open) "Hide meals" else "Show meals"), tint = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.size(20.dp).rotate(turn))
    }
}

private fun DietMeal.title(): String = name.ifBlank { tr(MealType.from(type).label) }

/** A meal as a small card, like a session's exercises: tap it for its ingredients. */
@Composable
private fun HomeMealCard(meal: DietMeal, onClick: () -> Unit, onLongPress: (() -> Unit)?) {
    val type = MealType.from(meal.type)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress).padding(12.dp),
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(type.color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(type.icon, null, tint = type.color, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            RawText(meal.title(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val count = meal.foods.size
            RawText(tr(type.label) + if (count == 0) "" else " · " + (if (count == 1) tr("1 ingredient") else "$count " + tr("ingredients")),
                fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RawText("${meal.totalCalories} kcal", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(18.dp))
    }
}

/** A meal's ingredients, opened from its card on Home. */
@Composable
private fun MealIngredientsSheet(meal: DietMeal, onDismiss: () -> Unit) {
    val type = MealType.from(meal.type)
    TrackstarBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = Color(0xFF15151F)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(type.icon, null, tint = type.color, modifier = Modifier.size(15.dp))
                    Text(type.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = type.color)
                }
                RawText(meal.title(), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RawText("${meal.totalCalories} kcal", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.85f))
                    if (meal.foods.isNotEmpty()) {
                        Badge("P", meal.totalProtein, ProteinColor, 13)
                        Badge("C", meal.totalCarbs, CarbsColor, 13)
                        Badge("F", meal.totalFat, FatColor, 13)
                    }
                }
            }
            if (meal.foods.isEmpty()) {
                Text("No ingredients added", fontSize = 14.sp, color = Color.White.copy(alpha = 0.45f))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Ingredients", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(16.dp),
                    ) {
                        meal.foods.forEachIndexed { i, food ->
                            IngredientRow(food)
                            if (i < meal.foods.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))
                        }
                    }
                }
            }
        }
    }
}

/** One ingredient: name and amount on the left, calories over its P/C/F on the right. */
@Composable
private fun IngredientRow(food: FoodItem) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            RawText(food.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.9f))
            if (food.amount.isNotBlank()) RawText(food.amount, fontSize = 13.sp, color = Color.White.copy(alpha = 0.45f))
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (food.calories > 0) RawText("${food.calories} kcal", fontSize = 14.sp, color = Color.White.copy(alpha = 0.55f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Badge("P", food.protein, ProteinColor, 12)
                Badge("C", food.carbs, CarbsColor, 12)
                Badge("F", food.fat, FatColor, 12)
            }
        }
    }
}

@Composable
private fun Badge(label: String, value: Double, color: Color, size: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        RawText(label, fontSize = (size - 1).sp, fontWeight = FontWeight.Bold, color = color)
        RawText(if (value > 0) "${Math.round(value)}g" else "-", fontSize = size.sp, fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.6f))
    }
}

/** The Diet card's look, in the spirit of Cardio and Slopes: a fresh green gradient with a plate
 *  peeking in from the corner and a faint knife and fork. */
@Composable
fun DietBackdrop(iconSize: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF0A2B1A), Color(0xFF216B3D))))
    ) {
        // A plate: rim and well, cut off by the corner.
        val plate = iconSize * 2.6f
        Box(Modifier.align(Alignment.BottomEnd).offset(x = iconSize * 0.9f, y = iconSize * 0.9f).size(plate)) {
            Canvas(Modifier.fillMaxSize()) {
                val rim = 10.dp.toPx()
                drawCircle(Color.White.copy(alpha = 0.07f), radius = (size.minDimension - rim) / 2, style = Stroke(rim))
                drawCircle(Color.White.copy(alpha = 0.06f), radius = size.minDimension / 2 - 24.dp.toPx() - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            }
        }
        Icon(Icons.Filled.Restaurant, null, tint = Color.White.copy(alpha = 0.14f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = iconSize * 0.3f, bottom = iconSize * 0.2f).size(iconSize))
    }
}

/** Made-up meals for the empty card's preview: a day of about 2,100 kcal. */
object DietSample {
    val meals = listOf(
        DietMeal("sample-1", "Breakfast", "Oats & berries", listOf(FoodItem("s1", "Oats", "80 g", 520, 28.0, 70.0, 14.0))),
        DietMeal("sample-2", "Lunch", "Chicken & rice", listOf(FoodItem("s2", "Chicken", "200 g", 680, 62.0, 70.0, 16.0))),
        DietMeal("sample-3", "Dinner", "Salmon & potatoes", listOf(FoodItem("s3", "Salmon", "180 g", 700, 45.0, 55.0, 32.0))),
        DietMeal("sample-4", "Snack", "Greek yogurt", listOf(FoodItem("s4", "Yogurt", "200 g", 200, 18.0, 12.0, 8.0))),
    )
}
