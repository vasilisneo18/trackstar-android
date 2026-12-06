package com.vasilisneo.trackstar.data.activity

// Activity types, formatting and the encoded-polyline codec — mirrors iOS's Model/Activity.swift.

import com.google.android.gms.maps.model.LatLng
import com.vasilisneo.trackstar.data.api.RecordedActivity
import com.vasilisneo.trackstar.ui.i18n.tr
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

enum class ActivityType(val raw: String, val label: String) {
    Run("run", "Run"), Walk("walk", "Walk"), Hike("hike", "Hike"), Ride("ride", "Ride"),
    Ski("ski", "Ski"), Snowboard("snowboard", "Snowboard"),
    /** Gym machines, recorded from the Cardio card (always indoors). */
    Row("row", "Row"), Elliptical("elliptical", "Elliptical"), Stairs("stairs", "Stair climb");

    val isSlope: Boolean get() = this == Ski || this == Snowboard
    /** Only ever on a machine. */
    val isMachine: Boolean get() = this == Row || this == Elliptical || this == Stairs
    /** Indoors, the step counter gives the distance (treadmill) or just the steps (elliptical, stairs);
     *  a bike or rower has no steps — its distance can be typed in from the machine afterwards. */
    val indoorCountsSteps: Boolean get() = this == Run || this == Walk || this == Elliptical || this == Stairs
    val indoorDistanceFromSteps: Boolean get() = this == Run || this == Walk
    /** What the machine is called ("Treadmill", "Indoor bike"…). */
    val machineName: String get() = when (this) {
        Run, Walk -> "Treadmill"; Ride -> "Indoor bike"; Row -> "Rowing machine"
        Elliptical -> "Elliptical"; Stairs -> "Stair climber"; else -> "Indoor"
    }
    /** The Cardio list's name for it. */
    val cardioTitle: String get() = when (this) {
        Run -> "Treadmill run"; Walk -> "Treadmill walk"; else -> machineName
    }
    /** Runs, walks and hikes read naturally as pace (min/km); rides and slopes as speed (km/h). */
    val usesPace: Boolean get() = this == Run || this == Walk || this == Hike
    /** On foot — steps are read from Health Connect for these. */
    val countsSteps: Boolean get() = this == Run || this == Walk || this == Hike || this == Elliptical || this == Stairs

    companion object {
        val everyday = listOf(Run, Walk, Hike, Ride)
        val slopes = listOf(Ski, Snowboard)
        /** Recorded indoors from the Cardio card: treadmill run / walk, bike, rower, elliptical, stair climber. */
        val cardio = listOf(Run, Walk, Ride, Row, Elliptical, Stairs)
        fun of(raw: String?): ActivityType = entries.firstOrNull { it.raw == raw } ?: Run
    }
}

val RecordedActivity.activityType: ActivityType get() = ActivityType.of(type)
val RecordedActivity.coordinates: List<LatLng> get() = Polyline.decode(polyline)
/** On a machine from the Cardio card (treadmill, bike, rower…): no route. */
val RecordedActivity.isIndoor: Boolean get() = indoor == true || activityType.isMachine

/** Seconds per km, null when there's no meaningful distance yet. */
val RecordedActivity.paceSecondsPerKm: Double?
    get() = if (distanceMeters >= 50) movingSeconds / (distanceMeters / 1000) else null

val RecordedActivity.speedKmh: Double
    get() = if (movingSeconds > 0) (distanceMeters / 1000) / (movingSeconds / 3600.0) else 0.0

/** Default title: "Morning Run", "Ski day"… */
val RecordedActivity.displayTitle: String
    get() = title?.takeIf { it.isNotBlank() } ?: ActivityFormat.defaultTitle(activityType, startedAt, isIndoor)

object ActivityFormat {
    fun distance(meters: Double): String {
        val km = meters / 1000
        return if (km >= 100) String.format(Locale.US, "%.0f", km) else String.format(Locale.US, "%.2f", km)
    }

    fun pace(secondsPerKm: Double?): String {
        val s = secondsPerKm ?: return "–:––"
        if (!s.isFinite() || s <= 0 || s >= 3600) return "–:––"
        val total = s.roundToInt()
        return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
    }

    fun speed(kmh: Double): String = String.format(Locale.US, "%.1f", kmh)

    fun duration(seconds: Int): String {
        val h = seconds / 3600; val m = (seconds % 3600) / 60; val s = seconds % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
    }

    /** "Wednesday, 18 November · 07:12 – 07:48" — the day plus start and finish times. */
    fun dayAndTimes(a: RecordedActivity): String {
        val locale = com.vasilisneo.trackstar.ui.i18n.I18n.locale
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(a.startedAt).atZone(zone)
        val end = Instant.ofEpochMilli(a.endedAt).atZone(zone)
        val day = start.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
        val time = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).withLocale(locale)
        return "$day · ${start.format(time)} – ${end.format(time)}"
    }

    /** "8,412" — steps with the locale's grouping. */
    fun steps(n: Int): String = java.text.NumberFormat.getIntegerInstance(com.vasilisneo.trackstar.ui.i18n.I18n.locale).format(n)

    /** Steps per minute of moving time. */
    fun cadence(steps: Int, movingSeconds: Int): String? =
        if (movingSeconds >= 60) String.format(Locale.US, "%.0f", steps / (movingSeconds / 60.0)) else null

    fun defaultTitle(type: ActivityType, startedAt: Long, indoor: Boolean = false): String {
        if (type.isSlope) return tr(if (type == ActivityType.Ski) "Ski day" else "Snowboard day")
        if (indoor || type.isMachine) return tr(when (type) {
            ActivityType.Walk -> "Treadmill walk"; ActivityType.Run -> "Treadmill run"; ActivityType.Ride -> "Indoor ride"
            ActivityType.Row -> "Rowing"; ActivityType.Elliptical -> "Elliptical"; else -> "Stair climber"
        })
        val hour = Instant.ofEpochMilli(startedAt).atZone(ZoneId.systemDefault()).hour
        val part = when (hour) {
            in 5..11 -> "Morning"
            in 12..16 -> "Afternoon"
            in 17..21 -> "Evening"
            else -> "Night"
        }
        return tr("$part ${type.label}")
    }

    /** The one number for a card pill: pace for runs / walks, speed for rides, runs for slopes. */
    fun headline(a: RecordedActivity): String {
        a.slopes?.let { return if (it.runCount == 1) tr("1 run") else com.vasilisneo.trackstar.ui.i18n.trf("%s runs", it.runCount) }
        // A machine with no distance: the time.
        if (a.isIndoor && a.distanceMeters < 1) return duration(a.movingSeconds)
        return if (a.activityType.usesPace) "${pace(a.paceSecondsPerKm)} /km" else "${speed(a.speedKmh)} km/h"
    }
}

/** Google encoded polyline (precision 1e5) — same format the backend stores and iOS writes. */
object Polyline {
    fun encode(coords: List<LatLng>): String {
        val sb = StringBuilder()
        var prevLat = 0; var prevLng = 0
        for (c in coords) {
            val lat = (c.latitude * 1e5).roundToInt()
            val lng = (c.longitude * 1e5).roundToInt()
            encodeValue(lat - prevLat, sb)
            encodeValue(lng - prevLng, sb)
            prevLat = lat; prevLng = lng
        }
        return sb.toString()
    }

    private fun encodeValue(value: Int, sb: StringBuilder) {
        var v = if (value < 0) (value shl 1).inv() else (value shl 1)
        while (v >= 0x20) {
            sb.append(((0x20 or (v and 0x1f)) + 63).toChar())
            v = v shr 5
        }
        sb.append((v + 63).toChar())
    }

    fun decode(encoded: String): List<LatLng> {
        val out = ArrayList<LatLng>()
        var index = 0; var lat = 0; var lng = 0
        fun next(): Int? {
            var result = 0; var shift = 0
            while (index < encoded.length) {
                val b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
                if (b < 0x20) return if (result and 1 != 0) (result shr 1).inv() else (result shr 1)
            }
            return null
        }
        while (index < encoded.length) {
            val dLat = next() ?: break
            val dLng = next() ?: break
            lat += dLat; lng += dLng
            out.add(LatLng(lat / 1e5, lng / 1e5))
        }
        return out
    }
}
