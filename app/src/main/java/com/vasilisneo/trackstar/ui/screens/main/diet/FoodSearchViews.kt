package com.vasilisneo.trackstar.ui.screens.main.diet

// Adding a food to a meal: pick how much of a searched (or scanned) food — calories and macros are
// worked out from the per-100 g values — or type a food in by hand; and the barcode scanner.
// Ports iOS FoodSearchViews.swift.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Text as RawText
import com.vasilisneo.trackstar.data.api.FoodAmount
import com.vasilisneo.trackstar.data.api.FoodItem
import com.vasilisneo.trackstar.data.api.FoodMath
import com.vasilisneo.trackstar.data.api.FoodPortion
import com.vasilisneo.trackstar.data.api.FoodResult
import com.vasilisneo.trackstar.data.api.of
import com.vasilisneo.trackstar.ui.components.QrCameraScanner
import com.vasilisneo.trackstar.ui.components.TrackstarBottomSheet
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.i18n.trf
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent

internal val ProteinBlue = Color(0xFF0A84FF)
internal val CarbsCyan = Color(0xFF64D2FF)
internal val FatOrange = Color(0xFFFF9500)
private val SheetFill = Color(0xFF12121C)

/** One food in search results: name, brand and kcal per 100 g, and a +. */
@Composable
internal fun FoodResultRow(food: FoodResult, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            RawText(food.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            RawText(listOfNotNull(food.brand?.takeIf { it.isNotBlank() }, trf("%1\$s kcal per 100 g", FoodMath.format(food.kcal)))
                .joinToString(" · "), fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Filled.AddCircle, tr("Add"), tint = TrackstarAccent, modifier = Modifier.size(24.dp))
    }
}

// MARK: - Amount

/** How much of a food: a count of a portion ("3 × large egg") or grams, with the calories and
 *  macros for that amount. A food picked from search, or one already in the meal. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodAmountSheet(food: FoodResult, initial: FoodAmount?, actionTitle: String = "Add to meal",
                    onDone: (FoodItem, FoodAmount) -> Unit, onDismiss: () -> Unit) {
    val portions = remember(food) { food.allPortions }
    // Last time's amount (editing), else one of the usual portion (a large egg, a pot), else 100 g.
    var portion by remember {
        mutableStateOf(
            if (initial != null) initial.portion?.let { l -> portions.firstOrNull { it.label == l } }
            else portions.firstOrNull { it.label.contains("large", true) } ?: portions.firstOrNull { it.label.contains("medium", true) }
                ?: portions.firstOrNull()
        )
    }
    var text by remember {
        mutableStateOf(when {
            initial != null && portion != null && initial.count != null -> FoodMath.format(initial.count)
            initial != null -> FoodMath.format(initial.grams)
            portion != null -> "1"
            else -> "100"
        })
    }
    val value = FoodMath.number(text)?.takeIf { it > 0 }
    val amount = value?.let { v ->
        val g = portion?.let { v * it.grams } ?: v
        if (g > 5000) null else FoodAmount(FoodMath.round1(g), portion?.label, if (portion == null) null else v)
    }
    val item = amount?.let { FoodItem.of(food, it) }

    TrackstarBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetFill, dragHandle = null) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 20.dp, bottom = 12.dp)
            .navigationBarsPadding().imePadding(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            // The food's name, and the close button beside it.
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RawText(food.name, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    RawText(listOfNotNull(food.brand?.takeIf { it.isNotBlank() }, trf("%1\$s kcal per 100 g", FoodMath.format(food.kcal)))
                        .joinToString(" · "), fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(32.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, tr("Close"), tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                }
            }
            // Grams, or one of the food's portions — equal buttons across the row.
            if (portions.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf<FoodPortion?>(null) + portions.take(4)).forEach { p ->
                    val on = portion == p
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (on) TrackstarAccent else Color.White.copy(alpha = 0.08f))
                            .clickable {
                                // Keep the same amount when switching between grams and a portion.
                                val g = amount?.grams
                                portion = p
                                if (g != null) text = FoodMath.format(p?.let { FoodMath.round1(g / it.grams) } ?: g)
                            }.padding(horizontal = 4.dp)) {
                        RawText(p?.label ?: tr("grams"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = if (on) Color.White else Color.White.copy(alpha = 0.75f))
                        RawText(p?.let { "${FoodMath.format(it.grams)} g" } ?: tr("any"), fontSize = 11.sp, maxLines = 1,
                            color = (if (on) Color.White else Color.White.copy(alpha = 0.75f)).copy(alpha = 0.7f))
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicTextField(
                        value = text, onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' || it == ',' }.take(7) },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.widthIn(min = 30.dp, max = 200.dp),
                        decorationBox = { inner ->
                            Box { if (text.isEmpty()) RawText("0", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.3f)); inner() }
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    RawText(portion?.label ?: "g", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.padding(bottom = 8.dp))
                }
                RawText(if (portion != null) "= ${FoodMath.format(amount?.grams ?: 0.0)} g" else " ", fontSize = 14.sp,
                    fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f))
            }
            // Quick amounts, spread evenly under the number.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chips = if (portion != null) listOf(0.5, 1.0, 2.0, 3.0, 4.0, 6.0) else listOf(50.0, 100.0, 150.0, 200.0, 250.0)
                chips.forEach { v ->
                    val on = value?.let { kotlin.math.abs(it - v) < 0.01 } ?: false
                    Box(Modifier.weight(1f).height(40.dp).clip(CircleShape).background(if (on) TrackstarAccent else Color.White.copy(alpha = 0.08f))
                        .clickable { text = FoodMath.format(v) }, contentAlignment = Alignment.Center) {
                        RawText(if (portion != null) (if (v == 0.5) "½" else FoodMath.format(v)) else "${FoodMath.format(v)} g",
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            color = if (on) Color.White else Color.White.copy(alpha = 0.75f))
                    }
                }
            }
            // What that amount comes to.
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    RawText("${item?.calories ?: 0}", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.width(5.dp))
                    Text("kcal", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.padding(bottom = 4.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MacroValue("Protein", item?.protein ?: 0.0, ProteinBlue, Modifier.weight(1f))
                    MacroValue("Carbs", item?.carbs ?: 0.0, CarbsCyan, Modifier.weight(1f))
                    MacroValue("Fat", item?.fat ?: 0.0, FatOrange, Modifier.weight(1f))
                }
                if (portion == null) food.servingLabel?.let {
                    RawText(trf("One serving: %1\$s", it), fontSize = 12.sp, color = Color.White.copy(alpha = 0.4f))
                }
            }
            Box(Modifier.fillMaxWidth().height(54.dp).clip(CircleShape)
                .background(if (item != null) TrackstarAccent else Color.White.copy(alpha = 0.12f))
                .clickable(enabled = item != null) { if (item != null && amount != null) onDone(item, amount) },
                contentAlignment = Alignment.Center) {
                Text(actionTitle, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    color = if (item != null) Color.White else Color.White.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun MacroValue(label: String, value: Double, color: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(5.dp))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.5f))
        }
        RawText("${FoodMath.format(value)} g", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

// MARK: - Typed in

/** A food entered by hand (home cooking, or something search doesn't know). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualFoodSheet(food: FoodItem?, onSave: (FoodItem) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(food?.name ?: "") }
    var amount by remember { mutableStateOf(food?.amount ?: "") }
    var calories by remember { mutableStateOf(food?.let { "${it.calories}" } ?: "") }
    var protein by remember { mutableStateOf(food?.let { FoodMath.format(it.protein) } ?: "") }
    var carbs by remember { mutableStateOf(food?.let { FoodMath.format(it.carbs) } ?: "") }
    var fat by remember { mutableStateOf(food?.let { FoodMath.format(it.fat) } ?: "") }
    val canSave = name.isNotBlank()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (food == null) runCatching { focus.requestFocus() } }

    fun save() {
        if (!canSave) return
        val base = food ?: FoodItem(id = java.util.UUID.randomUUID().toString())
        // Typed numbers replace any per-100 g values.
        onSave(base.copy(
            name = name.trim(), amount = amount.trim(),
            calories = FoodMath.number(calories)?.toInt() ?: 0,
            protein = FoodMath.number(protein) ?: 0.0, carbs = FoodMath.number(carbs) ?: 0.0, fat = FoodMath.number(fat) ?: 0.0,
            grams = null, per100 = null, portionLabel = null, portionCount = null,
        ))
    }

    TrackstarBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetFill, dragHandle = null) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, tr("Close"), tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(if (food == null) "Enter food" else "Edit food", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.size(40.dp))
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                DietField("Food") {
                    DietInput(name, { name = it }, tr("e.g. Mum's moussaka"), Modifier.focusRequester(focus),
                        capitalization = KeyboardCapitalization.Sentences)
                }
                DietField("Amount (optional)") { DietInput(amount, { amount = it }, tr("e.g. 1 plate")) }
                DietField("Calories") {
                    DietInput(calories, { calories = it.filter(Char::isDigit).take(5) }, "0", keyboard = KeyboardType.Number, suffix = "kcal")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DietMacroField("Protein", protein, { protein = it }, ProteinBlue, Modifier.weight(1f))
                    DietMacroField("Carbs", carbs, { carbs = it }, CarbsCyan, Modifier.weight(1f))
                    DietMacroField("Fat", fat, { fat = it }, FatOrange, Modifier.weight(1f))
                }
            }
            Box(Modifier.padding(16.dp).fillMaxWidth().height(54.dp).clip(CircleShape)
                .background(if (canSave) TrackstarAccent else Color.White.copy(alpha = 0.12f))
                .clickable(enabled = canSave) { save() }, contentAlignment = Alignment.Center) {
                Text(if (food == null) "Add to meal" else "Save", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    color = if (canSave) Color.White else Color.White.copy(alpha = 0.5f))
            }
        }
    }
}

/** A labelled input in the Diet sheets; outlined in red when `invalid` (a required field left empty). */
@Composable
internal fun DietField(label: String, invalid: Boolean = false, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f))
            .then(if (invalid) Modifier.border(1.5.dp, Color(0xFFFF453A).copy(alpha = 0.7f), RoundedCornerShape(14.dp)) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp)) { content() }
    }
}

/** Plain white text input with a placeholder (and a unit after it). */
@Composable
internal fun DietInput(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
                       keyboard: KeyboardType = KeyboardType.Text, suffix: String? = null,
                       capitalization: KeyboardCapitalization = KeyboardCapitalization.None) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            value = value, onValueChange = onValueChange, singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = capitalization),
            modifier = modifier.weight(1f),
            decorationBox = { inner ->
                Box { if (value.isEmpty()) RawText(placeholder, color = Color.White.copy(alpha = 0.4f), fontSize = 17.sp); inner() }
            },
        )
        if (suffix != null) RawText(suffix, fontSize = 17.sp, color = Color.White.copy(alpha = 0.4f))
    }
}

@Composable
internal fun DietMacroField(label: String, value: String, onValueChange: (String) -> Unit, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.5f))
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 14.dp, vertical = 14.dp)) {
            DietInput(value, { v -> onValueChange(v.filter { it.isDigit() || it == '.' || it == ',' }.take(6)) }, "0",
                keyboard = KeyboardType.Decimal, suffix = "g")
        }
    }
}

// MARK: - Barcode scanner

/** The camera, reading a product barcode (EAN / UPC); hands back the first one it sees. */
@Composable
fun BarcodeScannerScreen(onCode: (String) -> Unit, onClose: () -> Unit) {
    var done by remember { mutableStateOf(false) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            QrCameraScanner(barcodes = true, onCode = { code ->
                // Only digits (a product code), and only once.
                if (!done && code.all(Char::isDigit)) {
                    done = true
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    onCode(code)
                }
            })
            Text("Point the camera at the barcode", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 40.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 18.dp, vertical = 10.dp))
            Box(Modifier.statusBarsPadding().padding(20.dp).size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                .clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, tr("Close"), tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}
