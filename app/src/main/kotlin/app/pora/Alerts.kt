package app.pora

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

private const val CHANNEL = "alerts"
private const val NOTIFICATION = 1
private const val NEXT = "app.pora.NEXT"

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
        if (!state.hasEnded) notifications.cancel(NOTIFICATION)
    }

    fun show(state: AppState) {
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "End of a timer or a Pomodoro part", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 200, 300)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        notifications.notify(
            NOTIFICATION,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_alert)
                .setContentTitle(state.face(System.currentTimeMillis()).label)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openApp())
                // With the screen off or locked, the phone opens the app in place of the notification.
                .setFullScreenIntent(openApp(), true)
                .addAction(Notification.Action.Builder(null, state.nextAction, broadcast(NEXT)).build())
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun openApp() = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun broadcast(action: String?) = PendingIntent.getBroadcast(
        context, 0, Intent(context, AlertReceiver::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Gets the alarm, the button of the notification, and the start of the phone, which removes all alarms. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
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
