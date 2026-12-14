package com.arythma.mobile.signal

/** Samsung Health Sensor SDK raw accelerometer → m/s² (API reference, ADR-009; unverified on device, 2.8). */
object AccUnits {
    const val RAW_TO_MS2: Double = 9.81 / (16383.75 / 4.0)
}
