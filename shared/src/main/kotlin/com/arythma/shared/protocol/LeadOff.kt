package com.arythma.shared.protocol

/** ECG lead-off flags: 0 = electrode in contact, positive = no contact (SDK sample uses 5), negative = not reported. */
object LeadOff {
    const val CONTACT = 0
    const val NOT_REPORTED = -1
    private const val ASSUMED_OFF = 5

    fun isReported(flag: Int): Boolean = flag >= 0

    /** The SDK reports lead-off on the first point of each ECG event only, so unreported points inherit the last report. */
    fun effective(flags: IntArray): IntArray {
        var last = ASSUMED_OFF
        return IntArray(flags.size) { i ->
            if (isReported(flags[i])) last = flags[i]
            last
        }
    }

    fun fraction(flags: IntArray): Float =
        if (flags.isEmpty()) 0f else effective(flags).count { it != CONTACT }.toFloat() / flags.size
}
