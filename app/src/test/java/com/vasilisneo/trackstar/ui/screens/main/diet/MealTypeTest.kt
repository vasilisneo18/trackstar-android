package com.vasilisneo.trackstar.ui.screens.main.diet

import com.vasilisneo.trackstar.data.api.DietMeal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MealTypeTest {

    private fun meal(id: String, t: MealType) = DietMeal(id = id, type = "").withType(t)

    @Test
    fun newTypesKeepTheNearestOriginalForOlderApps() {
        val pre = meal("a", MealType.PRE_WORKOUT)
        assertEquals("Snack", pre.type)
        assertEquals("Pre-workout", pre.kind)
        assertEquals(MealType.PRE_WORKOUT, pre.mealType)

        val brunch = meal("b", MealType.BRUNCH)
        assertEquals("Breakfast", brunch.type)

        val lunch = pre.withType(MealType.LUNCH)
        assertEquals("Lunch", lunch.type)
        assertNull(lunch.kind)
    }

    @Test
    fun unknownTypesReadAsSnack() {
        assertEquals(MealType.SNACK, DietMeal(id = "x", type = "Elevenses", kind = "Tea").mealType)
    }

    @Test
    fun newMealsGoInByTimeOfDay() {
        val day = listOf(meal("1", MealType.BREAKFAST), meal("2", MealType.SNACK), meal("3", MealType.DINNER))
        assertEquals(2, insertIndex(MealType.LUNCH, day))      // before dinner
        assertEquals(3, insertIndex(MealType.SUPPER, day))     // after dinner
        assertEquals(3, insertIndex(MealType.POST_WORKOUT, day)) // at the end
        assertEquals(0, insertIndex(MealType.BREAKFAST, listOf(meal("4", MealType.LUNCH))))
    }
}
