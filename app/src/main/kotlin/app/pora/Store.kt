package app.pora

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** Keeps the state on the phone, so a running timer is still correct after the app closes. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("state", Context.MODE_PRIVATE)

    fun load() = AppState(
        mode = prefs.enum("mode", Mode.Clock),
        phase = prefs.enum("phase", Phase.Focus),
        rounds = prefs.getInt("rounds", 0),
        focusMinutes = prefs.getInt("focusMinutes", 25),
        shortMinutes = prefs.getInt("shortMinutes", 5),
        longMinutes = prefs.getInt("longMinutes", 15),
        preset = prefs.getInt("preset", 10),
        extra = prefs.getInt("extra", 0),
        focusExtra = prefs.getInt("focusExtra", 0),
        focus = prefs.run("focus"),
        timer = prefs.run("timer"),
        stopwatch = prefs.run("stopwatch"),
    )

    fun save(s: AppState) = prefs.edit {
        putString("mode", s.mode.name)
        putString("phase", s.phase.name)
        putInt("rounds", s.rounds)
        putInt("focusMinutes", s.focusMinutes)
        putInt("shortMinutes", s.shortMinutes)
        putInt("longMinutes", s.longMinutes)
        putInt("preset", s.preset)
        putInt("extra", s.extra)
        putInt("focusExtra", s.focusExtra)
        run("focus", s.focus)
        run("timer", s.timer)
        run("stopwatch", s.stopwatch)
    }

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
