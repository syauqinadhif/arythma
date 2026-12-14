package com.arythma.mobile.ui.ecg

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.arythma.mobile.ui.theme.LocalStatusColors

/** Standard ECG paper: 25 mm/s, 10 mm/mV, 1 mm minor and 5 mm major squares. */
object EcgPaper {
    const val MM_PER_SECOND = 25f
    const val MM_PER_MV = 10f
    const val ROW_HEIGHT_MM = 30f
}

/** One row of the strip covering samples [start, start + count). */
@Composable
fun EcgRow(
    samplesMv: FloatArray,
    leadOff: IntArray,
    sampleHz: Int,
    start: Int,
    count: Int,
    secondsPerRow: Float,
    description: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalStatusColors.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val rowMm = secondsPerRow * EcgPaper.MM_PER_SECOND
        val height = maxWidth * (EcgPaper.ROW_HEIGHT_MM / rowMm)
        Canvas(Modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
            val mm = size.width / rowMm
            drawRect(colors.ecgPaper)
            if (mm >= 3f) {
                var x = 0f
                while (x <= size.width) {
                    drawLine(colors.ecgGridMinor, Offset(x, 0f), Offset(x, size.height), 1f)
                    x += mm
                }
                var y = 0f
                while (y <= size.height) {
                    drawLine(colors.ecgGridMinor, Offset(0f, y), Offset(size.width, y), 1f)
                    y += mm
                }
            }
            var x = 0f
            while (x <= size.width + 0.5f) {
                drawLine(colors.ecgGridMajor, Offset(x, 0f), Offset(x, size.height), 2f)
                x += 5 * mm
            }
            var y = 0f
            while (y <= size.height + 0.5f) {
                drawLine(colors.ecgGridMajor, Offset(0f, y), Offset(size.width, y), 2f)
                y += 5 * mm
            }

            val pxPerSample = mm * EcgPaper.MM_PER_SECOND / sampleHz
            val mid = size.height / 2
            val end = minOf(start + count, samplesMv.size)
            var runStart = -1
            for (i in start until end + 1) {
                val off = i < end && leadOff.getOrElse(i) { 0 } != 0
                if (off && runStart < 0) runStart = i
                if (!off && runStart >= 0) {
                    drawRect(
                        colors.ecgGridMajor.copy(alpha = 0.25f),
                        topLeft = Offset((runStart - start) * pxPerSample, 0f),
                        size = Size((i - runStart) * pxPerSample, size.height)
                    )
                    runStart = -1
                }
            }
            val path = Path()
            for (i in start until end) {
                val px = (i - start) * pxPerSample
                val py = (mid - samplesMv[i] * EcgPaper.MM_PER_MV * mm).coerceIn(0f, size.height)
                if (i == start) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, colors.ecgTrace, style = Stroke(width = maxOf(1.5f, mm * 0.25f)))
        }
    }
}
