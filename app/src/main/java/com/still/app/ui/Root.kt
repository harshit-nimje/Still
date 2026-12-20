package com.still.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.still.app.DayLog
import com.still.app.ThoughtViewModel

/**
 * first run -> onboarding (black), a new day with something left over -> the morning page, otherwise the pages
 * behind the dock: today, habits, insights. The date is checked on every resume, so leaving the app open past
 * midnight still wipes the list.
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
    var page by rememberSaveable { mutableStateOf(Page.TODAY) }
    // Keeps the morning page alive while it fades out, after the ViewModel has already let go of it.
    val held = remember { arrayOfNulls<DayLog>(1) }
    vm.welcome?.let { held[0] = it }

    Box(Modifier.fillMaxSize()) {
        Crossfade(stage, animationSpec = tween(1000, easing = Soft), label = "stage") { s ->
            when (s) {
                0 -> Onboarding(vm)
                1 -> held[0]?.let { w -> Welcome(w) { carry -> vm.greet(carry) } }
                // One page at a time, never two: a page composed under another one catches the release of a
                // gesture meant for the page above it, which is how a swipe used to open the keyboard.
                else -> AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        fadeIn(tween(420, easing = Soft)) togetherWith fadeOut(tween(280))
                    },
                    label = "page",
                ) { pg ->
                    when (pg) {
                        Page.TODAY -> HomeScreen(vm, onSettings = { settings = true })
                        Page.HABITS -> HabitsPage { page = Page.TODAY }
                        Page.INSIGHTS -> InsightsPage { page = Page.TODAY }
                    }
                }
            }
        }

        if (stage == 2 && !settings) {
            Dock(
                page = page,
                onPage = { page = it },
                onSettings = { settings = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        AnimatedVisibility(
            visible = settings && stage == 2,
            enter = slideInVertically(tween(600, easing = Soft)) { it / 3 } + fadeIn(tween(500)),
            exit = slideOutVertically(tween(450, easing = Soft)) { it / 3 } + fadeOut(tween(350)),
        ) {
            SettingsSheet(vm) { settings = false }
        }
    }
}
