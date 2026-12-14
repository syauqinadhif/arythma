package com.arythma.wear.sensor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

object SensorPermissions {
    // Samsung permission-request guide: ACC needs ACTIVITY_RECOGNITION; from API 36 BODY_SENSORS is split.
    private const val READ_HEART_RATE = "android.permission.health.READ_HEART_RATE"
    private const val READ_ADDITIONAL_HEALTH_DATA =
        "com.samsung.android.hardware.sensormanager.permission.READ_ADDITIONAL_HEALTH_DATA"

    val required: Array<String>
        get() = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                add(READ_HEART_RATE)
                add(READ_ADDITIONAL_HEALTH_DATA)
            } else {
                add(Manifest.permission.BODY_SENSORS)
            }
            add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()

    fun missing(context: Context): List<String> =
        required.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
}
