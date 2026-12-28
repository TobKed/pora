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
        round = prefs.getInt("round", 1),
        preset = prefs.getInt("preset", 10),
        extra = prefs.getInt("extra", 0),
        focus = prefs.run("focus"),
        timer = prefs.run("timer"),
        stopwatch = prefs.run("stopwatch"),
    )

    fun save(s: AppState) = prefs.edit {
        putString("mode", s.mode.name)
        putString("phase", s.phase.name)
        putInt("round", s.round)
        putInt("preset", s.preset)
        putInt("extra", s.extra)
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
