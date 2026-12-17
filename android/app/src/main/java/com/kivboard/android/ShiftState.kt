package com.kivboard.android

internal class ShiftState(private val doubleTapMs: Long) {
    private var automatic = false
    private var manual: Boolean? = null
    private var lastTap: Long? = null
    var locked = false
        private set
    val shifted get() = locked || (manual ?: automatic)
    val singleShift get() = !locked && manual == true

    fun tap(now: Long) {
        val previous = lastTap
        lastTap = null
        when {
            locked -> {
                locked = false
                manual = false
            }
            previous != null && now - previous in 0..doubleTapMs -> {
                locked = true
                manual = null
            }
            else -> {
                manual = !shifted
                lastTap = now
            }
        }
    }

    fun interruptDoubleTap() { lastTap = null }

    fun setAutomatic(active: Boolean) {
        if (automatic != active) {
            automatic = active
            manual = null
        }
    }

    fun clearManual() {
        interruptDoubleTap()
        manual = null
    }

    fun consume() {
        clearManual()
        automatic = false
    }

    fun reset() {
        consume()
        locked = false
    }
}
