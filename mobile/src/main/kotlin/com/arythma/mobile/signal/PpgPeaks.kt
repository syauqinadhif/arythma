package com.arythma.mobile.signal

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/** Twin of `arythma_ml.ppg`; beat time is the steepest point of each systolic upstroke. */
object PpgPeaks {
    const val MIN_PEAK_DISTANCE_S = 0.33
    const val MIN_PEAK_HEIGHT_FRAC = 0.3
    const val ARTIFACT_HEIGHT_FACTOR = 3.0
    const val UPSTROKE_SEARCH_S = 0.6
    const val PPI_MIN_MS = 300.0
    const val PPI_MAX_MS = 2000.0
    const val MISSED_BEAT_FACTOR = 1.7
    const val MISSED_BEAT_MIN_INTERVALS = 4

    class Beats(val timesS: DoubleArray, val artifact: BooleanArray)

    fun bandpass(x: DoubleArray, fs: Int): DoubleArray {
        if (x.isEmpty()) return x
        val mean = x.average()
        val centred = DoubleArray(x.size) { x[it] - mean }
        return Preprocess.filtfiltSos(centred, PpgFilters.sosFor(fs), Preprocess.filtfiltPadlen(x.size, fs.toDouble()))
    }

    fun peakIndices(y: DoubleArray, fs: Double): IntArray {
        val cand = (1 until y.size - 1).filter { y[it] > y[it - 1] && y[it] >= y[it + 1] && y[it] > 0.0 }
        val minDist = ceil(MIN_PEAK_DISTANCE_S * fs).toInt()
        val kept = ArrayList<Int>()
        for (i in cand.sortedWith(compareBy<Int>({ -y[it] }, { it }))) {
            if (kept.all { abs(i - it) >= minDist }) kept += i
        }
        if (kept.isEmpty()) return IntArray(0)
        val ref = median(DoubleArray(kept.size) { y[kept[it]] })
        return kept.filter { y[it] >= MIN_PEAK_HEIGHT_FRAC * ref }.sorted().toIntArray()
    }

    fun beats(x: DoubleArray, fs: Int, invert: Boolean): Beats {
        val f = bandpass(x, fs)
        val y = if (invert) DoubleArray(f.size) { -f[it] } else f
        val idx = peakIndices(y, fs.toDouble())
        if (idx.isEmpty()) return Beats(DoubleArray(0), BooleanArray(0))
        val dy = DoubleArray(max(0, y.size - 1)) { y[it + 1] - y[it] }
        val search = ceil(UPSTROKE_SEARCH_S * fs).toInt()
        val times = DoubleArray(idx.size) { j ->
            val i = idx[j]
            val lo = if (j > 0) idx[j - 1] else max(0, i - search)
            if (i <= lo) {
                i.toDouble() / fs
            } else {
                var k = 0
                for (s in 1 until i - lo) if (dy[lo + s] > dy[lo + k]) k = s
                val m = lo + k
                val off = if (k > 0 && k < i - lo - 1) parabolic(dy[m - 1], dy[m], dy[m + 1]) else 0.0
                (m + 0.5 + off) / fs
            }
        }
        val med = median(DoubleArray(idx.size) { y[idx[it]] })
        return Beats(times, BooleanArray(idx.size) { y[idx[it]] > ARTIFACT_HEIGHT_FACTOR * med })
    }

    fun ppiMs(b: Beats): DoubleArray {
        if (b.timesS.size < 2) return DoubleArray(0)
        val d = DoubleArray(b.timesS.size - 1) { (b.timesS[it + 1] - b.timesS[it]) * 1000.0 }
        val ok = BooleanArray(d.size) {
            !(b.artifact[it] || b.artifact[it + 1]) && d[it] >= PPI_MIN_MS && d[it] <= PPI_MAX_MS
        }
        val kept = d.filterIndexed { i, _ -> ok[i] }
        if (kept.size >= MISSED_BEAT_MIN_INTERVALS) {
            val limit = MISSED_BEAT_FACTOR * median(kept.toDoubleArray())
            for (i in d.indices) if (d[i] > limit) ok[i] = false
        }
        return d.filterIndexed { i, _ -> ok[i] }.toDoubleArray()
    }

    fun ppiFromPpg(x: DoubleArray, fs: Int, invert: Boolean): DoubleArray = ppiMs(beats(x, fs, invert))

    private fun parabolic(a: Double, b: Double, c: Double): Double {
        val den = a - 2.0 * b + c
        return if (den != 0.0) 0.5 * (a - c) / den else 0.0
    }

    private fun median(v: DoubleArray): Double {
        val s = v.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else 0.5 * (s[n / 2 - 1] + s[n / 2])
    }
}

/** Butterworth order 2 band-pass 0.5–4 Hz from `scipy.signal.butter` (see ml/golden/ppg.json). */
object PpgFilters {
    val SOS_25: Array<DoubleArray> = arrayOf(
        doubleArrayOf(
            0.11735103672460913,
            0.23470207344921826,
            0.11735103672460913,
            1.0,
            -0.8071314388538938,
            0.34797343307831957
        ),
        doubleArrayOf(1.0, -2.0, 1.0, 1.0, -1.8291984415883695, 0.846721328641201)
    )

    fun sosFor(fs: Int): Array<DoubleArray> = when (fs) {
        25 -> SOS_25
        else -> throw IllegalArgumentException("no PPG filter designed for $fs Hz")
    }
}
