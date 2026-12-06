package com.vasilisneo.trackstar.data.api

// Food search for adding meals (GET /api/foods/search, /api/foods/barcode/{code}): Trackstar's
// ingredient list and packaged products from Open Food Facts, all per 100 g. iOS: FoodSearch.swift.

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface FoodApi {
    @GET("foods/search")
    suspend fun search(@Query("q") q: String): Response<FoodSearchResponse>

    /** 404 when the product isn't known. */
    @GET("foods/barcode/{code}")
    suspend fun barcode(@Path("code") code: String): Response<FoodResult>
}

data class FoodSearchResponse(val foods: List<FoodResult>?)

object FoodSearch {
    /** Foods matching the words (null when it couldn't search — offline, or a server error). */
    suspend fun search(query: String): List<FoodResult>? {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val response = runCatching { NetworkClient.foodApi.search(q.take(80)) }.getOrNull()
        return if (response?.isSuccessful == true) response.body()?.foods.orEmpty() else null
    }

    /** The product with this barcode; null when it isn't known (or couldn't be looked up). */
    suspend fun barcode(code: String): FoodResult? {
        val response = runCatching { NetworkClient.foodApi.barcode(code) }.getOrNull()
        return if (response?.isSuccessful == true) response.body() else null
    }
}

/** "large" egg → 50 g: how much one of something weighs. */
data class FoodPortion(val label: String, val grams: Double)

/** How much of a food was had: grams, and the portion it was given in ("3 × large"). */
data class FoodAmount(val grams: Double, val portion: String? = null, val count: Double? = null)

/** One food from search, nutrients per 100 g. */
data class FoodResult(
    val id: String,
    val name: String,
    val brand: String? = null,
    /** "trackstar" (our ingredient list; "usda" before) | "off" (a product). */
    val source: String? = null,
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val servingGrams: Double? = null,
    val servingLabel: String? = null,
    val barcode: String? = null,
    val portions: List<FoodPortion>? = null,
) {
    /** Portions to count in. When the food can be counted (a large egg, a slice) the spoon and cup
     *  measures are left out; otherwise they're what there is (a cup of rice). An older server only
     *  sends the serving. */
    val allPortions: List<FoodPortion>
        get() {
            val list = portions
            if (list.isNullOrEmpty()) return servingGrams?.let { listOf(FoodPortion("serving", it)) } ?: emptyList()
            val counted = list.filterNot { isMeasure(it.label) }
            return counted.ifEmpty { list.take(3) }
        }

    val displayName: String
        get() = if (brand.isNullOrBlank() || name.contains(brand, ignoreCase = true)) name else "$name · $brand"

    private fun isMeasure(label: String): Boolean {
        val l = label.lowercase()
        return listOf("cup", "tbsp", "tablespoon", "tsp", "teaspoon", "oz", "ml", "lb", "pint", "quart").any { l.contains(it) }
    }
}

object FoodMath {
    fun round1(v: Double): Double = Math.round(v * 10) / 10.0
    /** "150", "12.5" */
    fun format(v: Double): String =
        if (v == Math.floor(v) && !v.isInfinite()) "${v.toLong()}" else String.format(java.util.Locale.US, "%.1f", v)
    fun number(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()
}

/** An amount of a searched food, its numbers worked out from the per-100 g values. */
fun FoodItem.Companion.of(food: FoodResult, amount: FoodAmount, id: String = java.util.UUID.randomUUID().toString()): FoodItem =
    FoodItem(
        id = id, name = food.displayName,
        per100 = FoodItem.Per100(food.kcal, food.protein, food.carbs, food.fat),
        servingGrams = food.servingGrams, servingLabel = food.servingLabel,
        portions = food.allPortions.ifEmpty { null },
    ).withAmount(amount)

/** The amount it was had in (100 g when it wasn't searched). */
val FoodItem.currentAmount: FoodAmount get() = FoodAmount(grams ?: 100.0, portionLabel, portionCount)

/** A new amount ("3 large (150 g)" or "150 g"), numbers recalculated. Only for searched foods. */
fun FoodItem.withAmount(a: FoodAmount): FoodItem {
    val p = per100 ?: return this
    val f = a.grams / 100
    val label = if (a.portion != null && a.count != null) "${FoodMath.format(a.count)} ${a.portion} (${FoodMath.format(a.grams)} g)"
        else "${FoodMath.format(a.grams)} g"
    return copy(
        grams = a.grams, amount = label,
        calories = Math.round(p.kcal * f).toInt(),
        protein = FoodMath.round1(p.protein * f), carbs = FoodMath.round1(p.carbs * f), fat = FoodMath.round1(p.fat * f),
        portionLabel = a.portion, portionCount = a.count,
    )
}

/** A searched food already in a meal, as a search result again (to change its amount). */
val FoodItem.asFoodResult: FoodResult?
    get() {
        val p = per100 ?: return null
        return FoodResult(id = id, name = name, source = "usda", kcal = p.kcal, protein = p.protein, carbs = p.carbs, fat = p.fat,
            servingGrams = servingGrams, servingLabel = servingLabel, portions = portions)
    }
