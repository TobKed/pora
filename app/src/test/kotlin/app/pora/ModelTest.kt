package app.pora

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        assertNull(f.progress)
        assertFalse(AppState().at(t0 - 12 * 60 * MINUTE).quietHours)
    }

    @Test fun focusShowsItsEndAndBecomesDone() {
        val s = AppState(mode = Mode.Focus).main(t0)
        assertEquals("Focus until 12:35", s.at(t0).label)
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

    @Test fun fourRoundsThenLongBreakThenStartAgain() {
        var s = AppState(mode = Mode.Focus)
        val phases = mutableListOf<Phase>()
        repeat(8) {
            phases += s.phase
            s = s.skip().notNow()
        }
        val pair = listOf(Phase.Focus, Phase.Short)
        assertEquals(pair + pair + pair + listOf(Phase.Focus, Phase.Long), phases)
        assertEquals(Phase.Focus to 0, s.phase to s.rounds)
        assertEquals(0, s.roundsDone)
    }

    @Test fun roundsDoneCountsAFocusPhaseWhenItEnds() {
        val s = AppState(mode = Mode.Focus)
        assertEquals(0, s.roundsDone)
        assertEquals(1, s.skip().roundsDone)
        assertEquals(1, s.skip().notNow().roundsDone)
        assertEquals(1, s.skip().notNow().skip().notNow().roundsDone)
    }

    @Test fun eachPartOfThePomodoroHasItsOwnLength() {
        var s = AppState(mode = Mode.Focus).more().pick(Phase.Short).more().pick(Phase.Long).less().pick(Phase.Focus)
        assertEquals(listOf(30, 6, 10), Phase.entries.map { s.minutes(it) })
        assertEquals(10, s.preset)
        s = s.main(t0)
        assertEquals("Focus until 12:40", s.at(t0).label)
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

    @Test fun aLookAtTheBreaksDoesNotCountRounds() {
        val s = AppState(mode = Mode.Focus).pick(Phase.Long).pick(Phase.Short)
        assertEquals(0, s.roundsDone)
        assertEquals(0, s.skip().notNow().roundsDone)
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

    @Test fun moreTimeOnARunningTimerDoesNotChangeThePreset() {
        val s = AppState(mode = Mode.Timer).main(t0).more()
        assertEquals("11", s.at(t0).minutes)
        assertEquals("10", s.reset().at(t0).minutes)
        assertEquals("10", s.tick(t0 + 11 * MINUTE).main(t0).at(t0).minutes)
    }

    @Test fun aTimerThatEndsInTheBackgroundComesToTheFront() {
        val s = AppState(mode = Mode.Timer).main(t0).copy(mode = Mode.Clock)
        assertEquals(t0 + 10 * MINUTE, s.nextEnd(t0))
        assertEquals(Mode.Timer, s.tick(t0 + 10 * MINUTE).mode)
    }

    @Test fun stopwatchShowsHoursAndItsStart() {
        val s = AppState(mode = Mode.Stopwatch).main(t0)
        assertTrue(s.at(t0).quietHours)
        val f = s.at(t0 + 83 * MINUTE)
        assertEquals("01:23", "${f.hours}:${f.minutes}")
        assertEquals("Since 12:10", f.label)
    }
}
