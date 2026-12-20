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
        Feel.init(this)
        Notifier.ensureChannels(this)
        Notifier.scheduleCheckin(this)
        setContent { StillTheme { Root() } }
    }

    override fun onStart() {
        super.onStart()
        Feel.inForeground = true
        Notifier.clearAll(this)
    }

    override fun onStop() {
        Feel.inForeground = false
        super.onStop()
    }
}
