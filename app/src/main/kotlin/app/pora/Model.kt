package app.pora

import kotlin.math.max

const val MINUTE = 60_000L
const val ROUNDS = 4

enum class Mode(val title: String) { Clock("Clock"), Focus("Focus"), Timer("Timer"), Stopwatch("Stopwatch") }

enum class Phase(val title: String) { Focus("Focus"), Short("Break"), Long("Long break") }

enum class Status { Idle, Running, Paused, Done }

/** One counter. [acc] is the time before [since]. [since] matters only while the counter runs. */
data class Run(val status: Status = Status.Idle, val acc: Long = 0, val since: Long = 0) {
    fun elapsed(now: Long) = acc + if (status == Status.Running) max(0, now - since) else 0
    val started get() = status == Status.Running || status == Status.Paused
}

/** All the facts that the app must keep. Times are wall-clock milliseconds, so they stay correct after a restart. */
data class AppState(
    val mode: Mode = Mode.Clock,
    val phase: Phase = Phase.Focus,
    /** The focus rounds that are complete, before the current phase. */
    val rounds: Int = 0,
    val focusMinutes: Int = 25,
    val shortMinutes: Int = 5,
    val longMinutes: Int = 15,
    val preset: Int = 10,
    val extra: Int = 0,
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
        (if (m == Mode.Focus) minutes(phase) else preset + extra) * MINUTE

    fun left(m: Mode, now: Long): Long = max(0, total(m) - (run(m)?.elapsed(now) ?: 0))

    /** The phase that comes after this one. */
    val nextPhase
        get() = when {
            phase != Phase.Focus -> Phase.Focus
            rounds + 1 >= ROUNDS -> Phase.Long
            else -> Phase.Short
        }

    private fun advance() = copy(
        phase = nextPhase,
        rounds = when (phase) {
            Phase.Focus -> (rounds + 1).coerceAtMost(ROUNDS)
            Phase.Short -> rounds
            Phase.Long -> 0
        },
    )

    val roundsDone
        get() = (if (phase == Phase.Focus && focus.status == Status.Done) rounds + 1 else rounds).coerceAtMost(ROUNDS)

    /** Show a phase, to set its length or to start with it. Only for a Pomodoro that does not run. */
    fun pick(p: Phase) = if (focus.status == Status.Idle) copy(phase = p) else this

    /** The large round button. */
    fun main(now: Long): AppState {
        val r = run() ?: return this
        return when (r.status) {
            Status.Done ->
                if (mode == Mode.Timer) reset()
                else advance().with(mode, Run(Status.Running, 0, now))
            Status.Running -> with(mode, Run(Status.Paused, r.elapsed(now)))
            else -> with(mode, Run(Status.Running, r.acc, now))
        }
    }

    fun reset() = with(mode, Run()).let { if (mode == Mode.Timer) it.copy(extra = 0) else it }

    /** End this focus phase now. */
    fun skip() = with(Mode.Focus, Run(Status.Done, total(Mode.Focus)))

    /** Go to the next phase, but do not start it. */
    fun notNow() = advance().with(Mode.Focus, Run())

    fun less() = setLength { (it - if (it <= 10) 1 else if (it <= 60) 5 else 15).coerceAtLeast(1) }

    /** More time. A timer that runs gets one more minute. */
    fun more() =
        if (mode == Mode.Timer && timer.started) copy(extra = extra + 1)
        else setLength { (it + if (it < 10) 1 else if (it < 60) 5 else 15).coerceAtMost(720) }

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
