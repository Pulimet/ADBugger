package model

import kotlin.math.abs

/** A touchscreen input device from `getevent -lp`, with the largest X and Y position it reports. */
data class TouchDevice(val path: String, val maxX: Int, val maxY: Int) {
    companion object {
        const val LIST_COMMAND = "getevent -lp"

        private val DEVICE = Regex("""^add device \d+:\s*(\S+)""")
        private val DIRECT = "INPUT_PROP_DIRECT"
        private val AXIS = Regex("""(ABS_MT_POSITION_[XY])\s*:.*\bmax (\d+)""")

        /**
         * The touchscreen in `getevent -lp` [lines]: the device with multi-touch X and Y positions,
         * preferring one flagged as a direct input (a screen) over touchpads or styluses.
         */
        fun parse(lines: List<String>): TouchDevice? {
            val found = mutableListOf<Pair<TouchDevice, Boolean>>()
            var path: String? = null
            var maxX: Int? = null
            var maxY: Int? = null
            var direct = false

            fun finishDevice() {
                val p = path
                val x = maxX
                val y = maxY
                if (p != null && x != null && y != null && x > 0 && y > 0) found += TouchDevice(p, x, y) to direct
            }
            for (line in lines) {
                DEVICE.find(line.trim())?.let {
                    finishDevice()
                    path = it.groupValues[1]
                    maxX = null
                    maxY = null
                    direct = false
                }
                if (line.contains(DIRECT)) direct = true
                AXIS.find(line)?.let {
                    val max = it.groupValues[2].toInt()
                    if (it.groupValues[1].endsWith("X")) maxX = max else maxY = max
                }
            }
            finishDevice()
            return (found.firstOrNull { it.second } ?: found.firstOrNull())?.first
        }
    }

    fun streamCommand() = "getevent -lt $path"
}

/** A gesture made on the device: the step to record and how long the finger was down. */
data class RecordedTouch(val step: MacroStep, val durationMs: Long)

/**
 * Turns `getevent -lt` lines from a [TouchDevice] into taps and swipes, following the first finger only.
 * Positions are stored as screen fractions, so the device's natural orientation is assumed.
 */
class TouchRecorder(private val device: TouchDevice) {
    private var slot = 0
    private var touchSlot: Int? = null
    private var startMs = 0L
    private var start: Pair<Int, Int>? = null

    // The kernel only reports axes that changed, so the last position of each slot carries over between touches
    private val lastX = mutableMapOf<Int, Int>()
    private val lastY = mutableMapOf<Int, Int>()

    /** Feeds one line; returns the finished gesture when the finger lifts. */
    fun feed(line: String): RecordedTouch? {
        val match = EVENT.find(line) ?: return null
        val (seconds, micros, type, code, value) = match.destructured
        val timeMs = seconds.toLong() * 1000 + micros.padEnd(6, '0').take(6).toLong() / 1000
        when {
            type == "EV_SYN" && code == "SYN_REPORT" -> if (touchSlot != null && start == null) start = position(touchSlot!!)
            type != "EV_ABS" -> {}
            code == "ABS_MT_SLOT" -> slot = value.toIntOrNull(16) ?: slot
            code == "ABS_MT_TRACKING_ID" -> {
                val lifted = value.equals("ffffffff", ignoreCase = true)
                if (!lifted && touchSlot == null) {
                    touchSlot = slot
                    startMs = timeMs
                    start = null
                } else if (lifted && touchSlot == slot) {
                    touchSlot = null
                    return finish(timeMs - startMs)
                }
            }

            code == "ABS_MT_POSITION_X" -> value.toIntOrNull(16)?.let { lastX[slot] = it }
            code == "ABS_MT_POSITION_Y" -> value.toIntOrNull(16)?.let { lastY[slot] = it }
        }
        return null
    }

    private fun position(slot: Int): Pair<Int, Int>? {
        val x = lastX[slot] ?: return null
        val y = lastY[slot] ?: return null
        return fraction(x, device.maxX) to fraction(y, device.maxY)
    }

    private fun finish(durationMs: Long): RecordedTouch? {
        val end = position(slot) ?: return null
        val (x1, y1) = start ?: end
        val (x2, y2) = end
        val moved = abs(x2 - x1) > TAP_SLOP || abs(y2 - y1) > TAP_SLOP
        val step = if (!moved && durationMs < LONG_PRESS_MS) MacroStep.Tap(x1, y1)
        // A press without movement is replayed as a swipe in place, which Android treats as a long press
        else if (!moved) MacroStep.Swipe(x1, y1, x1, y1, durationMs.toInt())
        else MacroStep.Swipe(x1, y1, x2, y2, durationMs.coerceAtLeast(1).toInt())
        return RecordedTouch(step, durationMs)
    }

    private fun fraction(position: Int, max: Int) = MacroStep.fraction(position, max + 1)

    companion object {
        /** Movement below 1% of the screen still counts as a tap. */
        const val TAP_SLOP = 100
        const val LONG_PRESS_MS = 500L

        private val EVENT = Regex("""^\[\s*(\d+)\.(\d+)]\s+(?:/\S+:\s+)?(\S+)\s+(\S+)\s+(\S+)""")
    }
}
