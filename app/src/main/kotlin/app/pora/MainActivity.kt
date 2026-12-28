package app.pora

import android.Manifest
import android.app.KeyguardManager
import android.content.pm.PackageManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    /** Kept here, because Android can stop a sound that has no owner. */
    private var sound: Ringtone? = null
    private val alerts by lazy { Alerts(this) }
    private val store by lazy { Store(this) }
    private val vibrator by lazy { getSystemService(Vibrator::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private var controls = true
    private var asked = false
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    companion object {
        /** The app is on the screen, so it shows the end of a counter itself. */
        var visible = false
            private set

        private var current: MainActivity? = null

        /** An alert will open the app now. */
        fun prepareForAlert() = current?.wakeScreen(true)

        /** An alert ended, and nobody reacted. */
        fun nobodyReacted() = current?.letScreenSleep()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        current = this
        store.load().let { alerts.sync(it); showOverLock(it); wakeScreen(it.hasEnded) }
        setContent {
            ClockApp(store::load, ::save, ::ring, { controls = it; updateBars() })
        }
    }

    private fun save(state: AppState) {
        val old = store.load()
        store.save(state)
        // A swipe on the digits saves many times each second, but it changes no counter.
        if (state.focus == old.focus && state.timer == old.timer) return
        // A screen reader presses a button without a touch.
        stopRing()
        alerts.sync(state)
        showOverLock(state)
        askForAlerts(state)
    }

    override fun onStart() {
        super.onStart()
        visible = true
        keepScreenOn(true)
    }

    override fun onStop() {
        visible = false
        stopRing()
        // An alarm that came a moment ago relied on this screen. An end in the past gives a new alarm now.
        alerts.sync(store.load())
        super.onStop()
    }

    override fun onDestroy() {
        if (current === this) current = null
        super.onDestroy()
    }

    /** A counter that runs or that ended shows over the lock screen. All other things need the unlocked phone. */
    private fun showOverLock(state: AppState) {
        val on = state.nextEnd(0) != null || state.hasEnded
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(on) else setFlag(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED, on)
    }

    /** The phone stands on a desk. The screen stays on while the app is in front. */
    private fun keepScreenOn(on: Boolean) = setFlag(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, on)

    /** A locked phone can be in a bag. The screen must not stay on there until the battery is empty. */
    private fun letScreenSleep() {
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) keepScreenOn(false)
    }

    private fun setFlag(flag: Int, on: Boolean) = if (on) window.addFlags(flag) else window.clearFlags(flag)

    /**
     * Let this screen turn on the phone when an alert opens it. Set this only at the moment of an alert.
     * At other times, Android uses it to undo a press on the power button.
     */
    private fun wakeScreen(on: Boolean) {
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= 27) setTurnScreenOn(on) else setFlag(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON, on)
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
        wakeScreen(false)
        updateBars()
    }

    /**
     * The status bar is always hidden. The thin line for the home gesture shows together with the controls,
     * so one swipe leaves the app. With hidden bars, Android needs two swipes. Large navigation buttons stay hidden.
     */
    private fun updateBars() {
        val navigation = WindowInsetsCompat.Type.navigationBars()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
            val insets = ViewCompat.getRootWindowInsets(window.decorView)?.getInsetsIgnoringVisibility(navigation)
            val line = insets != null && insets.left == 0 && insets.right == 0 && insets.bottom <= 32 * resources.displayMetrics.density
            if (controls && line) show(navigation) else hide(navigation)
        }
    }

    /** Any touch or key stops the ring. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        keepScreenOn(true)
        stopRing()
        alerts.clear()
    }

    /** Ring and vibrate until somebody reacts. This is for an end that occurs while the app is on the screen. */
    private fun ring() {
        stopRing()
        sound = RingtoneManager.getRingtone(applicationContext, alarmSound())?.apply {
            audioAttributes = ALARM_AUDIO
            if (Build.VERSION.SDK_INT >= 28) isLooping = true
            play()
        }
        if (Build.VERSION.SDK_INT < 28) playAgain()
        // The new form needs Android 13.
        @Suppress("DEPRECATION")
        vibrator.vibrate(VibrationEffect.createWaveform(RING_PATTERN, 0), ALARM_AUDIO)
        handler.postDelayed({ stopRing(); letScreenSleep() }, RING_MS)
    }

    /** Before Android 9, a sound cannot repeat by itself. */
    private fun playAgain() {
        sound?.let { if (!it.isPlaying) it.play() }
        handler.postDelayed(::playAgain, 1000)
    }

    private fun stopRing() {
        handler.removeCallbacksAndMessages(null)
        sound?.stop()
        sound = null
        vibrator.cancel()
    }
}
