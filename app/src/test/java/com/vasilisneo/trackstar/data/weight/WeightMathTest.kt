package com.vasilisneo.trackstar.data.weight

import com.vasilisneo.trackstar.data.api.WeightEntry
import com.vasilisneo.trackstar.data.api.WeightGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WeightMathTest {
    private val today = LocalDate.of(2026, 12, 6)
    private val man = WeightProfile(heightCm = 180.0, age = 30, gender = "male")

    @Test fun bmiAndCategories() {
        assertEquals(24.69, WeightMath.bmi(80.0, 180.0)!!, 0.01)
        assertNull(WeightMath.bmi(80.0, null))
        assertEquals(BmiCategory.Healthy, BmiCategory.of(24.9))
        assertEquals(BmiCategory.Over, BmiCategory.of(25.0))
        assertEquals(BodyFatCategory.Athletic, BodyFatCategory.of(10.0, female = false))
        assertEquals(BodyFatCategory.Essential, BodyFatCategory.of(10.0, female = true))
    }

    @Test fun mifflinStJeorMaintenance() {
        // 10*80 + 6.25*180 - 5*30 + 5 = 1780; × 1.55 = 2759
        val plan = WeightMath.caloriePlan(80.0, WeightGoal(targetWeightKg = 80.0, activityLevel = "moderate"), man, today)!!
        assertEquals(2759.0, plan.maintenance, 0.5)
        assertEquals(0, plan.days)
    }

    @Test fun steadyPaceWithoutDate() {
        // 5 kg to lose at 0.5 kg a week = 70 days.
        val plan = WeightMath.caloriePlan(80.0, WeightGoal(targetWeightKg = 75.0, activityLevel = "moderate"), man, today)!!
        assertEquals(70, plan.days)
        assertTrue(plan.suggestedDate)
        assertFalse(plan.tooFast)
        assertEquals(-0.5, plan.kgPerWeek, 0.01)
        assertEquals(today.plusDays(70), plan.targetDate)
    }

    @Test fun tooSoonIsCapped() {
        val plan = WeightMath.caloriePlan(80.0, WeightGoal(targetWeightKg = 70.0, targetDate = today.plusDays(14).toString()), man, today)!!
        assertTrue(plan.tooFast)
        // At most 1% of body weight a week.
        assertTrue(plan.kgPerWeek >= -0.8 - 1e-6)
        assertTrue(plan.fastestDate!!.isAfter(today.plusDays(14)))
    }

    @Test fun leanMassWhenBodyFatKnown() {
        val plan = WeightMath.caloriePlan(90.0, WeightGoal(targetWeightKg = 90.0, bodyFatPercent = 12.0, activityLevel = "sedentary"), man, today)!!
        assertTrue(plan.usedBodyFat)
        assertEquals((370 + 21.6 * 90 * 0.88) * 1.2, plan.maintenance, 0.5)
    }

    @Test fun changeOverDays() {
        val e = listOf(WeightEntry("2026-10-01", 82.0), WeightEntry("2026-11-01", 81.0), WeightEntry("2026-12-01", 80.0))
        assertEquals(-1.0, WeightMath.change(e, 30)!!, 1e-9)
        assertEquals(-2.0, WeightMath.change(e, 365)!!, 1e-9)
        assertNull(WeightMath.change(e.take(1), 30))
    }

    @Test fun formats() {
        WeightFormat.metric = true
        assertEquals("−1.2", WeightFormat.change(-1.2))
        assertEquals("0.0", WeightFormat.change(0.01))
        WeightFormat.metric = false
        assertEquals("176.4", WeightFormat.string(80.0))
        WeightFormat.metric = true
    }
}
