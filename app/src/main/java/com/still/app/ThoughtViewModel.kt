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
import java.time.LocalDate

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
    /** Left over from a past day and brought back on purpose. */
    val carried: Boolean = false,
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

    // ---- the long view ------------------------------------------------------------------------

    /** The main goal. Null until the first-run questions are answered. */
    var goal by mutableStateOf(Journey.decodeGoal(prefs.getString("goal", null)))
        private set

    /** The "this app focuses on today" screen has been seen. */
    var explained by mutableStateOf(prefs.getBoolean("explained", false))
        private set

    /** Finished days, oldest first. Each one is a mark on the goal line. */
    var logs by mutableStateOf(Journey.decodeLogs(prefs.getString("logs", null)))
        private set

    /** What today's list was cleared of, waiting for the morning screen. Null when there's nothing to show. */
    var welcome by mutableStateOf(Journey.decodeLogs(prefs.getString("welcome", null)).firstOrNull())
        private set

    /** What you finished today. Wiped with the list at midnight, after it is logged. */
    var done by mutableStateOf(Journey.decodeStrings(prefs.getString("done", null)))
        private set

    /** The epoch day the current list belongs to; 0 before the goal is set. */
    private var dayStamp = prefs.getLong("day", 0L)

    /** The notification permission has been asked about once (it is asked when the first timer starts). */
    var notifAsked by mutableStateOf(prefs.getBoolean("notifAsked", false))
        private set

    fun markNotifAsked() {
        notifAsked = true
        prefs.edit().putBoolean("notifAsked", true).apply()
    }

    /** The focus session in effect right now, if any. The focus-mode update starts from this. */
    fun focusSession(now: Long = System.currentTimeMillis()): FocusSession? = Focus.current(_thoughts.value, now)

    init {
        checkDay()
        // Alarms do not survive an app update; the timers on the page do. Put them back.
        Notifier.ensureChannels(app)
        Notifier.rescheduleAll(app, _thoughts.value)
    }

    fun setGoal(text: String, days: Int) {
        val today = LocalDate.now().toEpochDay()
        val g = Goal(text.trim(), today, days.coerceAtLeast(1))
        goal = g
        dayStamp = today
        prefs.edit().putString("goal", Journey.encodeGoal(g)).putLong("day", today).apply()
    }

    /** Start the goal over. Logs stay; marks outside the new goal's span simply stop being drawn. */
    fun resetGoal() {
        goal = null
        prefs.edit().remove("goal").apply()
    }

    fun finishExplain() {
        explained = true
        prefs.edit().putBoolean("explained", true).apply()
    }

    /**
     * Called on start and every resume. When the date has moved on, yesterday is logged, the list is wiped,
     * and the morning screen is queued. Idempotent: calling it twice in one day does nothing.
     */
    fun checkDay() {
        if (goal == null) return
        val today = LocalDate.now().toEpochDay()
        if (dayStamp == today) return
        if (dayStamp in 1 until today) {
            val log = DayLog(dayStamp, done, _thoughts.value.map { it.text })
            if (log.done.isNotEmpty() || log.missed.isNotEmpty()) {
                logs = (logs.filterNot { it.day == log.day } + log).takeLast(400)
                welcome = log
            }
            _thoughts.value = emptyList()
            done = emptyList()
        }
        dayStamp = today
        prefs.edit()
            .putLong("day", today)
            .putString("thoughts", Thoughts.encode(_thoughts.value))
            .putString("done", Journey.encodeStrings(done))
            .putString("logs", Journey.encodeLogs(logs))
            .putString("welcome", Journey.encodeLogs(listOfNotNull(welcome)))
            .apply()
    }

    /** Close the morning screen, bringing back the chosen leftovers as tasks marked as carried. */
    fun greet(carry: List<String>) {
        var id = _thoughts.value.maxOfOrNull { it.id } ?: 0L
        val back = carry.map { Thought(++id, it, carried = true) }
        welcome = null
        prefs.edit().putString("welcome", Journey.encodeLogs(emptyList())).apply()
        if (back.isNotEmpty()) change { it + back }
    }

    // ---- today's list -------------------------------------------------------------------------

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
        // The bell for when the page is closed. A no-timer shape disarms it.
        _thoughts.value.firstOrNull { it.id == id }?.let { Notifier.schedule(getApplication<Application>(), it) }
    }

    /** Bring a thought to the front of your attention. */
    fun focus(id: Long) = change { list ->
        val t = list.firstOrNull { it.id == id } ?: return@change list
        listOf(t) + list.filterNot { it.id == id }
    }

    /** Done. Counted for today, and for the goal line. */
    fun release(id: Long) {
        val t = _thoughts.value.firstOrNull { it.id == id }
        change { list -> list.filterNot { it.id == id } }
        if (t != null) {
            done = done + t.text
            prefs.edit().putString("done", Journey.encodeStrings(done)).apply()
        }
        released++
        learn()
        Notifier.cancel(getApplication<Application>(), id)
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
