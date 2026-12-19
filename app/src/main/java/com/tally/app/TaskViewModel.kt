package com.tally.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

enum class Bucket(val label: String) {
    Today("Today"), Soon("Soon"), Someday("Someday")
}

data class Task(
    val id: Long,
    val title: String,
    val bucket: Bucket,
    val done: Boolean = false,
    val hot: Boolean = false,
)

class TaskViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("tally", Context.MODE_PRIVATE)

    private val _tasks = MutableStateFlow(load())
    val tasks: StateFlow<List<Task>> = _tasks.asStateFlow()

    var bucket by mutableStateOf(Bucket.Today)
    var expandedId by mutableStateOf<Long?>(null)

    fun add(title: String) = change { list ->
        val id = (list.maxOfOrNull { it.id } ?: 0L) + 1
        list + Task(id, title, bucket)
    }

    fun toggleDone(id: Long) = edit(id) { it.copy(done = !it.done, hot = false) }
    fun toggleHot(id: Long) = edit(id) { it.copy(hot = !it.hot) }
    fun move(id: Long, to: Bucket) {
        edit(id) { it.copy(bucket = to) }
        expandedId = null
    }

    fun delete(id: Long) {
        change { list -> list.filterNot { it.id == id } }
        expandedId = null
    }

    fun clearDone() = change { list -> list.filterNot { it.done && it.bucket == bucket } }

    fun toggleExpanded(id: Long) {
        expandedId = if (expandedId == id) null else id
    }

    private fun edit(id: Long, f: (Task) -> Task) =
        change { list -> list.map { if (it.id == id) f(it) else it } }

    private fun change(f: (List<Task>) -> List<Task>) {
        _tasks.update(f)
        save(_tasks.value)
    }

    private fun load(): List<Task> = runCatching {
        val arr = JSONArray(prefs.getString("tasks", "[]"))
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Task(
                id = o.getLong("id"),
                title = o.getString("title"),
                bucket = Bucket.valueOf(o.getString("bucket")),
                done = o.optBoolean("done"),
                hot = o.optBoolean("hot"),
            )
        }
    }.getOrDefault(emptyList())

    private fun save(list: List<Task>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("title", it.title)
                    .put("bucket", it.bucket.name)
                    .put("done", it.done)
                    .put("hot", it.hot)
            )
        }
        prefs.edit().putString("tasks", arr.toString()).apply()
    }
}
