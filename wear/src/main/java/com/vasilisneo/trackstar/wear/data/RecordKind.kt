package com.vasilisneo.trackstar.wear.data

import androidx.health.services.client.data.ExerciseType

/** Something the watch can record: an outdoor run, walk or ride, a session on a machine, or a day
 *  on the slopes. iOS: RecordKind in ActivityPickerView.swift. */
data class RecordKind(
    val id: String,
    /** The phone's ActivityType raw value. */
    val type: String,
    val title: String,
    val indoor: Boolean = false,
) {
    val exerciseType: ExerciseType get() = when (id) {
        "treadmillRun" -> ExerciseType.RUNNING_TREADMILL
        "treadmillWalk" -> ExerciseType.WALKING
        "indoorBike" -> ExerciseType.BIKING_STATIONARY
        "rower" -> ExerciseType.ROWING_MACHINE
        "elliptical" -> ExerciseType.ELLIPTICAL
        "stairs" -> ExerciseType.STAIR_CLIMBING_MACHINE
        "walk" -> ExerciseType.WALKING
        "ride" -> ExerciseType.BIKING
        "ski" -> ExerciseType.ALPINE_SKIING
        "snowboard" -> ExerciseType.SNOWBOARDING
        else -> ExerciseType.RUNNING
    }

    /** Distance is measured: outdoors by GPS, on a treadmill by the watch from your steps. */
    val measuresDistance: Boolean get() = !indoor || type == "run" || type == "walk"
    val isSlope: Boolean get() = type == "ski" || type == "snowboard"
    /** Runs and walks show pace; a ride shows speed. */
    val usesPace: Boolean get() = type == "run" || type == "walk"

    companion object {
        val outdoor = listOf(
            RecordKind("run", "run", "Run"),
            RecordKind("walk", "walk", "Walk"),
            RecordKind("ride", "ride", "Ride"),
        )
        /** The phone's Cardio machines, in its order. */
        val machines = listOf(
            RecordKind("treadmillRun", "run", "Treadmill run", indoor = true),
            RecordKind("treadmillWalk", "walk", "Treadmill walk", indoor = true),
            RecordKind("indoorBike", "ride", "Indoor bike", indoor = true),
            RecordKind("rower", "row", "Rowing machine", indoor = true),
            RecordKind("elliptical", "elliptical", "Elliptical", indoor = true),
            RecordKind("stairs", "stairs", "Stair climber", indoor = true),
        )
        val slopes = listOf(
            RecordKind("ski", "ski", "Ski"),
            RecordKind("snowboard", "snowboard", "Snowboard"),
        )
        fun find(id: String): RecordKind? = (outdoor + machines + slopes).firstOrNull { it.id == id }
    }
}
