package com.vasilisneo.trackstar.ui.screens.main.workout

import com.vasilisneo.trackstar.ui.screens.main.workout.HomeWidget.*
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayoutTest {
    private val all: (HomeWidget) -> Boolean = { true }

    @Test fun parseKeepsEveryWidgetOnce() {
        val l = HomeLayout.parse("diet|diet,steps|workout,steps|bogus")
        assertEquals(HomeWidget.entries.toSet(), l.rows.flatten().toSet())
        assertEquals(HomeWidget.entries.size, l.rows.flatten().size)
        // diet can't be halved, so diet / steps split; workout is always alone.
        assertEquals(listOf(Diet), l.rows[0])
        assertEquals(listOf(Steps), l.rows[1])
        assertEquals(listOf(Workout), l.rows[2])
    }

    @Test fun emptyIsDefault() {
        assertEquals(HomeLayout.default, HomeLayout.parse(""))
        assertEquals("workout|steps,activity|slopes|hiking|cardio|activities|book|diet|weight|sleep", HomeLayout.default.raw)
    }

    @Test fun moveAboveAndBelow() {
        val l = HomeLayout.default.move(Diet, Workout, HomeDropZone.Above, all)
        assertEquals(listOf(Diet), l.rows[0])
        assertEquals(listOf(Workout), l.rows[1])
        val m = l.move(Diet, Book, HomeDropZone.Below, all)
        assertEquals(m.rowIndex(Book)!! + 1, m.rowIndex(Diet))
    }

    @Test fun draggingOutOfAPairLeavesPartnerAlone() {
        val l = HomeLayout.default.move(Steps, Workout, HomeDropZone.Above, all)
        assertEquals(listOf(Steps), l.rows[0])
        assertEquals(listOf(Activity), l.rows[l.rowIndex(Activity)!!])
    }

    @Test fun pairingAndSwapping() {
        val l = HomeLayout.default.move(Book, Slopes, HomeDropZone.Left, all)
        assertEquals(listOf(Book, Slopes), l.rows[l.rowIndex(Slopes)!!])
        val s = l.move(Book, Slopes, HomeDropZone.Right, all)
        assertEquals(listOf(Slopes, Book), s.rows[s.rowIndex(Slopes)!!])
    }

    @Test fun cannotPairWithVisiblePartnerButHiddenOneMovesBelow() {
        // Activity's partner (steps) is showing: no pairing → goes in its own row.
        val a = HomeLayout.default.move(Book, Activity, HomeDropZone.Left, all)
        assertEquals(listOf(Steps, Activity), a.rows[a.rowIndex(Activity)!!])
        // Steps hidden: book takes its place, steps moves just below.
        val b = HomeLayout.default.move(Book, Activity, HomeDropZone.Left) { it != Steps }
        val r = b.rowIndex(Activity)!!
        assertEquals(listOf(Book, Activity), b.rows[r])
        assertEquals(listOf(Steps), b.rows[r + 1])
    }

    @Test fun fixedSizeWidgetsNeverPair() {
        val l = HomeLayout.default.move(Workout, Book, HomeDropZone.Left, all)
        assertEquals(listOf(Workout), l.rows[l.rowIndex(Workout)!!])
        assertEquals(listOf(Book), l.rows[l.rowIndex(Book)!!])
    }

    @Test fun dietCanGoHalfWidth() {
        val l = HomeLayout.default.move(Weight, Diet, HomeDropZone.Right, all)
        assertEquals(listOf(Diet, Weight), l.rows[l.rowIndex(Diet)!!])
    }
}
