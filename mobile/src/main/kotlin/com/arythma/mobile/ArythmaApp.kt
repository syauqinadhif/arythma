package com.arythma.mobile

import android.app.Application
import com.arythma.mobile.data.RetentionWorker
import com.arythma.shared.log.ArLog
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class ArythmaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ArLog.verbose = BuildConfig.DEBUG
        ArLog.i("mobile", "app started")
        RetentionWorker.schedule(this)
    }
}
