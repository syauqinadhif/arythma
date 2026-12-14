package com.arythma.mobile.signal

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Kotlin twin of `ml/src/arythma_ml/features.py`; keys match the Python feature names. */
object Features {
    const val SAMPEN_M = 2
    const val SAMPEN_R_FACTOR = 0.2
    const val MOTION_BAND_LOW_HZ = 0.5
    const val MOTION_BAND_HIGH_HZ = 5.0

    val RR_KEYS = listOf("n", "mean_rr", "sdnn", "rmssd", "cov", "nrmssd", "pnn50", "sampen")
    val MOTION_KEYS = listOf("mag_mean", "mag_std", "band_energy")

    fun sampleEntropy(x: DoubleArray, m: Int = SAMPEN_M, r: Double? = null): Double {
        val n = x.size
        if (n <= m + 1) return Double.NaN
        val tol = r ?: (SAMPEN_R_FACTOR * populationStd(x))
        var countM = 0L
        var countM1 = 0L
        for (i in 0 until n - m - 1) {
            for (j in i + 1 until n - m) {
                var match = true
                for (k in 0 until m) {
                    if (abs(x[i + k] - x[j + k]) > tol) {
                        match = false
                        break
                    }
                }
                if (match) {
                    countM++
                    if (j + m < n && abs(x[i + m] - x[j + m]) <= tol) countM1++
                }
            }
        }
        if (countM == 0L || countM1 == 0L) return Double.NaN
        return -ln(countM1.toDouble() / countM)
    }

    fun rrIrregularity(ibiMs: DoubleArray): Map<String, Double> {
        val n = ibiMs.size
        if (n < 2) return RR_KEYS.associateWith { if (it == "n") n.toDouble() else Double.NaN }
        val mean = ibiMs.average()
        var ss = 0.0
        for (v in ibiMs) ss += (v - mean) * (v - mean)
        val sdnn = sqrt(ss / (n - 1))
        var sqDiff = 0.0
        var over50 = 0
        for (i in 1 until n) {
            val d = ibiMs[i] - ibiMs[i - 1]
            sqDiff += d * d
            if (abs(d) > 50.0) over50++
        }
        val rmssd = sqrt(sqDiff / (n - 1))
        return mapOf(
            "n" to n.toDouble(),
            "mean_rr" to mean,
            "sdnn" to sdnn,
            "rmssd" to rmssd,
            "cov" to sdnn / mean,
            "nrmssd" to rmssd / mean,
            "pnn50" to over50.toDouble() / (n - 1),
            "sampen" to sampleEntropy(ibiMs)
        )
    }

    /** Mean-removed power in [lowHz, highHz] from a direct DFT, `sum |X_k|² / n²`. */
    fun bandEnergy(x: DoubleArray, fs: Double, lowHz: Double, highHz: Double): Double {
        val n = x.size
        if (n == 0) return 0.0
        val mean = x.average()
        val kLo = max(ceil(lowHz * n / fs - 1e-9).toInt(), 1)
        val kHi = min(floor(highHz * n / fs + 1e-9).toInt(), n / 2)
        var total = 0.0
        for (k in kLo..kHi) {
            var re = 0.0
            var im = 0.0
            for (t in 0 until n) {
                val angle = 2 * PI * k * t / n
                val v = x[t] - mean
                re += v * cos(angle)
                im += v * sin(angle)
            }
            total += re * re + im * im
        }
        return total / (n.toDouble() * n)
    }

    /** One window of acceleration in m/s², [x], [y], [z] of equal length. */
    fun motion(x: DoubleArray, y: DoubleArray, z: DoubleArray, fs: Double): Map<String, Double> {
        val n = minOf(x.size, y.size, z.size)
        if (n == 0) return MOTION_KEYS.associateWith { Double.NaN }
        val mag = DoubleArray(n) { sqrt(x[it] * x[it] + y[it] * y[it] + z[it] * z[it]) }
        return mapOf(
            "mag_mean" to mag.average(),
            "mag_std" to populationStd(mag),
            "band_energy" to bandEnergy(mag, fs, MOTION_BAND_LOW_HZ, MOTION_BAND_HIGH_HZ)
        )
    }

    private fun populationStd(x: DoubleArray): Double {
        val mean = x.average()
        var ss = 0.0
        for (v in x) ss += (v - mean) * (v - mean)
        return sqrt(ss / x.size)
    }
}
