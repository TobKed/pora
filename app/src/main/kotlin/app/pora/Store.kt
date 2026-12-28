package app.pora

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import kotlin.math.abs

/** Android corrects its clock by some milliseconds now and then. Only a larger change matters. */
private const val CLOCK_MS = 2_000L

/** Keeps the state on the phone, so a running timer is still correct after the app closes. */
class Store(private val context: Context) {
    private val prefs = context.getSharedPreferences("state", Context.MODE_PRIVATE)

    /** The state. If somebody changed the clock of the phone, the counters that run move with it. */
    fun load(): AppState {
        val state = read()
        if (listOf(state.focus, state.timer, state.stopwatch).none { it.status == Status.Running }) return state
        // The time since the start of the phone never jumps, but it is only valid until the next start.
        val sameStart = prefs.getInt("boot", -1) == boot()
        val by = clock() - prefs.getLong("clock", clock())
        if (sameStart && abs(by) < CLOCK_MS) return state
        return (if (sameStart) state.moveClock(by) else state).also(::save)
    }

    private fun boot() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    /** The clock time at which the phone started. It changes only when the clock changes. */
    private fun clock() = System.currentTimeMillis() - SystemClock.elapsedRealtime()

    private fun read() = AppState(
        mode = prefs.enum("mode", Mode.Clock),
        edit = prefs.enum("edit", Phase.Focus),
        step = prefs.getInt("step", 0).coerceIn(SESSION.indices),
        focusMinutes = prefs.minutes("focusMinutes", 25),
        shortMinutes = prefs.minutes("shortMinutes", 5),
        longMinutes = prefs.minutes("longMinutes", 15),
        preset = prefs.minutes("preset", 10),
        // An older version of the app did not save the step, so its session cannot continue.
        focus = if (prefs.contains("step")) prefs.run("focus") else Run(),
        timer = prefs.run("timer"),
        stopwatch = prefs.run("stopwatch"),
    )

    fun save(s: AppState) = prefs.edit {
        putString("mode", s.mode.name)
        putString("edit", s.edit.name)
        putInt("step", s.step)
        putInt("focusMinutes", s.focusMinutes)
        putInt("shortMinutes", s.shortMinutes)
        putInt("longMinutes", s.longMinutes)
        putInt("preset", s.preset)
        run("focus", s.focus)
        run("timer", s.timer)
        run("stopwatch", s.stopwatch)
        putInt("boot", boot())
        putLong("clock", clock())
    }

    private fun SharedPreferences.minutes(key: String, default: Int) = getInt(key, default).coerceIn(1, MAX_MINUTES)

    private inline fun <reified T : Enum<T>> SharedPreferences.enum(key: String, default: T): T =
        enumValues<T>().find { it.name == getString(key, null) } ?: default

    private fun SharedPreferences.run(key: String) =
        Run(enum("$key.status", Status.Idle), getLong("$key.acc", 0), getLong("$key.since", 0))

    private fun SharedPreferences.Editor.run(key: String, r: Run) {
        putString("$key.status", r.status.name)
        putLong("$key.acc", r.acc)
        putLong("$key.since", r.since)
    }
}
