package com.arythma.shared.log

import android.util.Log

object ArLog {
    const val TAG = "Arythma"

    @Volatile
    var verbose: Boolean = false

    fun v(scope: String, message: () -> String) {
        if (verbose) Log.v(TAG, "[$scope] ${message()}")
    }

    fun d(scope: String, message: () -> String) {
        if (verbose) Log.d(TAG, "[$scope] ${message()}")
    }

    fun i(scope: String, message: String) {
        Log.i(TAG, "[$scope] $message")
    }

    fun w(scope: String, message: String, error: Throwable? = null) {
        Log.w(TAG, "[$scope] $message", error)
    }

    fun e(scope: String, message: String, error: Throwable? = null) {
        Log.e(TAG, "[$scope] $message", error)
    }
}
