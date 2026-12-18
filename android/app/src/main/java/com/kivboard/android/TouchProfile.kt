package com.kivboard.android

import kotlin.math.roundToInt

internal fun touchProfileKey(landscape: Boolean, split: Boolean, hand: Int): String =
    "touch_v1_" + when {
        landscape -> if (split) "split" else "landscape"
        hand == 1 -> "left"
        hand == 2 -> "right"
        else -> "portrait"
    }

// Rust Profile: seven pairs of sample weight and normalized mean displacement.
// Never store the positions, timing, sequence or identities of individual taps.
internal class TouchProfile(saved: String?) {
    val state = FloatArray(14)
    private val previous = FloatArray(state.size)
    private var lastTap: Long? = null
    var dirty = false
        private set

    init {
        val fields = saved?.split(',')
        if (fields?.size == state.size) {
            for (i in state.indices step 2) {
                val count = fields[i].toIntOrNull() ?: continue
                val mean = fields[i + 1].toIntOrNull() ?: continue
                if (count in 6..20 && mean in -350..350) {
                    state[i] = count.toFloat()
                    state[i + 1] = mean / 1000f
                }
            }
        }
    }

    fun beforeTap(now: Long) {
        state.copyInto(previous)
        lastTap = now
        dirty = true
    }

    fun interrupt(backspace: Boolean = false, now: Long = 0) {
        val time = lastTap
        lastTap = null
        if (backspace && time != null && now - time in 0L..1500L) {
            previous.copyInto(state)
        }
    }

    fun checkpoint(): String? {
        interrupt()
        dirty = false
        if (state[0] < 6f) return null
        return state.indices.joinToString(",") { i ->
            when {
                i % 2 == 0 -> if (state[i] >= 6f) state[i].toInt().toString() else "0"
                state[i - 1] < 6f -> "0"
                else -> (state[i] * 1000).roundToInt().toString()
            }
        }
    }
}
