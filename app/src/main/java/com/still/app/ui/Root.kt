package com.still.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.still.app.DayLog
import com.still.app.ThoughtViewModel

/**
 * first run -> onboarding (black), a new day with something left over -> the morning page, otherwise today.
 * The date is checked on every resume, so leaving the app open past midnight still wipes the list.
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
    // Keeps the morning page alive while it fades out, after the ViewModel has already let go of it.
    val held = remember { arrayOfNulls<DayLog>(1) }
    vm.welcome?.let { held[0] = it }

    Crossfade(stage, animationSpec = tween(1000, easing = Soft), label = "stage") { s ->
        when (s) {
            0 -> Onboarding(vm)
            1 -> held[0]?.let { w -> Welcome(w) { carry -> vm.greet(carry) } }
            else -> HomeScreen(vm)
        }
    }
}
