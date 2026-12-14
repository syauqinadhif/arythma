package com.arythma.mobile.signal

import com.arythma.shared.SignalConfig
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Kotlin twin of `ml/src/arythma_ml/preprocess.py`; parity is checked against `ml/golden/preprocess.json`. */
object Preprocess {
    fun resampleLinear(x: DoubleArray, fsIn: Double, fsOut: Double): DoubleArray {
        require(fsIn > 0 && fsOut > 0) { "sampling rates must be positive" }
        val nOut = floor(x.size * fsOut / fsIn + 1e-9).toInt()
        if (nOut == 0 || x.isEmpty()) return DoubleArray(0)
        val ratio = fsIn / fsOut
        val last = x.size - 1
        return DoubleArray(nOut) { k ->
            val pos = k * ratio
            val i0 = min(floor(pos).toInt(), last)
            val i1 = min(i0 + 1, last)
            x[i0] + (x[i1] - x[i0]) * (pos - i0)
        }
    }

    /** Rows `[b0, b1, b2, 1, a1, a2]`, Direct Form II transposed, zero initial state. */
    fun sosfiltZero(x: DoubleArray, sos: Array<DoubleArray>): DoubleArray {
        var y = x.copyOf()
        for (s in sos) {
            val (b0, b1, b2) = Triple(s[0], s[1], s[2])
            val a1 = s[4]
            val a2 = s[5]
            var z1 = 0.0
            var z2 = 0.0
            val out = DoubleArray(y.size)
            for (i in y.indices) {
                val xi = y[i]
                val yi = b0 * xi + z1
                z1 = b1 * xi - a1 * yi + z2
                z2 = b2 * xi - a2 * yi
                out[i] = yi
            }
            y = out
        }
        return y
    }

    fun filtfiltPadlen(n: Int, fs: Double): Int = min(n - 1, Math.rint(2 * fs).toInt())

    fun filtfiltSos(x: DoubleArray, sos: Array<DoubleArray>, padlen: Int): DoubleArray {
        if (x.size < 2) return x.copyOf()
        val n = x.size
        val p = max(0, min(padlen, n - 1))
        val ext = DoubleArray(n + 2 * p)
        for (j in 0 until p) ext[j] = 2 * x[0] - x[p - j]
        x.copyInto(ext, p)
        for (j in 0 until p) ext[p + n + j] = 2 * x[n - 1] - x[n - 2 - j]
        val forward = sosfiltZero(ext, sos)
        val backward = sosfiltZero(forward.reversedArray(), sos).reversedArray()
        return backward.copyOfRange(p, p + n)
    }

    fun bandpassEcg(x: DoubleArray, fs: Int): DoubleArray =
        filtfiltSos(x, EcgFilters.sosFor(fs), filtfiltPadlen(x.size, fs.toDouble()))

    fun zscore(x: DoubleArray, eps: Double = 1e-8): DoubleArray {
        if (x.isEmpty()) return x.copyOf()
        val mean = x.average()
        var sq = 0.0
        for (v in x) sq += (v - mean) * (v - mean)
        val std = max(sqrt(sq / x.size), eps)
        return DoubleArray(x.size) { (x[it] - mean) / std }
    }

    fun minmax01(x: DoubleArray): DoubleArray {
        if (x.isEmpty()) return x.copyOf()
        val lo = x.min()
        val span = x.max() - lo
        return if (span == 0.0) DoubleArray(x.size) else DoubleArray(x.size) { (x[it] - lo) / span }
    }

    fun window(x: DoubleArray, fs: Double, seconds: Double, stepSeconds: Double): List<DoubleArray> {
        val size = Math.rint(seconds * fs).toInt()
        val step = Math.rint(stepSeconds * fs).toInt()
        require(size > 0 && step > 0) { "window and step must be positive" }
        if (x.size < size) return emptyList()
        return (0..x.size - size step step).map { x.copyOfRange(it, it + size) }
    }

    fun cropOrPad(x: DoubleArray, n: Int): DoubleArray = if (x.size >= n) x.copyOf(n) else x.copyOf(n)

    /** ECG model input: band-pass at [fs] → 300 Hz → first 30 s → z-score → zero-pad to 9000. */
    fun preprocessEcg(x: DoubleArray, fs: Int): DoubleArray {
        val targetFs = SignalConfig.CINC_ECG_HZ
        val n = targetFs * SignalConfig.ECG_WINDOW_S
        var y = bandpassEcg(x, fs)
        if (fs != targetFs) y = resampleLinear(y, fs.toDouble(), targetFs.toDouble())
        return cropOrPad(zscore(y.copyOf(min(n, y.size))), n)
    }
}

/** Butterworth order 2 band-pass 0.5–40 Hz, from `scipy.signal.butter` (see ml/golden/preprocess.json). */
object EcgFilters {
    val SOS_300: Array<DoubleArray> = arrayOf(
        doubleArrayOf(
            0.10625589984201025,
            0.2125117996840205,
            0.10625589984201025,
            1.0,
            -0.8916926889992716,
            0.32005981978165865
        ),
        doubleArrayOf(1.0, -2.0, 1.0, 1.0, -1.9851964160688582, 0.9853078294902022)
    )

    val SOS_500: Array<DoubleArray> = arrayOf(
        doubleArrayOf(
            0.04514066794816028,
            0.09028133589632056,
            0.04514066794816028,
            1.0,
            -1.319138627887857,
            0.5005903642577213
        ),
        doubleArrayOf(1.0, -2.0, 1.0, 1.0, -1.9911187667380432, 0.991159031285118)
    )

    fun sosFor(fs: Int): Array<DoubleArray> = when (fs) {
        300 -> SOS_300
        500 -> SOS_500
        else -> throw IllegalArgumentException("no ECG filter designed for $fs Hz")
    }
}
