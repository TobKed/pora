package app.pora

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the screen shows at one moment. It has no layout and no colors. */
data class Face(
    val hours: String,
    val minutes: String,
    val label: String,
    /** The empty 00 hours of a counter. */
    val quietHours: Boolean,
    /** The part of the current counter that is complete, from 0 to 1. Null when there is no such counter. */
    val progress: Float?,
    /** A break runs, or a break is next. */
    val isBreak: Boolean,
)

private val time = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
private val date = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.UK)

fun AppState.face(now: Long, zone: ZoneId = ZoneId.systemDefault()): Face {
    fun at(ms: Long): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(zone)
    val status = run()?.status
    val done = status == Status.Done
    val coming = if (done && mode == Mode.Focus) nextPhase else phase
    val total: Int
    val label: String
    var progress: Float? = null

    when (mode) {
        Mode.Clock -> {
            val t = at(now)
            total = t.hour * 60 + t.minute
            label = date.format(t)
        }
        Mode.Stopwatch -> {
            val e = stopwatch.elapsed(now)
            total = (e / MINUTE).toInt()
            label = when (status) {
                Status.Running -> "Since ${time.format(at(now - e))}"
                Status.Paused -> "Paused"
                else -> mode.title
            }
        }
        Mode.Focus, Mode.Timer -> {
            val left = left(mode, now)
            total = if (done && mode == Mode.Focus) (coming?.let(::minutes) ?: 0) else ((left + MINUTE - 1) / MINUTE).toInt()
            if (!done) progress = 1f - left.toFloat() / total(mode)
            val name = when {
                mode == Mode.Timer -> mode.title
                phase == Phase.Focus && status != Status.Idle -> "Focus $round of $ROUNDS"
                else -> phase.title
            }
            label = when (status) {
                Status.Running -> "$name until ${time.format(at(now + left))}"
                Status.Paused -> "$name, paused"
                Status.Done -> when {
                    mode == Mode.Timer -> "Time's up"
                    coming == null -> "All $ROUNDS rounds done"
                    coming == Phase.Focus -> "Ready for focus ${round + 1} of $ROUNDS"
                    coming == Phase.Long -> "Time for a long break"
                    else -> "Time for a break"
                }
                else -> name
            }
        }
    }
    val hh = "%02d".format(Locale.ROOT, total / 60 % 100)
    return Face(
        hours = hh,
        minutes = "%02d".format(Locale.ROOT, total % 60),
        label = label,
        quietHours = mode != Mode.Clock && hh == "00",
        progress = progress,
        isBreak = mode == Mode.Focus && status != Status.Idle && coming != null && coming != Phase.Focus,
    )
}
