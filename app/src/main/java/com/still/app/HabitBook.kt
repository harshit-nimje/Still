package com.still.app

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Your habits, in the same SharedPreferences file as everything else. The rules are in [Habits]; this holds the
 * state, so the page reacts when it changes. Habits live on their own: the midnight wipe of today's list never
 * touches them.
 */
object HabitBook {
    var list by mutableStateOf<List<Habit>>(emptyList())
        private set

    private var prefs: SharedPreferences? = null

    fun init(app: Application) {
        val p = app.getSharedPreferences("still", Context.MODE_PRIVATE)
        prefs = p
        list = Habits.decode(p.getString("habits", null))
    }

    /** False when the name is empty or there are already as many as the page holds. */
    fun add(name: String, kind: HabitKind, today: Long): Boolean {
        val clean = Habits.clean(name) ?: return false
        if (list.size >= Habits.MAX) return false
        val id = (list.maxOfOrNull { it.id } ?: 0L) + 1
        change { it + Habit(id, clean, kind, today) }
        return true
    }

    /** Done (BUILD) or slipped (QUIT) today. */
    fun mark(id: Long, day: Long) = change { l -> l.map { if (it.id == id) Habits.mark(it, day) else it } }

    /** Take today's mark back. */
    fun unmark(id: Long, day: Long) = change { l -> l.map { if (it.id == id) Habits.unmark(it, day) else it } }

    /** Gone, streak and all. The only way to change what kind a habit is. */
    fun delete(id: Long) = change { l -> l.filterNot { it.id == id } }

    private fun change(f: (List<Habit>) -> List<Habit>) {
        list = f(list)
        prefs?.edit()?.putString("habits", Habits.encode(list))?.apply()
    }
}
