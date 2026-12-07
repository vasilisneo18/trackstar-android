package com.vasilisneo.trackstar.ui.screens.main.diet

// Adding or editing a meal: which meal it is (breakfast, lunch…), its name, then its foods — type
// in the search field (or scan a barcode, or enter a food yourself), pick how much, and the
// calories and macros add up on their own. Ports iOS AddMealSheet.swift. Locked + slide-down-
// animated like the exercise/superset sheets (iOS .interactiveDismissDisabled).

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SheetValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.data.api.DietMeal
import com.vasilisneo.trackstar.data.api.FoodAmount
import com.vasilisneo.trackstar.data.api.FoodItem
import com.vasilisneo.trackstar.data.api.FoodMath
import com.vasilisneo.trackstar.data.api.FoodResult
import com.vasilisneo.trackstar.data.api.FoodSearch
import com.vasilisneo.trackstar.data.api.asFoodResult
import com.vasilisneo.trackstar.data.api.currentAmount
import com.vasilisneo.trackstar.data.api.withAmount
import com.vasilisneo.trackstar.ui.components.LoadingCircle
import com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMealSheet(
    existing: DietMeal?,
    // Initial type only — the picker is always shown so a meal can be moved between types.
    lockedType: MealType? = null,
    /** The day's meals so far, so a new meal starts on the first type the day hasn't got. */
    dayMeals: List<DietMeal> = emptyList(),
    onSave: (DietMeal) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Locked + animated like the exercise/superset sheets (iOS .interactiveDismissDisabled): reject
    // a user swipe/scrim, but allow our own hide so X / Save slide the sheet down.
    var allowHide by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || allowHide },
    )
    fun close(after: () -> Unit) {
        allowHide = true
        scope.launch { sheetState.hide(); after() }
    }

    var type by remember { mutableStateOf(lockedType ?: existing?.mealType ?: suggestedType(dayMeals)) }
    // A name that was only the meal type is shown as the type, so switching type renames it.
    var name by remember { mutableStateOf(existing?.name?.takeUnless { n -> MealType.entries.any { it.label == n } } ?: "") }
    var foods by remember { mutableStateOf(existing?.foods.orEmpty()) }
    var nameMissing by remember { mutableStateOf(false) }
    val title = if (existing == null) "Add meal" else "Edit meal"

    // Search: the field at the top with Cancel beside it and the results under it; the rest of the
    // meal is hidden until a food is picked or Cancel is tapped.
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<FoodResult>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    val trimmed = query.trim()
    val searchActive = trimmed.length >= 2
    LaunchedEffect(trimmed) {
        failed = false
        if (!searchActive) { results = emptyList(); return@LaunchedEffect }
        delay(350)
        searching = true
        val found = FoodSearch.search(trimmed)
        searching = false
        if (found != null) results = found else { results = emptyList(); failed = true }
    }

    // A food picked from search or a barcode, being given an amount; one in the meal being changed.
    var picking by remember { mutableStateOf<FoodResult?>(null) }
    var editingFood by remember { mutableStateOf<FoodItem?>(null) }
    var typingFood by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var lookingUp by remember { mutableStateOf(false) }
    var notFound by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val searchFocus = remember { FocusRequester() }
    val nameFocus = remember { FocusRequester() }

    fun endSearch() {
        focusManager.clearFocus()
        query = ""
        isSearching = false
    }

    fun save() {
        // Tappable without a name, so it can say what's missing rather than just look disabled.
        if (name.isBlank()) {
            nameMissing = true
            runCatching { nameFocus.requestFocus() }
            return
        }
        val base = existing ?: DietMeal(id = UUID.randomUUID().toString(), type = type.label)
        val meal = base.withType(type).copy(name = name.trim(), foods = foods)
        close { onSave(meal) }
    }

    fun lookUp(code: String) {
        lookingUp = true
        scope.launch {
            val food = FoodSearch.barcode(code)
            lookingUp = false
            if (food != null) picking = food else notFound = true
        }
    }

    TrackstarBottomSheet(
        onDismissRequest = {},
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
      Column(
          modifier = Modifier
              .fillMaxHeight(0.93f)
              .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
              .trackstarBackground()
      ) {
        // Header: X discards; title centered. Hidden while searching, so its X isn't mistaken for
        // closing the search.
        AnimatedVisibility(!isSearching, enter = fadeIn(), exit = fadeOut()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp)
            ) {
                HeaderCircle(icon = Icons.Filled.Close, contentDescription = "Close", onClick = { close(onDismiss) })
                Spacer(modifier = Modifier.weight(1f))
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.size(44.dp))
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(top = if (isSearching) 18.dp else 8.dp, bottom = 24.dp)
        ) {
            if (!isSearching) {
                TypePills(type) { type = it }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DietField("Name", invalid = nameMissing) {
                        DietInput(name, { name = it; if (it.isNotBlank()) nameMissing = false }, tr("e.g. Eggs on toast"),
                            Modifier.focusRequester(nameFocus), capitalization = KeyboardCapitalization.Sentences)
                    }
                    if (nameMissing) Text("Give the meal a name", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        color = Color(0xFFFF453A).copy(alpha = 0.85f), modifier = Modifier.padding(start = 4.dp))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isSearching) Text("Foods", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 14.dp, vertical = 14.dp)) {
                        if (searching || lookingUp) LoadingCircle(Color.White, size = 17.dp)
                        else Icon(Icons.Filled.Search, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            // Tapping the search field starts search mode (Cancel or picking a food ends it).
                            modifier = Modifier.weight(1f).focusRequester(searchFocus).onFocusChanged { if (it.isFocused) isSearching = true },
                            decorationBox = { inner ->
                                Box {
                                    if (query.isEmpty()) RawText(tr("Search foods, e.g. chicken breast"), color = Color.White.copy(alpha = 0.4f),
                                        fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    inner()
                                }
                            },
                        )
                        if (query.isNotEmpty()) Icon(Icons.Filled.Cancel, tr("Clear"), tint = Color.White.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp).clip(CircleShape).clickable { query = "" })
                    }
                    Spacer(Modifier.width(10.dp))
                    if (isSearching) {
                        Text("Cancel", fontSize = 17.sp, color = Color.White,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { endSearch() }.padding(4.dp))
                    } else {
                        Box(Modifier.size(50.dp).clip(RoundedCornerShape(14.dp)).background(TrackstarAccent)
                            .clickable { focusManager.clearFocus(); scanning = true }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.QrCodeScanner, tr("Scan barcode"), tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                if (searchActive) {
                    if (results.isEmpty()) {
                        if (!searching) Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(if (failed) "Couldn't search right now" else "No foods found", fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.65f))
                            Text(if (failed) "Check your connection and try again."
                                else "Try another word, scan the barcode of a packaged food, or enter it yourself.",
                                fontSize = 13.sp, color = Color.White.copy(alpha = 0.45f))
                            EnterYourself(Modifier.padding(top = 4.dp)) { typingFood = true }
                        }
                    } else {
                        Column(Modifier.padding(top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.06f))) {
                            results.forEach { food -> FoodResultRow(food) { focusManager.clearFocus(); picking = food } }
                        }
                    }
                } else {
                    EnterYourself(Modifier.padding(start = 4.dp, top = 2.dp)) { typingFood = true }
                }
            }

            if (foods.isNotEmpty() && !isSearching) AddedFoods(foods, onOpen = { editingFood = it },
                onRemove = { f -> foods = foods.filterNot { it.id == f.id } })
        }

        // Hidden while searching, so it doesn't ride up on the keyboard over the results.
        if (!isSearching) Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 8.dp)
                .fillMaxWidth().clip(CircleShape)
                .background(if (name.isNotBlank()) TrackstarAccent else Color.White.copy(alpha = 0.12f))
                .clickable { save() }
                .padding(vertical = 16.dp)
        ) {
            Text(if (existing == null) "Add meal" else "Save", fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = if (name.isNotBlank()) 1f else 0.5f))
        }
      }
    }

    picking?.let { food ->
        FoodAmountSheet(food, initial = null, onDone = { item, _ ->
            foods = foods + item
            picking = null
            endSearch()   // back to the meal, the food added
        }, onDismiss = { picking = null })
    }
    editingFood?.let { food ->
        val result = food.asFoodResult
        if (result != null) FoodAmountSheet(result, initial = food.currentAmount, actionTitle = "Save", onDone = { _, amount ->
            foods = foods.map { if (it.id == food.id) food.withAmount(amount) else it }
            editingFood = null
        }, onDismiss = { editingFood = null })
        else ManualFoodSheet(food, onSave = { edited ->
            foods = foods.map { if (it.id == food.id) edited else it }
            editingFood = null
        }, onDismiss = { editingFood = null })
    }
    if (typingFood) ManualFoodSheet(null, onSave = { item ->
        foods = foods + item
        typingFood = false
        endSearch()
    }, onDismiss = { typingFood = false })
    if (scanning) BarcodeScannerScreen(onCode = { code -> scanning = false; lookUp(code) }, onClose = { scanning = false })
    if (notFound) AlertDialog(
        onDismissRequest = { notFound = false },
        containerColor = Color(0xFF1A1A26),
        title = { Text("Product not found", color = Color.White) },
        text = { Text("Search for it by name, or enter it yourself.", color = Color.White.copy(alpha = 0.7f)) },
        confirmButton = { TextButton(onClick = { notFound = false }) { Text("OK", color = TrackstarAccent) } },
    )
}

/** The meal types as one row of pills that scrolls sideways; the pick is the meal's title unless
 *  it's named. Opens scrolled to the meal's type (a Supper being edited). */
@Composable
private fun TypePills(selected: MealType, onSelect: (MealType) -> Unit) {
    val rowState = androidx.compose.foundation.lazy.rememberLazyListState(
        initialFirstVisibleItemIndex = (MealType.entries.indexOf(selected) - 1).coerceAtLeast(0))
    androidx.compose.foundation.lazy.LazyRow(state = rowState, horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()) {
        items(MealType.entries.size) { i -> val t = MealType.entries[i]
            val on = t == selected
            Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                modifier = Modifier.height(36.dp).clip(CircleShape)
                    .background(if (on) t.color.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f))
                    .then(if (on) Modifier.border(1.5.dp, t.color.copy(alpha = 0.6f), CircleShape) else Modifier)
                    .clickable { onSelect(t) }.padding(horizontal = 12.dp),
            ) {
                Icon(t.icon, null, tint = if (on) t.color else Color.White.copy(alpha = 0.45f), modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(t.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    color = if (on) Color.White else Color.White.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
private fun EnterYourself(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)
        .padding(vertical = 4.dp)) {
        Icon(Icons.Filled.EditNote, null, tint = TrackstarAccent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Enter a food yourself", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TrackstarAccent)
    }
}

/** The total on top, then each food (tap to change the amount, − to take it out). */
@Composable
private fun AddedFoods(foods: List<FoodItem>, onOpen: (FoodItem) -> Unit, onRemove: (FoodItem) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.06f))) {
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            RawText("${foods.sumOf { it.calories }}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.width(6.dp))
            Text("kcal", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.padding(bottom = 3.dp))
            Spacer(Modifier.weight(1f))
            RawText("P ${FoodMath.format(foods.sumOf { it.protein })} · C ${FoodMath.format(foods.sumOf { it.carbs })} · F ${FoodMath.format(foods.sumOf { it.fat })} g",
                fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 3.dp))
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        foods.forEachIndexed { i, food ->
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { onOpen(food) }.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    RawText(food.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    RawText(listOfNotNull(food.amount.takeIf { it.isNotBlank() },
                        "P ${FoodMath.format(food.protein)} · C ${FoodMath.format(food.carbs)} · F ${FoodMath.format(food.fat)}").joinToString(" · "),
                        fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                RawText("${food.calories} kcal", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f))
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Filled.RemoveCircle, tr("Remove"), tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(22.dp).clip(CircleShape).clickable { onRemove(food) })
            }
            if (i < foods.lastIndex) HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(start = 14.dp))
        }
    }
}

/** The first of breakfast, lunch, dinner the day hasn't got yet; a snack once it has all three.
 *  (Plans are built ahead for the week, so the time of day says nothing.) */
private fun suggestedType(dayMeals: List<DietMeal>): MealType {
    val have = dayMeals.map { it.mealType }.toSet()
    return listOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER).firstOrNull { it !in have } ?: MealType.SNACK
}

@Composable
private fun HeaderCircle(icon: androidx.compose.ui.graphics.vector.ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = tr(contentDescription), tint = Color.White, modifier = Modifier.size(16.dp))
    }
}
