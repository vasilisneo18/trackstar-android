package com.vasilisneo.trackstar.data.activity

import com.google.android.gms.maps.model.LatLng
import com.vasilisneo.trackstar.data.api.RecordedActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityAnalyzerTest {

    /** A point every 5 s; `speed(i)` in m/s for the step into point i. */
    private fun recording(type: ActivityType, n: Int, speed: (Int) -> Double): Pair<RecordedActivity, RecordingTrace> {
        val points = ArrayList<RecordingTrace.Point>()
        val speeds = ArrayList<RecordingTrace.Speed>()
        var d = 0.0
        for (i in 0 until n) {
            if (i > 0) d += speed(i) * 5
            points.add(RecordingTrace.Point(i * 5.0, i * 5.0, d, 10.0))
            speeds.add(RecordingTrace.Speed(i * 5.0, speed(i)))
        }
        val route = points.map { LatLng(35.0 + it.d / 111_000, 33.0) }
        val activity = RecordedActivity(
            clientId = "a", type = type.raw, date = "2026-12-06", startedAt = 1_000_000L,
            endedAt = 1_000_000L + (n - 1) * 5000L, movingSeconds = (n - 1) * 5, elapsedSeconds = (n - 1) * 5,
            distanceMeters = d, elevationGainMeters = 0.0, polyline = Polyline.encode(route),
        )
        return activity to RecordingTrace(activity.startedAt, points, speeds, emptyList())
    }

    @Test
    fun steadyWalkHasNoSuggestion() {
        val (a, t) = recording(ActivityType.Walk, 200) { 1.4 }
        assertNull(ActivityAnalyzer.analyze(a, t))
    }

    @Test
    fun driveAtTheEndIsFoundAndCutOff() {
        // 10 min walking, then 5 min at 15 m/s.
        val (a, t) = recording(ActivityType.Walk, 180) { if (it < 120) 1.4 else 15.0 }
        val s = ActivityAnalyzer.analyze(a, t)
        assertNotNull(s)
        assertTrue(s!!.isDrive)
        val kept = ActivityEditor.trimmed(a, t, s.cutIndex)
        assertTrue(kept.distanceMeters < 1000)
        assertEquals(a.clientId, kept.clientId)
        assertEquals(s.cutIndex + 1, kept.coordinates.size)
    }

    @Test
    fun walkThenRunIsSplitInTwo() {
        // 8 min walking, then 8 min running.
        val (a, t) = recording(ActivityType.Walk, 193) { if (it <= 96) 1.4 else 3.2 }
        val s = ActivityAnalyzer.analyze(a, t)
        assertNotNull(s)
        assertEquals(ActivitySuggestion.CHANGE, s!!.kind)
        assertEquals("walk", s.firstType)
        assertEquals("run", s.secondType)
        val (first, second) = ActivityEditor.split(a, t, s.cutIndex, ActivityType.Walk, ActivityType.Run)
        assertEquals(a.distanceMeters, first.distanceMeters + second.distanceMeters, 0.01)
        assertEquals(a.movingSeconds, first.movingSeconds + second.movingSeconds)
        assertTrue(second.clientId != a.clientId)
        assertEquals("run", second.type)
    }
}
