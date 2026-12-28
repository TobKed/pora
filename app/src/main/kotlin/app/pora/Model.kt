package app.pora

import kotlin.math.max

const val MINUTE = 60_000L
const val MAX_MINUTES = 720

enum class Mode(val title: String) { Clock("Clock"), Focus("Pomodoro"), Timer("Timer"), Stopwatch("Stopwatch") }

enum class Phase(val title: String) { Focus("Focus"), Short("Break"), Long("Long break") }

/** A full session, in order. */
val SESSION = List(3) { listOf(Phase.Focus, Phase.Short) }.flatten() + Phase.Focus + Phase.Long
const val ROUNDS = 4

enum class Status { Idle, Running, Paused, Done }

/** One counter. [acc] is the time before [since]. [since] matters only while the counter runs. */
data class Run(val status: Status = Status.Idle, val acc: Long = 0, val since: Long = 0) {
    fun elapsed(now: Long) = acc + if (status == Status.Running) max(0, now - since) else 0
    val started get() = status == Status.Running || status == Status.Paused
}

/** All the facts that the app must keep. Times are wall-clock milliseconds, so they stay correct after a restart. */
data class AppState(
    val mode: Mode = Mode.Clock,
    /** The part whose length the setup shows. */
    val edit: Phase = Phase.Focus,
    /** The place in [SESSION]. */
    val step: Int = 0,
    val focusMinutes: Int = 25,
    val shortMinutes: Int = 5,
    val longMinutes: Int = 15,
    val preset: Int = 10,
    /** The minutes that a swipe added to, or removed from, a counter that started. They do not change the saved length. */
    val extra: Int = 0,
    val focusExtra: Int = 0,
    val focus: Run = Run(),
    val timer: Run = Run(),
    val stopwatch: Run = Run(),
) {
    fun run(m: Mode = mode) = when (m) {
        Mode.Clock -> null
        Mode.Focus -> focus
        Mode.Timer -> timer
        Mode.Stopwatch -> stopwatch
    }

    private fun with(m: Mode, r: Run) = when (m) {
        Mode.Clock -> this
        Mode.Focus -> copy(focus = r)
        Mode.Timer -> copy(timer = r)
        Mode.Stopwatch -> copy(stopwatch = r)
    }

    fun minutes(p: Phase) = when (p) {
        Phase.Focus -> focusMinutes
        Phase.Short -> shortMinutes
        Phase.Long -> longMinutes
    }

    /** The full length of the focus phase or of the timer. */
    fun total(m: Mode = mode): Long =
        (if (m == Mode.Focus) minutes(phase) + focusExtra else preset + extra) * MINUTE

    fun left(m: Mode, now: Long): Long = max(0, total(m) - (run(m)?.elapsed(now) ?: 0))

    /** The part that runs now. In the setup, it is the part that the screen shows. */
    val phase get() = if (focus.status == Status.Idle) edit else SESSION[step]

    /** The part that comes after this one. Null at the end of the session. */
    val nextPhase get() = SESSION.getOrNull(step + 1)

    /** From 1 to 4. A break belongs to the round before it. */
    val round get() = step / 2 + 1

    /** All rounds and the long break are complete. */
    val sessionOver get() = focus.status == Status.Done && nextPhase == null

    /** Skip has no use before the start, and when the next part is focus or the end. */
    val canSkip
        get() = when (focus.status) {
            Status.Idle -> false
            Status.Done -> nextPhase != null && nextPhase != Phase.Focus
            else -> true
        }

    /** Start a part. After the last part, go back to the setup. */
    private fun goTo(step: Int, now: Long) =
        if (step in SESSION.indices) copy(step = step, focusExtra = 0, focus = Run(Status.Running, 0, now))
        else startOver()

    /** End the session and go back to the setup. The lengths stay. */
    fun startOver() = copy(step = 0, edit = Phase.Focus, focusExtra = 0, focus = Run())

    /** The large round button. */
    fun main(now: Long): AppState {
        val r = run() ?: return this
        return when (r.status) {
            Status.Done ->
                if (mode == Mode.Timer) reset()
                else goTo(step + 1, now)
            Status.Running -> with(mode, Run(Status.Paused, r.elapsed(now)))
            // A session always starts with focus, also when the setup shows a break.
            else -> if (mode == Mode.Focus && r.status == Status.Idle) goTo(0, now)
            else with(mode, Run(Status.Running, r.acc, now))
        }
    }

    fun reset() = when (mode) {
        Mode.Focus -> startOver()
        Mode.Timer -> copy(timer = Run(), extra = 0)
        else -> with(mode, Run())
    }

    /** End the part that runs. When a break is next, skip that break and start the next focus round. */
    fun skip(now: Long) = when {
        !canSkip -> this
        focus.status == Status.Done -> goTo(step + 2, now)
        else -> copy(focus = Run(Status.Done, total(Mode.Focus)))
    }

    /** Show a part in the setup, to change its length. */
    fun pick(p: Phase) = if (focus.status == Status.Idle) copy(edit = p) else this

    fun less() = setLength { (it - if (it <= 10) 1 else if (it <= 60) 5 else 15).coerceAtLeast(1) }

    fun more() = setLength { (it + if (it < 10) 1 else if (it < 60) 5 else 15).coerceAtMost(MAX_MINUTES) }

    val adjustable get() = (mode == Mode.Focus || mode == Mode.Timer) && run()?.status != Status.Done

    /**
     * A swipe on the digits. Before the start it changes the length. After the start it changes the time that is left.
     * A step of one hour that does not fit does nothing. Smaller steps stop at the limit.
     */
    fun adjust(minutes: Int, now: Long): AppState {
        if (!adjustable) return this
        fun fit(from: Int): Int {
            val to = from + minutes
            return if (to in 1..MAX_MINUTES) to
            else if (minutes % 60 == 0) from
            else to.coerceIn(1, maxOf(from, MAX_MINUTES))
        }
        if (run()?.status == Status.Idle) return setLength(::fit)
        // The number on the screen, so 4:30 counts as 5.
        val shown = ((left(mode, now) + MINUTE - 1) / MINUTE).toInt()
        val change = fit(shown) - shown
        return if (mode == Mode.Timer) copy(extra = extra + change) else copy(focusExtra = focusExtra + change)
    }

    /** Change the length that the screen shows. Only for a counter that did not start. */
    private fun setLength(change: (Int) -> Int) = when {
        run()?.status != Status.Idle -> this
        mode == Mode.Timer -> copy(preset = change(preset))
        mode != Mode.Focus -> this
        else -> when (phase) {
            Phase.Focus -> copy(focusMinutes = change(focusMinutes))
            Phase.Short -> copy(shortMinutes = change(shortMinutes))
            Phase.Long -> copy(longMinutes = change(longMinutes))
        }
    }

    /** True when a counter that still runs reached zero a short time ago. */
    fun endsNow(now: Long, late: Long) = listOf(Mode.Focus, Mode.Timer).any { m ->
        run(m)!!.let { it.status == Status.Running && it.elapsed(now) - total(m) in 0..late }
    }

    /** A counter ended, and nobody pressed the large button after that. */
    val hasEnded get() = focus.status == Status.Done || timer.status == Status.Done

    /** The name of the large button after the end of a counter. */
    val nextAction
        get() = when {
            mode == Mode.Timer || sessionOver -> "Done"
            nextPhase == Phase.Focus -> "Start focus"
            else -> "Start break"
        }

    /** Move each counter that reached zero to Done, and show it. */
    fun tick(now: Long): AppState {
        var s = this
        for (m in listOf(Mode.Focus, Mode.Timer)) {
            if (s.run(m)?.status == Status.Running && s.left(m, now) == 0L) {
                s = s.with(m, Run(Status.Done, s.total(m))).copy(mode = m)
            }
        }
        return s
    }

    /** The time of the next counter that will reach zero, or null. */
    fun nextEnd(now: Long): Long? = listOf(Mode.Focus, Mode.Timer)
        .filter { run(it)?.status == Status.Running }
        .minOfOrNull { now + left(it, now) }
}
