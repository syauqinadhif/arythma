package com.arythma.mobile.inference

import android.content.Context
import android.os.SystemClock
import com.arythma.mobile.signal.Preprocess
import com.arythma.shared.SignalConfig
import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.EcgRecording
import java.io.FileNotFoundException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.tensorflow.lite.Interpreter

data class EcgPrediction(val ecgClass: EcgClass, val probabilities: Map<String, Float>, val inferenceMs: Long) {
    val probability: Float get() = probabilities.getValue(LABELS.getValue(ecgClass))

    companion object {
        val LABELS = mapOf(EcgClass.NORMAL to "N", EcgClass.AF to "A", EcgClass.OTHER to "O", EcgClass.NOISY to "~")
    }
}

/** LiteRT wrapper for `assets/models/ecg_cnn.tflite`; returns null from [load] when no valid model is bundled. */
class EcgClassifier private constructor(private val interpreter: Interpreter, private val meta: ModelMetadata) {
    fun classify(recording: EcgRecording): EcgPrediction {
        val started = SystemClock.elapsedRealtime()
        val x = Preprocess.preprocessEcg(
            DoubleArray(recording.samples.size) {
                recording.samples[it].toDouble()
            },
            recording.sampleHz
        )
        val input = ByteBuffer.allocateDirect(4 * x.size).order(ByteOrder.nativeOrder())
        x.forEach { input.putFloat(it.toFloat()) }
        input.rewind()
        val output = Array(1) { FloatArray(meta.classes.size) }
        interpreter.run(input, output)
        val probs = meta.classes.zip(output[0].toList()).toMap()
        val best = meta.classes[output[0].indices.maxBy { output[0][it] }]
        val cls = EcgPrediction.LABELS.entries.first { it.value == best }.key
        return EcgPrediction(cls, probs, SystemClock.elapsedRealtime() - started)
    }

    fun close() = interpreter.close()

    companion object {
        const val MODEL = "models/ecg_cnn.tflite"
        const val METADATA = "models/ecg_cnn.json"
        private const val SCOPE = "ecg-model"

        fun load(context: Context): EcgClassifier? {
            val (meta, bytes) = try {
                val meta = context.assets.open(METADATA).bufferedReader().use { ModelMetadata.parse(it.readText()) }
                meta to context.assets.open(MODEL).use { it.readBytes() }
            } catch (e: FileNotFoundException) {
                ArLog.i(SCOPE, "no bundled ECG model")
                return null
            }
            val problems = meta.problems(
                bytes,
                expectedHz = SignalConfig.CINC_ECG_HZ,
                expectedWindow = SignalConfig.CINC_ECG_HZ * SignalConfig.ECG_WINDOW_S,
                expectedClasses = EcgPrediction.LABELS.values.toList()
            )
            if (problems.isNotEmpty()) {
                ArLog.e(SCOPE, "ECG model rejected: $problems")
                return null
            }
            val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also {
                it.rewind()
            }
            ArLog.i(SCOPE, "loaded ${meta.name} (${meta.quantization}, ${meta.datasetVersion})")
            return EcgClassifier(Interpreter(buffer), meta)
        }
    }
}
