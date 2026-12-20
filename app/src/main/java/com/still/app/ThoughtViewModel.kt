package com.still.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** One thing on your mind. List order is attention order: first is what you're holding right now. */
data class Thought(
    val id: Long,
    val text: String,
    val later: Boolean = false,
    /** Temperature 0..4: drives how thin or bold the words are. */
    val level: Int = 2,
    /** Minutes you gave yourself; 0 means no timer. */
    val minutes: Int = 0,
    /** Epoch millis when the timer started; 0 when there isn't one. */
    val startedAt: Long = 0L,
)

class ThoughtViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("still", Context.MODE_PRIVATE)

    private val _thoughts = MutableStateFlow(load())
    val thoughts: StateFlow<List<Thought>> = _thoughts.asStateFlow()

    /** Bumps every time a thought is released; the page uses it to bloom. */
    var released by mutableIntStateOf(0)
        private set

    /** Becomes true after the first swipe, so the gesture hint stops showing. */
    var learned by mutableStateOf(prefs.getBoolean("learned", false))
        private set

    /** Same, for the hold-and-drag gesture. */
    var shaped by mutableStateOf(prefs.getBoolean("shaped", false))
        private set

    /** The thought you just wrote, so it can stay put instead of fading in. */
    var freshId by mutableStateOf<Long?>(null)
        private set

    fun add(text: String) {
        val id = (_thoughts.value.maxOfOrNull { it.id } ?: 0L) + 1
        change { it + Thought(id, text) }
        freshId = id
        viewModelScope.launch {
            delay(1500)
            if (freshId == id) freshId = null
        }
    }

    fun edit(id: Long, text: String) =
        change { list -> list.map { if (it.id == id) it.copy(text = text) else it } }

    /** Set temperature and time in one go. A timer starts now unless the same one is already running. */
    fun shape(id: Long, level: Int, minutes: Int) {
        val now = System.currentTimeMillis()
        change { list ->
            list.map {
                if (it.id != id) it else {
                    val stillRunning = it.minutes == minutes && it.startedAt > 0 &&
                        now < it.startedAt + it.minutes * 60_000L
                    it.copy(
                        level = level,
                        minutes = minutes,
                        startedAt = when {
                            minutes <= 0 -> 0L
                            stillRunning -> it.startedAt
                            else -> now
                        },
                    )
                }
            }
        }
        if (!shaped) {
            shaped = true
            prefs.edit().putBoolean("shaped", true).apply()
        }
    }

    /** Bring a thought to the front of your attention. */
    fun focus(id: Long) = change { list ->
        val t = list.firstOrNull { it.id == id } ?: return@change list
        listOf(t) + list.filterNot { it.id == id }
    }

    fun release(id: Long) {
        change { list -> list.filterNot { it.id == id } }
        released++
        learn()
    }

    fun setAside(id: Long) {
        change { list -> list.map { if (it.id == id) it.copy(later = true) else it } }
        learn()
    }

    /** A later thought rejoins the back of the line. */
    fun restore(id: Long) = change { list ->
        val t = list.firstOrNull { it.id == id } ?: return@change list
        list.filterNot { it.id == id } + t.copy(later = false)
    }

    private fun learn() {
        if (learned) return
        learned = true
        prefs.edit().putBoolean("learned", true).apply()
    }

    private fun change(f: (List<Thought>) -> List<Thought>) {
        _thoughts.update(f)
        save(_thoughts.value)
    }

    private fun load(): List<Thought> = Thoughts.decode(prefs.getString("thoughts", null))

    private fun save(list: List<Thought>) {
        prefs.edit().putString("thoughts", Thoughts.encode(list)).apply()
    }
}
