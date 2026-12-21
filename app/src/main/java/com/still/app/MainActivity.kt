package com.still.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.still.app.ui.Root
import com.still.app.ui.StillTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Settings.init(application)
        Blocker.init(application)
        HabitBook.init(application)
        Warm.init(application)
        Feel.init(this)
        Notifier.ensureChannels(this)
        Notifier.scheduleCheckin(this)
        setContent { StillTheme { Root() } }
    }

    override fun onStart() {
        super.onStart()
        Feel.inForeground = true
        Feel.warm() // the sounds are freed whenever the page is out of sight
        Notifier.clearAll(this)
    }

    override fun onStop() {
        Feel.inForeground = false
        Feel.trimSoon() // with the page closed, only the accessibility service may still be alive: hold nothing
        super.onStop()
    }
}
