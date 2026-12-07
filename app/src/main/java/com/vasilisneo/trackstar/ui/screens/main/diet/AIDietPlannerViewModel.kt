package com.vasilisneo.trackstar.ui.screens.main.diet

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vasilisneo.trackstar.data.api.DietMeal
import com.vasilisneo.trackstar.data.api.DietPlanDay
import com.vasilisneo.trackstar.data.api.DietPlanInput
import com.vasilisneo.trackstar.data.api.FoodItem
import com.vasilisneo.trackstar.data.api.WeeklyDietPlanDto
import com.vasilisneo.trackstar.data.auth.ApiResult
import com.vasilisneo.trackstar.data.workout.AiRepository
import com.vasilisneo.trackstar.data.workout.DietRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID

// Fixed option lists, matching the fields the diet-generation prompt understands (iOS's
// AIDietPlannerSheet). Foods are picked from the swipe decks (FoodSwipeDeck.kt).
val AiTrainingTypes = listOf("Strength Training", "Bodybuilding", "Powerlifting", "CrossFit", "Running", "Cycling", "Team Sports", "General Fitness")
val AiRestrictions = listOf("Vegetarian", "Vegan", "Pescatarian", "Gluten-Free", "Dairy-Free", "Nut-Free", "Halal", "Kosher", "Keto", "Low-Carb")
val AiCuisines = listOf("No preference", "Mediterranean", "Asian", "Italian", "Mexican", "Indian", "American", "Middle Eastern")

private val DayOrder = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
// The diet plan is keyed by full weekday names ("Monday".."Sunday") to match DietViewModel/getDiet.
private val DayDisplayName = mapOf(
    "monday" to "Monday", "tuesday" to "Tuesday", "wednesday" to "Wednesday", "thursday" to "Thursday",
    "friday" to "Friday", "saturday" to "Saturday", "sunday" to "Sunday",
)

// Wizard (body goal, training, a swipe deck per food group, then restrictions / cuisine / notes) that calls
// the same backend Claude diet endpoint iOS uses, then previews the 7-day plan before applying it
// to the user's weekly diet (replacing it, like iOS's onApply). Mirrors AIWorkoutPlannerViewModel.
class AIDietPlannerViewModel {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val aiRepository = AiRepository()
    private val dietRepository = DietRepository()

    var step by mutableStateOf(0)
        private set
    val foodGroups = FoodGroup.all
    /** Body goal, training, a deck per food group, then restrictions / cuisine / notes. */
    val totalSteps = 3 + foodGroups.size
    fun foodGroup(at: Int): FoodGroup? = foodGroups.getOrNull(at - 2)

    var currentWeightKg by mutableStateOf(80)
    var targetWeightKg by mutableStateOf(75)
    var timelineWeeks by mutableStateOf(12)
    var trainingDaysPerWeek by mutableStateOf(4)
    var trainingType by mutableStateOf(AiTrainingTypes.first())
    var mealsPerDay by mutableStateOf(4)
    // The food decks: where each group's deck is up to, what was swiped which way, and anything
    // typed in under it.
    var deckPosition by mutableStateOf<Map<String, Int>>(emptyMap())
    var likedFoods by mutableStateOf<Map<String, List<String>>>(emptyMap())
    var dislikedFoods by mutableStateOf<List<String>>(emptyList())
    var extraFoods by mutableStateOf<Map<String, String>>(emptyMap())

    /** Tailor the diet to the workout plan (the fullest of this week and the three before it). */
    var includeWorkoutPlan by mutableStateOf(false)
        private set
    var loadingWorkoutPlan by mutableStateOf(false)
        private set
    var workoutTrainingDays by mutableStateOf(0)
        private set
    var workoutExercises by mutableStateOf(0)
        private set
    /** Monday of the week the summary came from. */
    var workoutWeekStart by mutableStateOf<java.time.LocalDate?>(null)
        private set
    private var workoutPlanSummary: String? = null
    var restrictions by mutableStateOf<Set<String>>(emptySet())
        private set
    var cuisine by mutableStateOf(AiCuisines.first())
    var additionalNotes by mutableStateOf("")

    var isCheckingUsage by mutableStateOf(true)
        private set
    var limitReached by mutableStateOf(false)
        private set
    var usageUsed by mutableStateOf(0)
        private set
    var usageLimit by mutableStateOf(6)
        private set

    var isGenerating by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var generatedDays by mutableStateOf<Map<String, DietPlanDay>>(emptyMap())
        private set
    var isApplying by mutableStateOf(false)
        private set

    val hasGeneratedPlan: Boolean get() = generatedDays.isNotEmpty()

    init { checkUsage() }

    private fun checkUsage() {
        scope.launch {
            when (val result = aiRepository.getUsage()) {
                is ApiResult.Success -> {
                    val used = result.data.dietGenerationsUsed ?: 0
                    val limit = result.data.monthlyLimit ?: 6
                    usageUsed = used
                    usageLimit = limit
                    limitReached = used >= limit
                }
                is ApiResult.Error -> Unit // don't block the wizard on a failed usage check
            }
            isCheckingUsage = false
        }
    }

    fun toggleWorkoutPlan(on: Boolean) {
        includeWorkoutPlan = on
        workoutPlanSummary = null
        workoutTrainingDays = 0; workoutExercises = 0; workoutWeekStart = null
        if (on) scope.launch { loadWorkoutSummary() }
    }

    /** The workout plan to tailor the diet to: the fullest of this week and the three before it (this
     *  week may be only partly planned so far), the most recent when they tie. */
    private suspend fun loadWorkoutSummary() {
        loadingWorkoutPlan = true
        val planRepository = com.vasilisneo.trackstar.data.workout.PlanRepository()
        var best: Pair<List<com.vasilisneo.trackstar.data.api.PlannedSessionResponse>, java.time.LocalDate>? = null
        var bestCount = 0
        val today = java.time.LocalDate.now()
        for (back in 0L until 4L) {
            val date = today.minusWeeks(back)
            val sessions = (planRepository.getPlan(com.vasilisneo.trackstar.ui.screens.main.workout.weekIdentifierFor(date))
                as? ApiResult.Success)?.data.orEmpty()
            if (sessions.size > bestCount) { best = sessions to date; bestCount = sessions.size }
        }
        loadingWorkoutPlan = false
        if (!includeWorkoutPlan) return   // switched off while loading
        val (sessions, date) = best ?: return
        val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        val byDay = sessions.groupBy { it.day.orEmpty() }
        workoutPlanSummary = days.joinToString("\n") { day ->
            val daySessions = byDay[day].orEmpty()
            if (daySessions.isEmpty()) "$day: Rest"
            else {
                val title = daySessions.first().title.orEmpty()
                val list = daySessions.flatMap { it.exercises.orEmpty() }.joinToString(", ") { ex ->
                    val sets = ex.sets.orEmpty()
                    val f = sets.firstOrNull()?.frequencyValue
                    val amount = when {
                        f?.reps != null -> "${f.reps} reps"
                        f?.duration != null -> f.duration
                        f?.distance != null -> f.distance
                        else -> ""
                    }
                    "${ex.name.orEmpty()} (${sets.size}×$amount)"
                }
                "${if (title.isBlank()) day else "$day ($title)"}: $list"
            }
        }
        workoutTrainingDays = days.count { !byDay[it].isNullOrEmpty() }
        workoutExercises = sessions.sumOf { it.exercises.orEmpty().size }
        workoutWeekStart = date.with(java.time.DayOfWeek.MONDAY)
    }
    fun toggleRestriction(r: String) { restrictions = restrictions.toggle(r) }

    private fun Set<String>.toggle(v: String) = if (contains(v)) this - v else this + v

    fun goNext() { if (step < totalSteps - 1) step++ }
    fun goBack() { if (step > 0) step-- }

    fun generate() {
        if (isGenerating) return
        isGenerating = true
        errorMessage = null
        scope.launch {
            val input = DietPlanInput(
                currentWeightKg = currentWeightKg,
                targetWeightKg = targetWeightKg,
                timelineWeeks = timelineWeeks,
                trainingDaysPerWeek = trainingDaysPerWeek,
                trainingType = trainingType,
                mealsPerDay = mealsPerDay,
                breakfastFoods = emptyList(),
                lunchFoods = emptyList(),
                dinnerFoods = emptyList(),
                snackFoods = emptyList(),
                selectedRestrictions = restrictions.toList(),
                cuisinePreference = if (cuisine == AiCuisines.first()) "" else cuisine,
                additionalNotes = additionalNotes,
                // The swiped foods (plus anything typed under each deck) by group, and the ones swiped away.
                likedFoods = foodGroups.mapNotNull { g ->
                    val typed = extraFoods[g.id].orEmpty().split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                    val foods = likedFoods[g.id].orEmpty() + typed
                    if (foods.isEmpty()) null else g.id to foods
                }.toMap(),
                dislikedFoods = dislikedFoods,
                workoutPlanSummary = if (includeWorkoutPlan) workoutPlanSummary else null,
            )
            when (val result = aiRepository.generateDietPlan(input)) {
                is ApiResult.Success -> generatedDays = result.data.days.orEmpty()
                is ApiResult.Error -> {
                    errorMessage = result.message
                    if (result.message.contains("limit", ignoreCase = true) || result.message.contains("quota", ignoreCase = true)) {
                        limitReached = true
                    }
                }
            }
            isGenerating = false
        }
    }

    fun mealCount(day: String): Int = generatedDays[day]?.meals?.size ?: 0

    // Replaces the whole weekly diet with the generated plan (matching iOS's onApply).
    fun apply(onDone: (Boolean) -> Unit) {
        if (isApplying) return
        isApplying = true
        scope.launch {
            val week = weekFrom(generatedDays)
            when (dietRepository.saveDiet(WeeklyDietPlanDto(week))) {
                is ApiResult.Success -> onDone(true)
                is ApiResult.Error -> onDone(false)
            }
            isApplying = false
        }
    }

    fun dispose() { scope.cancel() }
}

/** The AI's days ("monday"…) as the diet plan's ("Monday"…), days without meals left out. */
internal fun weekFrom(days: Map<String, DietPlanDay>): Map<String, List<DietMeal>> {
    val week = mutableMapOf<String, List<DietMeal>>()
    for (day in DayOrder) {
        val meals = days[day]?.meals.orEmpty().map { it.toDietMeal() }
        if (meals.isNotEmpty()) week[DayDisplayName[day] ?: continue] = meals
    }
    return week
}

/** An AI meal; its type (breakfast … supper, lowercase) as one of the eight, else a Snack. */
private fun com.vasilisneo.trackstar.data.api.DietPlanMeal.toDietMeal(): DietMeal = DietMeal(
    id = UUID.randomUUID().toString(),
    type = "Snack",
    name = name ?: "",
    foods = foods.orEmpty().map { food ->
        FoodItem(
            id = UUID.randomUUID().toString(),
            name = food.name ?: "",
            amount = food.amount ?: "",
            calories = food.calories ?: 0,
            protein = (food.protein ?: 0).toDouble(),
            carbs = (food.carbs ?: 0).toDouble(),
            fat = (food.fat ?: 0).toDouble(),
        )
    },
    notes = notes ?: "",
).withType(MealType.entries.firstOrNull { it.label.equals(type, ignoreCase = true) } ?: MealType.SNACK)
