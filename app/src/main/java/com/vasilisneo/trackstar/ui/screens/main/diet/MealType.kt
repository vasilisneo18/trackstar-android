package com.vasilisneo.trackstar.ui.screens.main.diet

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.vasilisneo.trackstar.data.api.DietMeal

// Ports iOS MealType (DietMeal.swift). `label` is the backend/JSON raw value. The first four are
// the originals, stored in DietMeal.type; a meal of a newer type is stored with its `kind` and with
// `type` set to the nearest original (`legacy`), so an app from before them still reads the plan
// (a Pre-workout meal shows there as a Snack).
enum class MealType(val label: String, val icon: ImageVector, val color: Color) {
    BREAKFAST("Breakfast", Icons.Filled.WbTwilight, Color(0xFFFF9500)),
    BRUNCH("Brunch", Icons.Filled.LocalCafe, Color(0xFFFF2D55)),
    LUNCH("Lunch", Icons.Filled.WbSunny, Color(0xFFFFD60A)),
    DINNER("Dinner", Icons.Filled.Bedtime, Color(0xFF5E5CE6)),
    SNACK("Snack", Icons.Filled.Spa, Color(0xFF34C759)),
    PRE_WORKOUT("Pre-workout", Icons.Filled.Bolt, Color(0xFFFF3B30)),
    POST_WORKOUT("Post-workout", Icons.Filled.FitnessCenter, Color(0xFF30B0C7)),
    SUPPER("Supper", Icons.Filled.NightsStay, Color(0xFFAF52DE));

    /** What an app that doesn't know this type sees. */
    val legacy: MealType get() = when (this) {
        BRUNCH -> BREAKFAST
        PRE_WORKOUT, POST_WORKOUT, SUPPER -> SNACK
        else -> this
    }

    /** Where a new meal of this type goes in the day: the meals with a set time of day go in that
     *  order, the rest (snacks, workout meals) at the end. */
    val dayRank: Int? get() = when (this) {
        BREAKFAST -> 0; BRUNCH -> 1; LUNCH -> 2; DINNER -> 3; SUPPER -> 4
        SNACK, PRE_WORKOUT, POST_WORKOUT -> null
    }

    companion object {
        // Unknown/blank types fall back to Snack's slot but render a neutral fork-knife glyph.
        fun from(label: String?): MealType = entries.firstOrNull { it.label == label } ?: SNACK
        val fallbackIcon: ImageVector = Icons.Filled.Restaurant
    }
}

/** The meal's type: its `kind` when it's one of the newer types, else `type`. */
val DietMeal.mealType: MealType
    get() = kind?.let { k -> MealType.entries.firstOrNull { it.label == k } } ?: MealType.from(type)

/** The meal as `t`: `type` holds the nearest original type for older apps, `kind` the new one. */
fun DietMeal.withType(t: MealType): DietMeal =
    copy(type = t.legacy.label, kind = if (t.legacy == t) null else t.label)

/** Where a new meal of type `t` goes among `meals` (a lunch before the dinner; a snack at the end). */
fun insertIndex(t: MealType, meals: List<DietMeal>): Int {
    val rank = t.dayRank ?: return meals.size
    return meals.indexOfFirst { (it.mealType.dayRank ?: -1) > rank }.takeIf { it >= 0 } ?: meals.size
}
