package net.reiga7953.otonaru.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

sealed interface SleepState {
    data class Remaining(val time: Duration) : SleepState
    data object EndOfTrack : SleepState
}

/**
 * 決めた時間がたつか今の曲が終わったら再生を止める。
 * Android は画面を閉じても動き続けるよう、プレーヤーと一緒に Application が持つ。
 */
class SleepTimer(
    private val player: AudioPlayer,
    private val scope: CoroutineScope,
    private val clock: TimeSource = TimeSource.Monotonic,
) {
    private val _state = MutableStateFlow<SleepState?>(null)

    /** null は止まっている。 */
    val state: StateFlow<SleepState?> = _state.asStateFlow()
    private var job: Job? = null

    fun start(minutes: Int) = run {
        val end = clock.markNow() + minutes.minutes
        while (end.hasNotPassedNow()) {
            _state.value = SleepState.Remaining(-end.elapsedNow())
            delay(1.seconds)
        }
    }

    /** 曲が変わる（次の曲へ進む）か、終わりの 1 秒前まで来たら止める。状態の更新は 0.5 秒ごとなので、その手前で拾う。 */
    fun startEndOfTrack() = run {
        _state.value = SleepState.EndOfTrack
        val id = player.state.value.item?.id
        player.state.first { it.item?.id != id || (it.durationMs > 0 && it.positionMs >= it.durationMs - 1000) }
    }

    fun cancel() {
        job?.cancel()
        _state.value = null
    }

    private fun run(wait: suspend () -> Unit) {
        job?.cancel()
        job = scope.launch {
            wait()
            if (player.state.value.playing) player.toggle()
            _state.value = null
        }
    }
}
