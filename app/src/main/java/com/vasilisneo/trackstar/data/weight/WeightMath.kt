package com.vasilisneo.trackstar.data.weight

// Weight & BMI sums for the Weight widget: BMI and body-fat bands, the daily calorie plan for a goal,
// change over time, kg / lb. Pure functions, ported from iOS Store/WeightStore.swift.

import com.vasilisneo.trackstar.data.api.WeightEntry
import com.vasilisneo.trackstar.data.api.WeightGoal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

enum class ActivityLevel(val key: String, val multiplier: Double, val label: String, val detail: String) {
    Sedentary("sedentary", 1.2, "Mostly sitting", "Desk job, little exercise"),
    Light("light", 1.375, "Light", "Training 1–3 days a week"),
    Moderate("moderate", 1.55, "Moderate", "Training 3–5 days a week"),
    Active("active", 1.725, "Active", "Hard training 6–7 days a week"),
    Very("very", 1.9, "Very active", "Physical job plus hard training");

    companion object {
        fun of(key: String?): ActivityLevel = entries.firstOrNull { it.key == key } ?: Moderate
    }
}

/** Body fat bands (American Council on Exercise), which differ for men and women. */
enum class BodyFatCategory(val label: String) {
    Essential("Very lean"), Athletic("Athletic"), Fit("Fit"), Average("Average"), High("High");

    companion object {
        fun of(percent: Double, female: Boolean): BodyFatCategory {
            val bands = if (female) listOf(14.0, 21.0, 25.0, 32.0) else listOf(6.0, 14.0, 18.0, 25.0)
            return when {
                percent < bands[0] -> Essential
                percent < bands[1] -> Athletic
                percent < bands[2] -> Fit
                percent < bands[3] -> Average
                else -> High
            }
        }
    }
}

enum class BmiCategory(val label: String) {
    Under("Underweight"), Healthy("Healthy"), Over("Overweight"), Obese("Obese");

    companion object {
        fun of(bmi: Double): BmiCategory = when {
            bmi < 18.5 -> Under
            bmi < 25 -> Healthy
            bmi < 30 -> Over
            else -> Obese
        }
    }
}

/** How many calories a day to reach the goal: maintenance (BMR × activity) plus or minus what the
 *  change needs (≈7,700 kcal per kg), never below a safe floor. */
data class CaloriePlan(
    val maintenance: Double,
    val daily: Double,
    val kgPerWeek: Double,          // negative when losing
    val days: Int,
    val targetDate: LocalDate,
    val suggestedDate: Boolean,     // no date set — paced at a sensible rate
    val tooFast: Boolean,           // the floor or the weekly limit kicked in
    val fastestDate: LocalDate?,    // when tooFast: the earliest sensible date
    val usedBodyFat: Boolean,
    val guessedProfile: Boolean,    // age or sex missing from the profile
) {
    companion object { const val KCAL_PER_KG = 7700.0 }
}

/** Kilograms or pounds, following the app's units setting. */
object WeightFormat {
    var metric = true
    val unit: String get() = if (metric) "kg" else "lb"
    fun value(kg: Double): Double = if (metric) kg else kg / 0.453592
    fun kg(displayed: Double): Double = if (metric) displayed else displayed * 0.453592
    fun string(kg: Double): String = String.format(java.util.Locale.US, "%.1f", value(kg))
    /** "+1.2" / "−0.8" in the display unit. */
    fun change(kg: Double): String {
        val v = value(kg)
        if (abs(v) < 0.05) return "0.0"
        return (if (v > 0) "+" else "−") + String.format(java.util.Locale.US, "%.1f", abs(v))
    }
    /** "2,150" — rounded to 10. */
    fun kcal(value: Double): String = java.text.NumberFormat.getIntegerInstance().format((value / 10).roundToLong() * 10)
}

/** The profile facts the sums need. */
data class WeightProfile(val heightCm: Double?, val age: Int?, val gender: String?) {
    val isFemale: Boolean get() = gender?.lowercase() == "female"
}

object WeightMath {
    fun bmi(kg: Double, heightCm: Double?): Double? {
        val h = heightCm?.takeIf { it > 50 } ?: return null
        val m = h / 100
        return kg / (m * m)
    }

    /** The healthy weight range for a height (BMI 18.5–24.9). */
    fun healthyRangeKg(heightCm: Double?): ClosedFloatingPointRange<Double>? {
        val h = heightCm?.takeIf { it > 50 } ?: return null
        val m2 = (h / 100) * (h / 100)
        return (18.5 * m2)..(24.9 * m2)
    }

    /** Calories burned in a day at rest: Katch-McArdle from lean mass when body fat is known (right
     *  for muscular builds), otherwise Mifflin-St Jeor. (kcal, usedBodyFat, guessed) */
    fun bmr(kg: Double, bodyFat: Double?, p: WeightProfile): Triple<Double, Boolean, Boolean>? {
        if (bodyFat != null) return Triple(370 + 21.6 * kg * (1 - bodyFat / 100), true, false)
        val h = p.heightCm?.takeIf { it > 50 } ?: return null
        val sexKnown = p.gender == "male" || p.gender == "female"
        val sex = when (p.gender) { "male" -> 5.0; "female" -> -161.0; else -> -78.0 }
        val years = (p.age ?: 30).toDouble()
        return Triple(10 * kg + 6.25 * h - 5 * years + sex, false, p.age == null || !sexKnown)
    }

    fun caloriePlan(currentKg: Double?, goal: WeightGoal, p: WeightProfile, today: LocalDate = LocalDate.now()): CaloriePlan? {
        val current = currentKg ?: return null
        val target = goal.targetWeightKg ?: return null
        val (bmrKcal, usedBodyFat, guessed) = bmr(current, goal.bodyFatPercent, p) ?: return null
        val maintenance = bmrKcal * ActivityLevel.of(goal.activityLevel).multiplier
        val change = target - current
        val losing = change < 0
        // Sensible limits: lose up to 1% of body weight a week, gain up to 0.5 kg a week.
        val maxPerWeek = if (losing) current * 0.01 else 0.5
        val floor = maxOf(if (p.isFemale) 1200.0 else 1500.0, bmrKcal)
        val maxPerDayKcal = maxOf(0.0,
            if (losing) minOf(maxPerWeek * CaloriePlan.KCAL_PER_KG / 7, maintenance - floor) else maxPerWeek * CaloriePlan.KCAL_PER_KG / 7)
        val fastest = if (maxPerDayKcal > 0)
            today.plusDays(maxOf(1, ceil(abs(change) * CaloriePlan.KCAL_PER_KG / maxPerDayKcal).toLong())) else null

        var suggested = false
        val set = goal.targetDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        var days = if (set != null) ChronoUnit.DAYS.between(today, set).toInt() else {
            // No date: a steady pace (0.5 kg a week down, 0.25 up).
            suggested = true
            ceil(abs(change) / (if (losing) 0.5 else 0.25) * 7).toInt()
        }
        days = maxOf(days, 1)
        if (abs(change) < 0.1) {
            return CaloriePlan(maintenance, maintenance, 0.0, 0, today, false, false, null, usedBodyFat, guessed)
        }
        var perDay = change * CaloriePlan.KCAL_PER_KG / days
        val tooFast = abs(perDay) > maxPerDayKcal + 1
        if (tooFast) perDay = if (losing) -maxPerDayKcal else maxPerDayKcal
        return CaloriePlan(maintenance, maintenance + perDay, perDay * 7 / CaloriePlan.KCAL_PER_KG, days, today.plusDays(days.toLong()),
            suggested, tooFast, if (tooFast) fastest else null, usedBodyFat, guessed)
    }

    /** Change over the last `days` days (from the last weigh-in at or before the start of the window). */
    fun change(entries: List<WeightEntry>, days: Int): Double? {
        val latest = entries.lastOrNull() ?: return null
        if (entries.size < 2) return null
        val start = LocalDate.parse(latest.date).minusDays(days.toLong()).toString()
        val base = entries.lastOrNull { it.date <= start } ?: entries.first()
        if (base.date == latest.date) return null
        return latest.weightKg - base.weightKg
    }
}
