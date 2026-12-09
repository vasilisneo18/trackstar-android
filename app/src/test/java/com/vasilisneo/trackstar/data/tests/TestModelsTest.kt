package com.vasilisneo.trackstar.data.tests

import com.vasilisneo.trackstar.ui.screens.main.coach.CoachWidget
import com.vasilisneo.trackstar.ui.screens.main.workout.HomeDropZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TestModelsTest {

    @Test fun oneRepMaxMatchesTheServer() {
        assertEquals(100.0, TestMath.estimateOneRepMax(100.0, 1), 0.0)
        assertEquals(116.5, TestMath.estimateOneRepMax(100.0, 5), 0.0)
        assertEquals(80.0, TestMath.estimateOneRepMax(60.0, 10), 0.0)
    }

    @Test fun formats() {
        assertEquals("102.5 kg", TestMeasure.WEIGHT.format(102.5, metric = true))
        assertEquals("220.5 lb", TestMeasure.WEIGHT.format(100.0, metric = false))
        assertEquals("21:30", TestMeasure.TIME.format(1290.0))
        assertEquals("1:02:03", TestMeasure.TIME.format(3723.0))
        assertEquals("5.2 km", TestMeasure.DISTANCE.format(5200.0))
        assertEquals("800 m", TestMeasure.DISTANCE.format(800.0))
    }

    @Test fun changeReadsPlusWhenBetter() {
        TestUnits.metric = true
        assertEquals("+5 kg" to true, TestMeasure.WEIGHT.change(100.0, 105.0, higherIsBetter = true))
        // A faster run: lower is better, so 20 s quicker is "+".
        assertEquals("+0:20" to true, TestMeasure.TIME.change(1300.0, 1280.0, higherIsBetter = false))
        assertEquals("−0:20" to false, TestMeasure.TIME.change(1280.0, 1300.0, higherIsBetter = false))
        assertNull(TestMeasure.REPS.change(10.0, 10.0, higherIsBetter = true))
    }

    @Test fun coachLayoutDefaultsAndPairsTheTools() {
        val l = CoachWidget.parse("")
        assertEquals("templates,checkIns|booking|attention|teamWeek|tests", l.raw)
        // Booking can't share a row; dropping it beside Tests puts it above / below instead.
        val m = l.move(CoachWidget.Booking, CoachWidget.Tests, HomeDropZone.Left) { true }
        assertTrue(m.rows.all { it.size == 1 || it.all { w -> w.resizable } })
        val n = l.move(CoachWidget.Tests, CoachWidget.Templates, HomeDropZone.Above) { true }
        assertEquals(listOf(CoachWidget.Tests), n.rows.first())
    }
}
