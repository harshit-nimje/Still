package com.still.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.still.app.DayLog
import com.still.app.ThoughtViewModel

/**
 * first run -> onboarding (black), a new day with something left over -> the morning page, otherwise today.
 * Settings slide up over today; insights come in from the right, habits from the left. The date is checked on every resume, so
 * leaving the app open past midnight still wipes the list.
 */
@Composable
fun Root(vm: ThoughtViewModel = viewModel()) {
    LifecycleResumeEffect(Unit) {
        vm.checkDay()
        onPauseOrDispose { }
    }

    val stage = when {
        vm.goal == null || !vm.explained -> 0
        vm.welcome != null -> 1
        else -> 2
    }
    // Onboarding is always black, whatever the theme; the system bar icons follow.
    SystemBars(dark = stage == 0 || LocalDark.current)

    var settings by rememberSaveable { mutableStateOf(false) }
    var insights by rememberSaveable { mutableStateOf(false) }
    var habits by rememberSaveable { mutableStateOf(false) }
    // Keeps the morning page alive while it fades out, after the ViewModel has already let go of it.
    val held = remember { arrayOfNulls<DayLog>(1) }
    vm.welcome?.let { held[0] = it }

    Box {
        Crossfade(stage, animationSpec = tween(1000, easing = Soft), label = "stage") { s ->
            when (s) {
                0 -> Onboarding(vm)
                1 -> held[0]?.let { w -> Welcome(w) { carry -> vm.greet(carry) } }
                else -> HomeScreen(
                    vm,
                    onSettings = { settings = true },
                    onInsights = { insights = true },
                    onHabits = { habits = true },
                )
            }
        }
        AnimatedVisibility(
            visible = settings && stage == 2,
            enter = slideInVertically(tween(600, easing = Soft)) { it / 3 } + fadeIn(tween(500)),
            exit = slideOutVertically(tween(450, easing = Soft)) { it / 3 } + fadeOut(tween(350)),
        ) {
            SettingsSheet(vm) { settings = false }
        }
        AnimatedVisibility(
            visible = insights && stage == 2,
            enter = slideInHorizontally(tween(600, easing = Soft)) { it } + fadeIn(tween(400)),
            exit = slideOutHorizontally(tween(450, easing = Soft)) { it } + fadeOut(tween(300)),
        ) {
            InsightsPage { insights = false }
        }
        AnimatedVisibility(
            visible = habits && stage == 2,
            enter = slideInHorizontally(tween(600, easing = Soft)) { -it } + fadeIn(tween(400)),
            exit = slideOutHorizontally(tween(450, easing = Soft)) { -it } + fadeOut(tween(300)),
        ) {
            HabitsPage { habits = false }
        }
    }
}
