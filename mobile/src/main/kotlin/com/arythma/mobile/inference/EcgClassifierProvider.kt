package com.arythma.mobile.inference

import android.content.Context
import com.arythma.shared.protocol.EcgRecording
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One interpreter per process; LiteRT interpreters are not thread-safe, so calls are serialized. */
@Singleton
class EcgClassifierProvider @Inject constructor(@ApplicationContext private val context: Context) {
    private val mutex = Mutex()
    private var loaded = false
    private var classifier: EcgClassifier? = null

    suspend fun classify(recording: EcgRecording): EcgPrediction? = mutex.withLock {
        withContext(Dispatchers.Default) {
            if (!loaded) {
                classifier = EcgClassifier.load(context)
                loaded = true
            }
            classifier?.classify(recording)
        }
    }
}
