package com.still.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * The list on disk, and the clock the page prints.
 *
 * Both live here rather than inside the ViewModel so they can be tested on a plain JVM: a to-do app whose
 * save and load disagree loses somebody's list, and nothing in the UI would ever show it. Android's
 * SharedPreferences is the only part that needs a device.
 */
object Thoughts {

    /** One line of JSON per thought, in one array. Unknown fields are ignored on the way back in. */
    fun encode(list: List<Thought>): String {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("text", it.text).put("later", it.later)
                    .put("level", it.level).put("minutes", it.minutes).put("startedAt", it.startedAt).put("carried", it.carried)
            )
        }
        return arr.toString()
    }

    /**
     * Never throws. A row that cannot be read is skipped rather than taking the whole list with it, and a
     * missing or corrupt blob is an empty list — which is what a first run looks like anyway.
     */
    fun decode(json: String?): List<Thought> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = runCatching { arr.getJSONObject(i) }.getOrNull() ?: continue
                    val text = o.optString("text", "")
                    if (text.isBlank()) continue
                    add(
                        Thought(
                            id = o.optLong("id", 0L),
                            text = text,
                            later = o.optBoolean("later", false),
                            level = o.optInt("level", 2).coerceIn(0, 4),
                            minutes = o.optInt("minutes", 0).coerceAtLeast(0),
                            startedAt = o.optLong("startedAt", 0L).coerceAtLeast(0L),
                            carried = o.optBoolean("carried", false),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

/** mm:ss, or h:mm:ss past an hour. Rounded up, so a timer shows 0:01 for its last second rather than 0:00. */
fun clock(ms: Long): String {
    val s = (ms + 999) / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
