package com.still.app

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Settings that are not already owned by [Feel] (sound, haptics): the look, and the nudges. Same SharedPreferences file, so receivers can read them without the app running.
 */
object Settings {
    /** 0 follow the system, 1 light, 2 dark. */
    var theme by mutableIntStateOf(0)
        private set
    var nudges by mutableStateOf(true)
        private set
    var nudgeCount by mutableIntStateOf(4)
        private set
    var nudgeFrom by mutableIntStateOf(NudgeConfig.DEFAULT_FROM)
        private set
    var nudgeTo by mutableIntStateOf(NudgeConfig.DEFAULT_TO)
        private set

    private var app: Application? = null
    private var prefs: SharedPreferences? = null

    fun init(application: Application) {
        app = application
        val p = application.getSharedPreferences("still", Context.MODE_PRIVATE)
        prefs = p
        theme = p.getInt("theme", 0).coerceIn(0, 2)
        val c = NudgeConfig.load(p)
        nudges = c.on
        nudgeCount = c.perDay
        nudgeFrom = c.from
        nudgeTo = c.to
    }

    fun updateTheme(v: Int) {
        theme = ((v % 3) + 3) % 3
        prefs?.edit()?.putInt("theme", theme)?.apply()
    }

    /**
     * The nudge spectrum, least to most: off, then two to eight a day. The settings row is a slider across it, so
     * one function moves along it and there is no separate switch to keep in step with the count.
     */
    fun stepNudges(dir: Int) {
        val steps = intArrayOf(0) + Nudges.COUNTS
        val at = steps.indexOfFirst { it >= (if (nudges) nudgeCount else 0) }.coerceAtLeast(0)
        val next = steps[(at + dir).coerceIn(0, steps.lastIndex)]
        nudges = next > 0
        nudgeCount = if (next > 0) next else nudgeCount.coerceAtLeast(Nudges.COUNTS.first())
        prefs?.edit()?.putBoolean("nudges", nudges)?.putInt("nudgeN", nudgeCount)?.apply()
        reschedule()
    }

    /** Moving the start pushes the end along, so the window is never shorter than an hour. */
    fun updateNudgeFrom(minutes: Int) {
        nudgeFrom = minutes.coerceIn(0, NudgeConfig.LATEST - NudgeConfig.MIN_SPAN)
        if (nudgeTo < nudgeFrom + NudgeConfig.MIN_SPAN) nudgeTo = nudgeFrom + NudgeConfig.MIN_SPAN
        save()
    }

    fun updateNudgeTo(minutes: Int) {
        nudgeTo = minutes.coerceIn(NudgeConfig.MIN_SPAN, NudgeConfig.LATEST)
        if (nudgeFrom > nudgeTo - NudgeConfig.MIN_SPAN) nudgeFrom = nudgeTo - NudgeConfig.MIN_SPAN
        save()
    }

    private fun save() {
        prefs?.edit()?.putInt("nudgeFrom", nudgeFrom)?.putInt("nudgeTo", nudgeTo)?.apply()
        reschedule()
    }

    private fun reschedule() {
        app?.let { Notifier.scheduleCheckin(it) }
    }
}
