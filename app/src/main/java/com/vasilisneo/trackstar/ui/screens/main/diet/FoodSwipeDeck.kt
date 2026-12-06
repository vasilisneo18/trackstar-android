package com.vasilisneo.trackstar.ui.screens.main.diet

// The AI diet planner's food picks: one group at a time (protein, carbs, vegetables…), a card per
// food — swipe right for yes, left for no (or the buttons). When the group's done, what was picked
// shows as chips, with a box for anything the deck didn't have. Ports iOS FoodSwipeDeck.swift.

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

data class SwipeFood(val name: String, val emoji: String)

/** A deck: `id` is also the group's name in the request ("Protein"). */
data class FoodGroup(val id: String, val title: String, val prompt: String, val foods: List<SwipeFood>) {
    companion object {
        val all = listOf(
            FoodGroup("Protein", "Protein", "Meat, fish, eggs and more — what would you eat?", listOf(
                SwipeFood("Chicken", "🍗"), SwipeFood("Turkey", "🦃"), SwipeFood("Beef", "🥩"), SwipeFood("Pork", "🍖"),
                SwipeFood("Lamb", "🍖"), SwipeFood("Salmon", "🐟"), SwipeFood("Tuna", "🐟"), SwipeFood("White fish", "🐠"),
                SwipeFood("Shrimp", "🦐"), SwipeFood("Eggs", "🥚"), SwipeFood("Halloumi", "🧀"), SwipeFood("Tofu", "🌱"),
                SwipeFood("Lentils & beans", "🫘"),
            )),
            FoodGroup("Carbs", "Carbs", "Rice, pasta, potatoes… pick your carbs.", listOf(
                SwipeFood("Rice", "🍚"), SwipeFood("Pasta", "🍝"), SwipeFood("Potatoes", "🥔"), SwipeFood("Sweet potato", "🍠"),
                SwipeFood("Bread", "🍞"), SwipeFood("Oats", "🥣"), SwipeFood("Quinoa", "🌾"), SwipeFood("Couscous", "🌾"),
                SwipeFood("Pita", "🫓"), SwipeFood("Noodles", "🍜"), SwipeFood("Wraps", "🌯"),
            )),
            FoodGroup("Vegetables", "Vegetables", "Which vegetables do you like?", listOf(
                SwipeFood("Broccoli", "🥦"), SwipeFood("Spinach", "🥬"), SwipeFood("Salad", "🥗"), SwipeFood("Peppers", "🫑"),
                SwipeFood("Tomatoes", "🍅"), SwipeFood("Cucumber", "🥒"), SwipeFood("Zucchini", "🥒"), SwipeFood("Carrots", "🥕"),
                SwipeFood("Green beans", "🫛"), SwipeFood("Mushrooms", "🍄"), SwipeFood("Asparagus", "🌱"),
                SwipeFood("Cauliflower", "🥦"), SwipeFood("Avocado", "🥑"),
            )),
            FoodGroup("Fruit", "Fruit", "And fruit?", listOf(
                SwipeFood("Banana", "🍌"), SwipeFood("Apple", "🍎"), SwipeFood("Berries", "🫐"), SwipeFood("Orange", "🍊"),
                SwipeFood("Grapes", "🍇"), SwipeFood("Mango", "🥭"), SwipeFood("Kiwi", "🥝"), SwipeFood("Pineapple", "🍍"),
                SwipeFood("Watermelon", "🍉"),
            )),
            FoodGroup("Breakfast & snacks", "Breakfast & snacks", "Last one: breakfast and in-between.", listOf(
                SwipeFood("Greek yogurt", "🥛"), SwipeFood("Cottage cheese", "🧀"), SwipeFood("Granola", "🥣"),
                SwipeFood("Peanut butter", "🥜"), SwipeFood("Nuts", "🌰"), SwipeFood("Protein shake", "🥤"),
                SwipeFood("Protein bar", "🍫"), SwipeFood("Dark chocolate", "🍫"), SwipeFood("Rice cakes", "🍘"),
                SwipeFood("Hummus", "🧆"), SwipeFood("Cheese", "🧀"), SwipeFood("Honey", "🍯"),
            )),
        )
    }
}

private val Green = Color(0xFF34C759)
private val Red = Color(0xFFFF453A)

/** One group's deck, then its picks and the "anything else?" box. `position` is kept by the
 *  planner, so going Back and forth keeps your place. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoodSwipeStep(
    group: FoodGroup, position: Int, onPosition: (Int) -> Unit,
    liked: List<String>, onLiked: (List<String>) -> Unit,
    disliked: List<String>, onDisliked: (List<String>) -> Unit,
    extras: String, onExtras: (String) -> Unit,
) {
    fun answer(yes: Boolean) {
        val name = group.foods.getOrNull(position)?.name ?: return
        onLiked(liked.filterNot { it == name } + if (yes) listOf(name) else emptyList())
        onDisliked(disliked.filterNot { it == name } + if (yes) emptyList() else listOf(name))
        onPosition(position + 1)
    }
    fun undo() {
        if (position <= 0) return
        val name = group.foods[position - 1].name
        onLiked(liked.filterNot { it == name }); onDisliked(disliked.filterNot { it == name })
        onPosition(position - 1)
    }
    val done = position >= group.foods.size

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(group.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(group.prompt, fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
        }
        AnimatedContent(done, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "deck") { finished ->
            if (!finished) Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Box(Modifier.fillMaxWidth().height(300.dp)) {
                    // The next card peeks out behind, so it reads as a stack.
                    group.foods.getOrNull(position + 1)?.let { next ->
                        FoodCardFace(next, Modifier.fillMaxSize().scale(0.94f).offset(y = 14.dp).alpha(0.5f))
                    }
                    group.foods.getOrNull(position)?.let { food ->
                        key(position) { FoodSwipeCard(food) { yes -> answer(yes) } }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))
                        .clickable(enabled = position > 0) { undo() }, contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.Undo, tr("Undo"), tint = Color.White.copy(alpha = if (position > 0) 0.7f else 0.2f),
                            modifier = Modifier.size(18.dp))
                    }
                    Box(Modifier.size(64.dp).clip(CircleShape).background(Red.copy(alpha = 0.15f)).clickable { answer(false) },
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, tr("No"), tint = Red, modifier = Modifier.size(26.dp))
                    }
                    Box(Modifier.size(64.dp).clip(CircleShape).background(Green.copy(alpha = 0.15f)).clickable { answer(true) },
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Favorite, tr("Yes"), tint = Green, modifier = Modifier.size(24.dp))
                    }
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        RawText("${minOf(position + 1, group.foods.size)}/${group.foods.size}", fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.45f))
                    }
                }
            } else Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                val picked = group.foods.map { it.name }.filter { it in liked }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryLabel(if (picked.isEmpty()) "Nothing picked" else "You picked")
                    // Tap one to take it out.
                    if (picked.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        picked.forEach { name ->
                            Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                                modifier = Modifier.clip(CircleShape).background(Green.copy(alpha = 0.25f))
                                    .border(1.dp, Green.copy(alpha = 0.6f), CircleShape)
                                    .clickable { onLiked(liked.filterNot { it == name }); onDisliked(disliked + name) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp))
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryLabel("Something we didn't show?")
                    BasicTextField(value = extras, onValueChange = onExtras,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp), cursorBrush = SolidColor(Color.White),
                        minLines = 2, maxLines = 4,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f))
                            .padding(12.dp).heightIn(min = 40.dp),
                        decorationBox = { inner ->
                            Box { if (extras.isEmpty()) RawText(tr("Write it here, e.g. octopus, feta"), fontSize = 15.sp,
                                color = Color.White.copy(alpha = 0.3f)); inner() }
                        })
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                    val names = group.foods.map { it.name }.toSet()
                    onLiked(liked.filterNot { it in names }); onDisliked(disliked.filterNot { it in names })
                    onPosition(0)
                }.padding(vertical = 4.dp)) {
                    Icon(Icons.Filled.Refresh, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Swipe again", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
private fun SummaryLabel(text: String) {
    RawText(tr(text).uppercase(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.45f),
        letterSpacing = 0.5.sp)
}

/** A food's card: its emoji and name. */
@Composable
private fun FoodCardFace(food: SwipeFood, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        modifier = modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xFF1C1C29))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(28.dp)).padding(16.dp)) {
        RawText(food.emoji, fontSize = 96.sp)
        Text(food.name, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
    }
}

/** The top card: drag it right for yes, left for no. */
@Composable
private fun FoodSwipeCard(food: SwipeFood, onSwipe: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val threshold = with(LocalDensity.current) { 110.dp.toPx() }
    val x = remember { Animatable(0f) }
    val y = remember { Animatable(0f) }
    val progress = minOf(1f, abs(x.value) / threshold)
    Box(
        Modifier.fillMaxSize()
            .offset { IntOffset(x.value.roundToInt(), y.value.roundToInt()) }
            .graphicsLayer { rotationZ = x.value / threshold * 5.5f }
            .pointerInput(Unit) {
                var crossed = false
                detectDragGestures(
                    onDragEnd = {
                        val yes = x.value > 0
                        if (abs(x.value) > threshold) scope.launch {
                            x.animateTo(if (yes) 2000f else -2000f, tween(200))
                            onSwipe(yes)
                        } else scope.launch {
                            launch { x.animateTo(0f, spring(0.75f)) }; y.animateTo(0f, spring(0.75f))
                        }
                        crossed = false
                    },
                    onDragCancel = { scope.launch { launch { x.animateTo(0f) }; y.animateTo(0f) } },
                ) { change, drag ->
                    change.consume()
                    scope.launch { x.snapTo(x.value + drag.x); y.snapTo(y.value + drag.y) }
                    val over = abs(x.value) > threshold
                    if (over && !crossed) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    crossed = over
                }
            }
    ) {
        FoodCardFace(food, Modifier.fillMaxSize())
        Stamp("YES", Green, Modifier.align(Alignment.TopStart).padding(24.dp).rotate(-12f).alpha(if (x.value > 0) progress else 0f))
        Stamp("NO", Red, Modifier.align(Alignment.TopEnd).padding(24.dp).rotate(12f).alpha(if (x.value < 0) progress else 0f))
    }
}

@Composable
private fun Stamp(text: String, color: Color, modifier: Modifier) {
    Text(text, fontSize = 22.sp, fontWeight = FontWeight.Black, color = color,
        modifier = modifier.border(3.dp, color, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 5.dp))
}
