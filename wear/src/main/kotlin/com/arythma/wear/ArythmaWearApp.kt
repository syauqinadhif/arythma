package com.arythma.wear

import android.app.Application
import com.arythma.shared.log.ArLog

class ArythmaWearApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ArLog.verbose = BuildConfig.DEBUG
        ArLog.i("wear", "app started")
    }
}
