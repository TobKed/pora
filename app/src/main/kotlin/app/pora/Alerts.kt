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

/** The alerts for a counter that ends while the app is not on the screen. */
class Alerts(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    /** Set the alarm of the phone for the next end. Remove an alert that no longer applies. */
    fun sync(state: AppState) {
        val alarm = broadcast(null)
        val end = state.nextEnd(System.currentTimeMillis())
        // This type of alarm is exact, also when the phone sleeps.
        if (end != null) alarms.setAlarmClock(AlarmManager.AlarmClockInfo(end, openApp()), alarm)
        else alarms.cancel(alarm)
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
        if (state.hasEnded && !MainActivity.visible) notifications.notify(NOTIFICATION, notification(state, QUIET).build())
    }

    fun show(state: AppState) {
        // With the screen off or locked, the phone opens the app in place of the notification.
        val ring = notification(state, RING).setFullScreenIntent(openApp(), true).build()
        ring.flags = ring.flags or Notification.FLAG_INSISTENT
        notifications.notify(NOTIFICATION, ring)
        alarms.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + RING_MS, broadcast(STOP_RING),
        )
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

/** Gets the alarm, the button of the notification, and the start of the phone, which removes all alarms. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == STOP_RING) return Alerts(context).stopRing(Store(context).load())
        // The app does all this itself while it is on the screen.
        if (MainActivity.visible) return
        val store = Store(context)
        val alerts = Alerts(context)
        val now = System.currentTimeMillis()
        val old = store.load()
        val new = if (intent.action == NEXT && old.run()?.status == Status.Done) old.main(now) else old.tick(now)
        if (new != old) store.save(new)
        alerts.sync(new)
        if (old.endsNow(now, LATE_MS)) {
            MainActivity.prepareForAlert()
            alerts.show(new)
        }
    }
}
