package com.kivboard.android

import kotlin.math.roundToInt

internal fun touchProfileKey(landscape: Boolean, split: Boolean, hand: Int, rows: List<String> = qwertyRows): String {
    val posture = when {
        landscape -> if (split) "split" else "landscape"
        hand == 1 -> "left"
        hand == 2 -> "right"
        else -> "portrait"
    }
    // Identify custom layouts without storing their letter sequences here.
    val layout = letterPresets.entries.firstOrNull { it.value == rows }?.key ?: "custom_${rows.hashCode()}"
    return "touch_v2_${posture}_$layout"
}

// Rust Profile: eight pairs of sample weight and normalized mean displacement.
// Never store the positions, timing, sequence or identities of individual taps.
internal class TouchProfile(saved: String?) {
    val state = FloatArray(16)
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

    // Space already has a wider static target. Only extend it into the
    // period's left fringe when repeated right-thumb taps drift right.
    fun spaceExtension(periodWidth: Int): Float {
        val samples = state[4]
        if (samples < 6f) return 0f
        val bias = state[5] * (samples / 10f).coerceAtMost(1f)
        return ((bias - 0.028f) * 1.5f).coerceIn(0f, 0.12f) * periodWidth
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
