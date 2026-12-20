package com.still.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build

/**
 * Everything the app says when it is not on screen.
 *
 * - **Timer bell**: an alarm is set when a timer starts; if the page is closed when it ends, a quiet
 *   notification says so. If the page is open, the page rings its own bell and this stays silent.
 * - **Channels** are all created up front, including the two the focus update will use (nudges, and the
 *   ongoing "focus session" slot), so that update never has to migrate a channel's settings.
 */
object Notifier {
    const val TIMER = "timer"
    const val NUDGE = "nudge"
    const val FOCUS = "focus"

    internal const val EXTRA_ID = "id"
    internal const val EXTRA_STARTED = "startedAt"
    private const val NUDGE_ID = 7001
    private const val ACCENT = 0xFF8E9CFF.toInt()

    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)

    private fun raw(ctx: Context, res: Int): Uri = Uri.parse("android.resource://${ctx.packageName}/$res")

    /** Safe to call on every start: re-creating a channel with the same id changes nothing. */
    fun ensureChannels(ctx: Context) {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val m = nm(ctx)
        m.createNotificationChannel(
            NotificationChannel(TIMER, "Timers", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A quiet bell when a task's time is up."
                setSound(raw(ctx, R.raw.still_bell), attrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 60, 140, 60)
                setShowBadge(false)
            }
        )
        m.createNotificationChannel(
            NotificationChannel(NUDGE, "Nudges", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A gentle reminder to come back, during a focus session."
                setSound(raw(ctx, R.raw.still_nudge), attrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 40)
                setShowBadge(false)
            }
        )
        m.createNotificationChannel(
            NotificationChannel(FOCUS, "Focus session", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Shown while Still is keeping watch during a focus session."
                setShowBadge(false)
            }
        )
    }

    // ---- timers -------------------------------------------------------------------------------

    private fun code(id: Long) = (id and 0x7fffffffL).toInt()

    private fun alarmIntent(ctx: Context, id: Long, startedAt: Long): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, code(id),
            Intent(ctx, TimerReceiver::class.java).putExtra(EXTRA_ID, id).putExtra(EXTRA_STARTED, startedAt),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Arm (or disarm, when the thought has no live timer) the alarm for [t]. */
    fun schedule(ctx: Context, t: Thought) {
        val end = Timers.endsAt(t)
        if (end == null || end <= System.currentTimeMillis()) { cancel(ctx, t.id); return }
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(ctx, t.id, t.startedAt)
        // Exact where the system allows it; otherwise "within a few minutes" is still better than never.
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi)
        }.onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi) }
    }

    fun cancel(ctx: Context, id: Long) {
        ctx.getSystemService(AlarmManager::class.java).cancel(alarmIntent(ctx, id, 0L))
    }

    /** After an app update or a reboot, alarms are gone but the timers on the page are not. */
    fun rescheduleAll(ctx: Context, list: List<Thought>) {
        val now = System.currentTimeMillis()
        list.filter { Timers.live(it, now) }.forEach { schedule(ctx, it) }
    }

    /** The bell, as a notification. The lock screen shows no task text, only that a timer finished. */
    fun timerDone(ctx: Context, t: Thought) {
        val m = nm(ctx)
        if (!m.areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val public = Notification.Builder(ctx, TIMER)
            .setSmallIcon(R.drawable.ic_stat).setColor(ACCENT)
            .setContentTitle("Still").setContentText("A timer finished.")
            .build()
        val n = Notification.Builder(ctx, TIMER)
            .setSmallIcon(R.drawable.ic_stat).setColor(ACCENT)
            .setContentTitle("Time is up")
            .setContentText(t.text)
            .setStyle(Notification.BigTextStyle().bigText(t.text))
            .setContentIntent(open).setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(public)
            .build()
        m.notify(code(t.id), n)
    }

    /** Opening the app answers every notification, so none are left sitting there. */
    fun clearAll(ctx: Context) = nm(ctx).cancelAll()

    // ---- focus mode (wired up by the next update) ---------------------------------------------

    /** One nudge. Replaces the previous one instead of stacking, and takes itself away after ten minutes. */
    fun nudge(ctx: Context, line: String) {
        val m = nm(ctx)
        if (!m.areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(
            ctx, 1,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        m.notify(
            NUDGE_ID,
            Notification.Builder(ctx, NUDGE)
                .setSmallIcon(R.drawable.ic_stat).setColor(ACCENT)
                .setContentTitle("Still")
                .setContentText(line)
                .setContentIntent(open).setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setTimeoutAfter(10 * 60_000L)
                .build()
        )
    }
}

/** Fires when a timer's alarm goes off. Says nothing if the page is open (it rings its own bell). */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (Feel.inForeground) return
        val id = intent.getLongExtra(Notifier.EXTRA_ID, -1L)
        val started = intent.getLongExtra(Notifier.EXTRA_STARTED, 0L)
        val saved = ctx.getSharedPreferences("still", Context.MODE_PRIVATE).getString("thoughts", null)
        // The text is read now, not when the alarm was set, so an edit in between is what you hear about.
        val t = Timers.forAlarm(Thoughts.decode(saved), id, started) ?: return
        Notifier.timerDone(ctx, t)
    }
}

/** Alarms do not survive a reboot; put back the ones that still have time left. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val saved = ctx.getSharedPreferences("still", Context.MODE_PRIVATE).getString("thoughts", null)
        Notifier.rescheduleAll(ctx, Thoughts.decode(saved))
    }
}
