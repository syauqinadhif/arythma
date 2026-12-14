package com.arythma.shared

// Mirrored in ml/config/signal_config.json; SignalConfigTest keeps the two identical.
object SignalConfig {
    const val PPG_HZ = 25
    const val ACC_HZ = 25
    const val ECG_HZ = 500
    const val DEEPBEAT_HZ = 32
    const val DEEPBEAT_WINDOW_S = 25
    const val CINC_ECG_HZ = 300
    const val ECG_WINDOW_S = 30

    const val DEEPBEAT_WINDOW_SAMPLES = DEEPBEAT_HZ * DEEPBEAT_WINDOW_S

    fun asMap(): Map<String, Int> = mapOf(
        "PPG_HZ" to PPG_HZ,
        "ACC_HZ" to ACC_HZ,
        "ECG_HZ" to ECG_HZ,
        "DEEPBEAT_HZ" to DEEPBEAT_HZ,
        "DEEPBEAT_WINDOW_S" to DEEPBEAT_WINDOW_S,
        "CINC_ECG_HZ" to CINC_ECG_HZ,
        "ECG_WINDOW_S" to ECG_WINDOW_S
    )
}
