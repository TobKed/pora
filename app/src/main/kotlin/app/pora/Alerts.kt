package app.pora

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build

private const val RING = "ring"
private const val QUIET = "quiet"
private const val NOTIFICATION = 1
private const val NEXT = "app.pora.NEXT"
private const val STOP_RING = "app.pora.STOP_RING"

/** An alert rings until somebody reacts, but not longer than this. */
const val RING_MS = MINUTE
val RING_PATTERN = longArrayOf(0, 500, 300, 500, 1200)

/** An alert that is later than this is old news, for example when the phone was off. */
private const val LATE_MS = MINUTE

/** An alarm that is not exact can be this late when the phone sleeps. */
private const val INEXACT_LATE_MS = 15 * MINUTE

/** The alerts for a counter that ends while the app is not on the screen. */
class Alerts(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    /** On Android 12, a person can take this permission away. An exact alarm then stops the app with an error. */
    private val exact get() = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
    val lateMs get() = if (exact) LATE_MS else INEXACT_LATE_MS

    /** Set the alarm of the phone for the next end. Remove an alert that no longer applies. */
    fun sync(state: AppState) {
        val alarm = broadcast(null)
        val end = state.nextEnd(System.currentTimeMillis())
        when {
            end == null -> alarms.cancel(alarm)
            // This type of alarm is exact, also when the phone sleeps.
            exact -> alarms.setAlarmClock(AlarmManager.AlarmClockInfo(end, openApp()), alarm)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, alarm)
        }
        if (!state.hasEnded) clear()
    }

    /** Stop the ring and remove the notification. */
    fun clear() {
        alarms.cancel(broadcast(STOP_RING))
        notifications.cancel(NOTIFICATION)
    }

    /** After one minute without a reaction: keep the notification, but without the ring. */
    fun stopRing(state: AppState) {
        if (notifications.activeNotifications.none { it.id == NOTIFICATION }) return
        clear()
        MainActivity.nobodyReacted()
        if (state.run()?.status == Status.Done && !MainActivity.visible) notifications.notify(NOTIFICATION, notification(state, QUIET).build())
    }

    fun show(state: AppState) {
        // With the screen off or locked, the phone opens the app in place of the notification.
        val ring = notification(state, RING).setFullScreenIntent(openApp(), true).build()
        ring.flags = ring.flags or Notification.FLAG_INSISTENT
        notifications.notify(NOTIFICATION, ring)
        val quiet = System.currentTimeMillis() + RING_MS
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quiet, broadcast(STOP_RING))
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quiet, broadcast(STOP_RING))
    }

    private fun notification(state: AppState, channel: String): Notification.Builder {
        notifications.createNotificationChannels(
            listOf(
                NotificationChannel(RING, "End of a timer or a Pomodoro part", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(alarmSound(), ALARM_AUDIO)
                    enableVibration(true)
                    vibrationPattern = RING_PATTERN
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                NotificationChannel(QUIET, "An end that you did not see", NotificationManager.IMPORTANCE_LOW),
            )
        )
        return Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_alert)
            .setContentTitle(state.face(System.currentTimeMillis()).label)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
            .addAction(Notification.Action.Builder(null, state.nextAction, broadcast(NEXT)).build())
            .setAutoCancel(true)
    }

    private fun openApp() = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun broadcast(action: String?) = PendingIntent.getBroadcast(
        context, 0, Intent(context, AlertReceiver::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** The alarm sound that the person chose for the phone. */
fun alarmSound(): Uri? =
    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

/** The alarm volume applies, and not the volume of the notifications. */
val ALARM_AUDIO: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_ALARM)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    .build()

/** Gets the alarm, the button of the notification, a new clock time, and the start of the phone, which removes all alarms. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == STOP_RING) return Alerts(context).stopRing(Store(context).load())
        val store = Store(context)
        val alerts = Alerts(context)
        // The app does the rest itself while it is on the screen, but it does not see the button of the notification.
        if (MainActivity.visible && intent.action != NEXT) {
            if (intent.action == Intent.ACTION_TIME_CHANGED) alerts.sync(store.load())
            return
        }
        // Another counter can also be at its end, so the state alone does not stop this ring.
        if (intent.action == NEXT) alerts.clear()
        val now = System.currentTimeMillis()
        val old = store.load()
        val new = if (intent.action == NEXT && old.run()?.status == Status.Done) old.main(now) else old.tick(now)
        if (new != old) store.save(new)
        alerts.sync(new)
        if (old.endsNow(now, alerts.lateMs)) {
            MainActivity.prepareForAlert()
            alerts.show(new)
        }
    }
}
