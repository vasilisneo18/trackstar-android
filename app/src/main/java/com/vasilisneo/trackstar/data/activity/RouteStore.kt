package com.vasilisneo.trackstar.data.activity

// Popular routes built on the server from people's recordings (GET /api/routes): the ones 3 or more
// people have done, plus your own regular ones (done twice or more). Names come from the map (the
// streets the route follows), looked up on the phone and remembered. iOS: RouteStore.swift.

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.google.android.gms.maps.model.LatLng
import com.google.gson.reflect.TypeToken
import com.vasilisneo.trackstar.data.api.ElevationSample
import com.vasilisneo.trackstar.data.api.NetworkClient
import com.vasilisneo.trackstar.ui.i18n.I18n
import com.vasilisneo.trackstar.ui.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

data class PopularRoute(
    val id: String,
    val type: String,
    val polyline: String,
    val distanceMeters: Double,
    /** "loop", "outAndBack" or "oneWay". */
    val shape: String,
    val elevationGainMeters: Double,
    val elevationProfile: List<ElevationSample>?,
    val typicalSeconds: Int?,
    val typicalPaceSecondsPerKm: Double?,
    val recordings: Int,
    val people: Int,
    /** Recordings started in each hour of the day (local to the route). */
    val hours: List<Int>?,
    val centerLat: Double,
    val centerLng: Double,
    /** I've done it. */
    val mine: Boolean,
    val isPublic: Boolean,
    val distanceAwayMeters: Double?,
) {
    val activityType: ActivityType get() = ActivityType.entries.firstOrNull { it.raw == type } ?: ActivityType.Walk
    val coordinates: List<LatLng> get() = Polyline.decode(polyline)

    val shapeLabel: String
        get() = tr(when (shape) { "loop" -> "Loop"; "outAndBack" -> "Out and back"; else -> "One way" })

    /** Under 15 m of climb reads as flat. */
    val isFlat: Boolean get() = elevationGainMeters < 15

    /** The busiest stretch of the day, e.g. "7–8 am", when one stands out. */
    val busiestHours: String?
        get() {
            val h = hours ?: return null
            val top = h.indices.maxByOrNull { h[it] } ?: return null
            if (h[top] <= 0) return null
            return "${hourLabel(top)}–${hourLabel(top + 1)}"
        }

    companion object {
        /** "7 am" / "19:00", in the phone's clock style. */
        fun hourLabel(hour: Int): String {
            val skeleton = android.text.format.DateFormat.getBestDateTimePattern(I18n.locale, "j")
            return java.time.LocalTime.of(hour % 24, 0).format(java.time.format.DateTimeFormatter.ofPattern(skeleton, I18n.locale))
        }
    }
}

data class RoutePlace(val name: String, val area: String?)

object RouteStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _routes = MutableStateFlow<List<PopularRoute>>(emptyList())
    val routes: StateFlow<List<PopularRoute>> = _routes
    private val _hasLoaded = MutableStateFlow(false)
    val hasLoaded: StateFlow<Boolean> = _hasLoaded
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed
    private val _places = MutableStateFlow<Map<String, RoutePlace>>(emptyMap())
    val places: StateFlow<Map<String, RoutePlace>> = _places

    private const val PLACES_KEY = "routePlaces.v4"
    private var appContext: Context? = null
    private var naming = false
    private val toName = ArrayDeque<PopularRoute>()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("trackstar_prefs", Context.MODE_PRIVATE)

    suspend fun refresh(context: Context, near: LatLng?) {
        if (appContext == null) {
            appContext = context.applicationContext
            runCatching {
                prefs(context).getString(PLACES_KEY, null)?.let {
                    _places.value = NetworkClient.gson.fromJson(it, object : TypeToken<Map<String, RoutePlace>>() {}.type)
                }
            }
        }
        val response = runCatching { NetworkClient.activityApi.routes(near?.latitude, near?.longitude) }.getOrNull()
        val list = response?.takeIf { it.isSuccessful }?.body()
        if (list != null) {
            _routes.value = list
            _failed.value = false
            nameMissing(list)
        } else {
            _failed.value = _routes.value.isEmpty()
        }
        _hasLoaded.value = true
    }

    fun reset() {
        _routes.value = emptyList(); _hasLoaded.value = false; _failed.value = false
    }

    fun title(r: PopularRoute, places: Map<String, RoutePlace> = _places.value): String = places[r.id]?.name ?: tr("Route")

    /** The streets the routes follow, one lookup at a time (the geocoder limits how many). */
    private fun nameMissing(list: List<PopularRoute>) {
        list.filter { r -> _places.value[r.id] == null && toName.none { it.id == r.id } }.forEach { toName.addLast(it) }
        val ctx = appContext ?: return
        if (naming || !Geocoder.isPresent()) return
        naming = true
        scope.launch {
            while (toName.isNotEmpty()) {
                val next = toName.removeFirst()
                place(ctx, next)?.let { p ->
                    _places.value = _places.value + (next.id to p)
                    runCatching { prefs(ctx).edit().putString(PLACES_KEY, NetworkClient.gson.toJson(_places.value)).apply() }
                }
            }
            naming = false
        }
    }

    /** Looks up a point about every 200 m along the route (one leg of a there-and-back, at most 8)
     *  and names it after the street it mostly follows, or "A – B" when two streets share it, in the
     *  order they come. The area is the one most of the points are in. */
    private suspend fun place(ctx: Context, route: PopularRoute): RoutePlace? {
        var coords = route.coordinates
        if (coords.size < 2) return null
        if (route.shape == "outAndBack") coords = coords.take(coords.size / 2 + 1)
        val length = if (route.shape == "outAndBack") route.distanceMeters / 2 else route.distanceMeters
        val count = minOf(8, maxOf(3, (length / 200).toInt()))
        val picks = (0 until count).map { k -> coords[minOf(coords.size - 1, (coords.size * (k + 0.5) / count).toInt())] }

        val geocoder = Geocoder(ctx, I18n.locale)
        val streets = mutableListOf<String>()
        val areas = mutableListOf<String>()
        var fallback: String? = null
        for (c in picks) {
            lookUp(geocoder, c)?.let { mark ->
                mark.thoroughfare?.let { streets.add(it) }
                val area = listOfNotNull(mark.subLocality, mark.locality).joinToString(", ")
                if (area.isNotEmpty()) areas.add(area)
                fallback = fallback ?: mark.featureName?.takeUnless { it == mark.thoroughfare || it.any(Char::isDigit) }
                    ?: mark.subLocality ?: mark.locality
            }
            delay(300)
        }
        if (streets.isEmpty() && fallback == null) return null

        // Streets by how much of the route they cover, kept in the order they're reached.
        val order = streets.distinct()
        fun share(street: String) = streets.count { it == street }.toDouble() / streets.size
        // Map data can name one road in two alphabets (Greek on one stretch, Latin on the next). A
        // street written the way the app reads (Greek in Greek, Latin otherwise) that covers a good
        // part of the route wins over a bigger share in the other alphabet.
        val greekApp = I18n.locale.language == "el"
        fun readable(street: String) = street.any { it.code in 0x0370..0x03FF } == greekApp
        val ranked = order.sortedWith { x, y ->
            val a = readable(x) && share(x) >= 0.25; val b = readable(y) && share(y) >= 0.25
            if (a != b) (if (a) -1 else 1) else share(y).compareTo(share(x))
        }
        val top = ranked.firstOrNull()
        val name = when {
            top != null && (share(top) >= 0.6 || (readable(top) && share(top) >= 0.25 &&
                ranked.drop(1).none { readable(it) && share(it) >= 0.25 })) -> top
            ranked.size >= 2 && share(ranked[1]) >= 0.25 -> order.filter { it == ranked[0] || it == ranked[1] }.joinToString(" – ")
            else -> top ?: fallback ?: tr("Route")
        }
        val area = areas.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        return RoutePlace(name, area)
    }

    @Suppress("DEPRECATION")
    private suspend fun lookUp(geocoder: Geocoder, c: LatLng): Address? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocation(c.latitude, c.longitude, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) { if (cont.isActive) cont.resume(addresses.firstOrNull()) }
                    override fun onError(errorMessage: String?) { if (cont.isActive) cont.resume(null) }
                })
            }
        } else withContext(Dispatchers.IO) {
            runCatching { geocoder.getFromLocation(c.latitude, c.longitude, 1)?.firstOrNull() }.getOrNull()
        }

    /** A popular route drawn on the recorder to follow. */
    fun guide(route: PopularRoute): Trail {
        val coords = route.coordinates
        return Trail(id = 0, name = title(route), ref = null, network = null, colour = null,
            lines = listOf(TrailLine(coords.map { it.latitude }, coords.map { it.longitude })))
    }
}
