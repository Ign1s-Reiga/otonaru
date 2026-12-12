package net.reiga7953.otonaru.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SleepTimerTest {
    private class FakePlayer : AudioPlayer {
        override val state = MutableStateFlow(PlayerState(QueueItem("1", "a", "", "", ""), playing = true, durationMs = 600_000))
        override fun play(queue: List<QueueItem>, index: Int) {}
        override fun toggle() = state.update { it.copy(playing = !it.playing) }
        override fun next() {}
        override fun previous() {}
        override fun seekTo(positionMs: Long) {}
    }

    private fun TestScope.timer(player: AudioPlayer) = SleepTimer(player, backgroundScope, testScheduler.timeSource)

    @Test
    fun pausesWhenTheTimeIsUp() = runTest {
        val player = FakePlayer()
        val timer = timer(player)

        timer.start(1)
        advanceTimeBy(59_000)
        assertTrue(player.state.value.playing)
        assertIs<SleepState.Remaining>(timer.state.value)

        advanceTimeBy(2_000)
        assertFalse(player.state.value.playing)
        assertEquals(null, timer.state.value)
    }

    @Test
    fun pausesWhenTheTrackChangesOrNearlyEnds() = runTest {
        val player = FakePlayer()
        val timer = timer(player)

        timer.startEndOfTrack()
        runCurrent()
        player.state.update { it.copy(positionMs = 590_000) }
        runCurrent()
        assertTrue(player.state.value.playing)

        player.state.update { it.copy(positionMs = 599_500) }
        runCurrent()
        assertFalse(player.state.value.playing)
        assertEquals(null, timer.state.value)
    }

    @Test
    fun cancelKeepsPlaying() = runTest {
        val player = FakePlayer()
        val timer = timer(player)

        timer.start(1)
        advanceTimeBy(10_000)
        timer.cancel()
        advanceTimeBy(120_000)
        assertTrue(player.state.value.playing)
        assertEquals(null, timer.state.value)
    }
}
