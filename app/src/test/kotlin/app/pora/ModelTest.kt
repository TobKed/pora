package app.pora

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {
    // Monday, 28 December 2026, 12:10:00 UTC
    private val t0 = 1_798_459_800_000L
    private fun AppState.at(now: Long) = face(now, ZoneOffset.UTC)

    @Test fun clockShowsTimeAndDate() {
        val f = AppState().at(t0)
        assertEquals("12:10", "${f.hours}:${f.minutes}")
        assertEquals("Monday, 28 December", f.label)
        assertFalse(AppState().at(t0 - 12 * 60 * MINUTE).quietHours)
    }

    @Test fun focusShowsItsEndAndBecomesDone() {
        val s = AppState(mode = Mode.Focus).main(t0)
        assertEquals("Focus 1 of 4 until 12:35", s.at(t0).label)
        assertEquals("25", s.at(t0).minutes)
        assertEquals("25", s.at(t0 + 59_000).minutes)
        assertEquals("01", s.at(t0 + 25 * MINUTE - 1).minutes)
        assertEquals(Status.Running, s.tick(t0 + 25 * MINUTE - 1).focus.status)
        val d = s.tick(t0 + 25 * MINUTE)
        assertEquals(Status.Done, d.focus.status)
        assertEquals("Time for a break", d.at(t0).label)
        assertEquals("05", d.at(t0).minutes)
        assertTrue(d.at(t0).isBreak)
    }

    @Test fun aSessionHasFourRoundsAndThenEnds() {
        var s = AppState(mode = Mode.Focus).main(t0)
        val labels = mutableListOf<String>()
        while (true) {
            labels += s.at(t0).label.substringBefore(" until")
            s = s.skip(t0)
            if (s.sessionOver) break
            s = s.main(t0)
        }
        assertEquals(
            listOf("Focus 1 of 4", "Break", "Focus 2 of 4", "Break", "Focus 3 of 4", "Break", "Focus 4 of 4", "Long break"), labels,
        )
        assertEquals("All 4 rounds done", s.at(t0).label)
        assertFalse(s.canSkip)
        assertEquals(AppState(mode = Mode.Focus), s.main(t0))
    }

    @Test fun startOverClearsTheSessionAtEachPoint() {
        val setup = AppState(mode = Mode.Focus, focusMinutes = 30)
        var s = setup.main(t0)
        while (!s.sessionOver) {
            assertEquals(setup, s.startOver())
            assertEquals(setup, s.main(t0 + MINUTE).startOver())
            s = s.skip(t0)
            assertEquals(setup, s.startOver())
            if (!s.sessionOver) s = s.main(t0)
        }
    }

    @Test fun skipBreakStartsTheNextRound() {
        val done = AppState(mode = Mode.Focus).main(t0).skip(t0)
        assertTrue(done.canSkip)
        val s = done.skip(t0)
        assertEquals("Focus 2 of 4 until 12:35", s.at(t0).label)
        val breakDone = done.main(t0).skip(t0)
        assertEquals("Ready for focus 2 of 4", breakDone.at(t0).label)
        assertFalse(breakDone.canSkip)
        val last = AppState(mode = Mode.Focus, step = 6, focus = Run(Status.Done))
        assertEquals("Time for a long break", last.at(t0).label)
        assertEquals(AppState(mode = Mode.Focus), last.skip(t0))
    }

    @Test fun aSessionStartsWithFocusAlsoWhenTheSetupShowsABreak() {
        val s = AppState(mode = Mode.Focus).pick(Phase.Long)
        assertEquals("15", s.at(t0).minutes)
        assertEquals("Focus 1 of 4 until 12:35", s.main(t0).at(t0).label)
    }

    @Test fun eachPartOfThePomodoroHasItsOwnLength() {
        var s = AppState(mode = Mode.Focus).more().pick(Phase.Short).more().pick(Phase.Long).less().pick(Phase.Focus)
        assertEquals(listOf(30, 6, 10), Phase.entries.map { s.minutes(it) })
        assertEquals(10, s.preset)
        s = s.main(t0)
        assertEquals("Focus 1 of 4 until 12:40", s.at(t0).label)
        s = s.tick(t0 + 30 * MINUTE)
        assertEquals("06", s.at(t0).minutes)
        assertEquals("Break until 12:16", s.main(t0).at(t0).label)
    }

    @Test fun aRunningPomodoroKeepsItsLengthAndPart() {
        val s = AppState(mode = Mode.Focus).main(t0)
        assertEquals(s, s.more())
        assertEquals(s, s.less())
        assertEquals(s, s.pick(Phase.Long))
    }

    @Test fun pauseKeepsTheTime() {
        val s = AppState(mode = Mode.Timer).main(t0).main(t0 + 4 * MINUTE)
        assertEquals("06", s.at(t0 + 60 * MINUTE).minutes)
        val again = s.main(t0 + 60 * MINUTE)
        assertEquals("Timer until 13:16", again.at(t0 + 60 * MINUTE).label)
    }

    @Test fun timerStepsGrowAndHaveLimits() {
        fun walk(from: Int, step: (AppState) -> AppState) =
            generateSequence(AppState(mode = Mode.Timer, preset = from)) { step(it) }.take(4).map { it.preset }.toList()
        assertEquals(listOf(9, 10, 15, 20), walk(9) { it.more() })
        assertEquals(listOf(55, 60, 75, 90), walk(55) { it.more() })
        assertEquals(listOf(75, 60, 55, 50), walk(75) { it.less() })
        assertEquals(listOf(2, 1, 1, 1), walk(2) { it.less() })
        assertEquals(listOf(705, 720, 720, 720), walk(705) { it.more() })
    }

    @Test fun aSwipeSetsTheLengthBeforeTheStart() {
        val s = AppState(mode = Mode.Timer)
        assertEquals(13, s.adjust(3).preset)
        assertEquals(1, s.adjust(-30).preset)
        assertEquals(70, s.adjust(60).preset)
        assertEquals(10, s.adjust(-60).preset)
        assertEquals(720, s.copy(preset = 715).adjust(9).preset)
        assertEquals(700, s.copy(preset = 700).adjust(60).preset)
        val f = AppState(mode = Mode.Focus).adjust(7).pick(Phase.Short).adjust(-2)
        assertEquals(listOf(32, 3, 15), Phase.entries.map { f.minutes(it) })
    }

    @Test fun theTimeIsLockedAfterTheStart() {
        for (mode in listOf(Mode.Timer, Mode.Focus)) {
            val running = AppState(mode = mode).main(t0)
            val paused = running.main(t0 + MINUTE)
            val done = running.tick(t0 + 60 * MINUTE)
            assertEquals(listOf(Status.Running, Status.Paused, Status.Done), listOf(running, paused, done).map { it.run()?.status })
            for (s in listOf(running, paused, done)) {
                assertFalse(s.adjustable)
                assertEquals(s, s.adjust(5))
                assertEquals(s, s.adjust(60))
                assertEquals(s, s.less())
                assertEquals(s, s.more())
            }
        }
        for (mode in listOf(Mode.Clock, Mode.Stopwatch)) assertEquals(AppState(mode = mode), AppState(mode = mode).adjust(5))
    }

    @Test fun aTimerThatEndsInTheBackgroundComesToTheFront() {
        val s = AppState(mode = Mode.Timer).main(t0).copy(mode = Mode.Clock)
        assertEquals(t0 + 10 * MINUTE, s.nextEnd(t0))
        assertEquals(Mode.Timer, s.tick(t0 + 10 * MINUTE).mode)
    }

    @Test fun aNewClockTimeDoesNotChangeACounter() {
        val s = AppState(mode = Mode.Timer).main(t0).copy(mode = Mode.Focus).main(t0).copy(mode = Mode.Stopwatch).main(t0)
        for (by in listOf(-60 * MINUTE, 30 * MINUTE)) {
            val moved = s.moveClock(by)
            val now = t0 + 3 * MINUTE + by
            assertEquals(7 * MINUTE, moved.left(Mode.Timer, now))
            assertEquals(22 * MINUTE, moved.left(Mode.Focus, now))
            assertEquals(3 * MINUTE, moved.stopwatch.elapsed(now))
            assertEquals(now + 7 * MINUTE, moved.nextEnd(now))
        }
        val paused = s.copy(timer = Run(Status.Paused, MINUTE), focus = Run(), stopwatch = Run())
        assertEquals(paused, paused.moveClock(MINUTE))
    }

    @Test fun theNextPartStartsAlsoWhenTheTimerEndedBefore() {
        val both = AppState(mode = Mode.Timer).main(t0).copy(mode = Mode.Focus).main(t0)
        val timerDone = both.tick(t0 + 10 * MINUTE)
        assertEquals(Mode.Timer, timerDone.mode)
        assertEquals(t0 + 25 * MINUTE, timerDone.nextEnd(t0 + 10 * MINUTE))
        val bothDone = timerDone.tick(t0 + 25 * MINUTE)
        assertEquals("Start break", bothDone.nextAction)
        val next = bothDone.main(t0 + 25 * MINUTE)
        assertEquals(Status.Running, next.focus.status)
        // The timer is still done, so the state alone does not tell that the alert is over.
        assertTrue(next.hasEnded)
        assertEquals(t0 + 30 * MINUTE, next.nextEnd(t0 + 25 * MINUTE))
    }

    @Test fun theNamesOfTheModesNeverCoverTheButtons() {
        // Width of the names with normal and with very large system text.
        val normal = 234f
        val large = 306f
        fun scale(w: Int, h: Int, text: Float) = Frame(w.toFloat(), h.toFloat()).run { tabScale(text, if (wide) 92f else 86f) }
        for ((w, h) in listOf(411 to 914, 360 to 640, 390 to 844, 914 to 411, 640 to 360)) assertEquals(1f, scale(w, h, normal), 0f)
        assertEquals(0.84f, scale(360, 640, large), 0.01f)
        assertEquals(1f, scale(411, 914, large), 0f)
        for ((w, h) in listOf(411 to 420, 411 to 400, 300 to 250)) assertEquals(0f, scale(w, h, normal), 0f)
    }

    @Test fun progressGoesFromZeroToOne() {
        val s = AppState(mode = Mode.Timer).main(t0)
        assertEquals(0f, s.progress(t0), 0f)
        assertEquals(0.5f, s.progress(t0 + 5 * MINUTE), 0.001f)
        assertEquals(1f, s.progress(t0 + 20 * MINUTE), 0f)
    }

    @Test fun stopwatchShowsHoursAndItsStart() {
        val s = AppState(mode = Mode.Stopwatch).main(t0)
        assertTrue(s.at(t0).quietHours)
        val f = s.at(t0 + 83 * MINUTE)
        assertEquals("01:23", "${f.hours}:${f.minutes}")
        assertEquals("Since 12:10", f.label)
    }

    @Test fun anAlertIsOnlyForACounterThatEndedAShortTimeAgo() {
        val s = AppState(mode = Mode.Timer, preset = 10).main(t0)
        val end = t0 + 10 * MINUTE
        assertFalse(s.endsNow(end - 1, MINUTE))
        assertTrue(s.endsNow(end, MINUTE))
        assertFalse(s.endsNow(end + 2 * MINUTE, MINUTE))
        assertFalse(s.tick(end).endsNow(end, MINUTE))
        assertFalse(s.main(t0 + MINUTE).endsNow(end, MINUTE))
    }

    @Test fun theNextActionAgreesWithTheNextPart() {
        val focusDone = AppState(mode = Mode.Focus).main(t0).skip(t0)
        assertEquals("Start break", focusDone.nextAction)
        assertEquals("Start focus", focusDone.main(t0).skip(t0).nextAction)
        assertEquals("Done", AppState(mode = Mode.Focus, step = 7, focus = Run(Status.Done)).nextAction)
        assertEquals("Done", AppState(mode = Mode.Timer).main(t0).tick(t0 + 10 * MINUTE).nextAction)
    }
}
