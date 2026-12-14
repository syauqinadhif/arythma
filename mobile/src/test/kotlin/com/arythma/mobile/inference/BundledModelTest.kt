package com.arythma.mobile.inference

import com.arythma.shared.SignalConfig
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Guards against shipping a model whose bytes, rate, window or class order disagree with the app. */
class BundledModelTest {
    @Test
    fun bundledEcgModelPassesValidation() {
        val meta = File("src/main/assets/${EcgClassifier.METADATA}")
        val model = File("src/main/assets/${EcgClassifier.MODEL}")
        assumeTrue("no bundled ECG model", meta.exists() && model.exists())
        val problems = ModelMetadata.parse(meta.readText()).problems(
            model.readBytes(),
            expectedHz = SignalConfig.CINC_ECG_HZ,
            expectedWindow = SignalConfig.CINC_ECG_HZ * SignalConfig.ECG_WINDOW_S,
            expectedClasses = EcgPrediction.LABELS.values.toList()
        )
        assertEquals(emptyList<String>(), problems)
    }
}
