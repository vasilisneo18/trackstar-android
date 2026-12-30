package com.vasilisneo.trackstar.ui.screens.main.workout

// The order of the Home widgets, set by dragging them in Rearrange mode (ports iOS HomeLayout.swift).
// Home is a list of rows; a row holds one full-width widget or two side by side (each half width).
// Today's workout and the day's activities keep their size: they always have a row to themselves.
// Stored on the phone as "workout|steps,activity|slopes|…" (pref "homeLayout").
// The layout and drag-and-drop are generic (WidgetLayout), so the coach tab's widgets use them too.

/** A widget that can be laid out in rows and rearranged. */
interface LayoutWidget {
    val key: String
    /** Can sit half width beside another widget. */
    val resizable: Boolean
}

enum class HomeWidget(override val key: String) : LayoutWidget {
    Workout("workout"), Steps("steps"), Activity("activity"), Activities("activities"), Slopes("slopes"),
    Hiking("hiking"), Cardio("cardio"), Book("book"), Diet("diet"), Weight("weight"), Sleep("sleep");

    override val resizable: Boolean get() = this != Workout && this != Activities

    companion object {
        fun of(key: String): HomeWidget? = entries.firstOrNull { it.key == key }
    }
}

/** Where a dragged widget lands relative to the one it's dropped on. */
enum class HomeDropZone { Above, Below, Left, Right }

/** Rows of widgets; [all] is every widget there is, so new ones join at the end. */
data class WidgetLayout<W : LayoutWidget>(val rows: List<List<W>>, private val all: List<W>) {

    val raw: String get() = rows.joinToString("|") { row -> row.joinToString(",") { it.key } }

    fun rowIndex(of: W): Int? = rows.indexOfFirst { of in it }.takeIf { it >= 0 }

    /** Whether `dragged` can go beside `target`: both can be halved and the target is alone in its
     *  row on screen (its partner, if any, isn't showing) — or they already share the row (a swap). */
    fun canPair(dragged: W, target: W, isVisible: (W) -> Boolean): Boolean {
        if (dragged == target || !dragged.resizable || !target.resizable) return false
        val r = rowIndex(target) ?: return false
        if (dragged in rows[r]) return true
        return rows[r].none { it != target && isVisible(it) }
    }

    /** Moves `widget` next to `target`. Beside it, the two share a row; above / below, it gets a row
     *  of its own — so a widget dragged out of a pair leaves its partner full width again. */
    fun move(widget: W, target: W, zone: HomeDropZone, isVisible: (W) -> Boolean): WidgetLayout<W> {
        if (widget == target) return this
        val targetRow = rowIndex(target) ?: return this
        val pairing = (zone == HomeDropZone.Left || zone == HomeDropZone.Right) && canPair(widget, target, isVisible)
        val out = rows.map { it.toMutableList() }.toMutableList()

        // Already side by side: just swap them.
        if (pairing && widget in out[targetRow]) {
            out[targetRow] = if (zone == HomeDropZone.Left) mutableListOf(widget, target) else mutableListOf(target, widget)
            return copy(rows = out)
        }
        // Take it out of where it was.
        rowIndex(widget)?.let { from ->
            out[from].remove(widget)
            if (out[from].isEmpty()) out.removeAt(from)
        }
        var r = out.indexOfFirst { target in it }.takeIf { it >= 0 } ?: return this
        if (pairing) {
            // A hidden partner gives up its place and moves just below.
            val hidden = out[r].filter { it != target }
            out[r] = if (zone == HomeDropZone.Left) mutableListOf(widget, target) else mutableListOf(target, widget)
            hidden.reversed().forEach { out.add(r + 1, mutableListOf(it)) }
        } else {
            if (zone == HomeDropZone.Below || zone == HomeDropZone.Right) r += 1
            out.add(r, mutableListOf(widget))
        }
        return normalized(out, all)
    }

    companion object {
        fun <W : LayoutWidget> parse(raw: String, all: List<W>, defaults: List<List<W>>): WidgetLayout<W> {
            val rows = raw.split("|").map { row -> row.split(",").mapNotNull { k -> all.firstOrNull { it.key == k } } }.filter { it.isNotEmpty() }
            return normalized(rows.ifEmpty { defaults }, all)
        }

        /** Every widget exactly once (new ones go at the end), at most two to a row, and the
         *  fixed-size ones alone in theirs. */
        fun <W : LayoutWidget> normalized(rows: List<List<W>>, all: List<W>): WidgetLayout<W> {
            val seen = mutableSetOf<W>()
            val out = mutableListOf<List<W>>()
            for (row in rows) {
                val members = row.filter { seen.add(it) }
                if (members.size == 2 && members.all { it.resizable }) out.add(members)
                else members.forEach { out.add(listOf(it)) }
            }
            all.filter { it !in seen }.forEach { out.add(listOf(it)) }
            return WidgetLayout(out, all)
        }
    }
}

/** Home's layout: its widgets and the order a new user starts with. */
object HomeLayout {
    val defaultRows: List<List<HomeWidget>> = listOf(
        listOf(HomeWidget.Workout), listOf(HomeWidget.Steps, HomeWidget.Activity), listOf(HomeWidget.Slopes),
        listOf(HomeWidget.Hiking), listOf(HomeWidget.Cardio), listOf(HomeWidget.Activities), listOf(HomeWidget.Book),
        listOf(HomeWidget.Diet), listOf(HomeWidget.Weight), listOf(HomeWidget.Sleep),
    )

    val default: WidgetLayout<HomeWidget> get() = normalized(defaultRows)

    fun parse(raw: String): WidgetLayout<HomeWidget> = WidgetLayout.parse(raw, HomeWidget.entries, defaultRows)

    fun normalized(rows: List<List<HomeWidget>>): WidgetLayout<HomeWidget> = WidgetLayout.normalized(rows, HomeWidget.entries)
}
