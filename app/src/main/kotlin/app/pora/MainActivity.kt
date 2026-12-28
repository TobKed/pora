package app.pora

import android.Manifest
import android.content.pm.PackageManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    /** Kept here, because Android can stop a sound that has no owner. */
    private var sound: Ringtone? = null
    private var asked = false
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    companion object {
        /** The app is on the screen, so it shows the end of a counter itself. */
        var visible = false
            private set
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The phone stands on a desk. The screen stays on while the app is in front.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val store = Store(this)
        val alerts = Alerts(this)
        store.load().let { alerts.sync(it); showOverLock(it) }
        setContent {
            ClockApp(store::load, { store.save(it); alerts.sync(it); showOverLock(it); askForAlerts(it) }, ::chime)
        }
    }

    override fun onStart() {
        super.onStart()
        visible = true
    }

    override fun onStop() {
        visible = false
        super.onStop()
    }

    /** A counter that runs or that ended shows over the lock screen. All other things need the unlocked phone. */
    private fun showOverLock(state: AppState) {
        if (Build.VERSION.SDK_INT < 27) return
        val on = listOf(state.focus, state.timer).any { it.status == Status.Running || it.status == Status.Done }
        setShowWhenLocked(on)
        setTurnScreenOn(on)
    }

    /** Ask at the first start of a counter, because the reason is clear then. */
    private fun askForAlerts(state: AppState) {
        if (Build.VERSION.SDK_INT < 33 || asked || state.nextEnd(0) == null) return
        asked = true
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    /** The notification sound of the phone, one time. The phone's own volume and silent mode apply. */
    private fun chime() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return
        sound = RingtoneManager.getRingtone(applicationContext, uri)?.apply { play() }
    }
}
