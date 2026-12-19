package com.still.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/** One thing on your mind. List order is attention order: first is what you're holding right now. */
data class Thought(val id: Long, val text: String, val later: Boolean = false)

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

    fun add(text: String) = change { list ->
        val id = (list.maxOfOrNull { it.id } ?: 0L) + 1
        list + Thought(id, text)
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

    private fun load(): List<Thought> = runCatching {
        val arr = JSONArray(prefs.getString("thoughts", "[]"))
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Thought(o.getLong("id"), o.getString("text"), o.optBoolean("later"))
        }
    }.getOrDefault(emptyList())

    private fun save(list: List<Thought>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("text", it.text).put("later", it.later))
        }
        prefs.edit().putString("thoughts", arr.toString()).apply()
    }
}
