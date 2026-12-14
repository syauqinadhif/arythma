package com.arythma.wear

import android.app.Application
import com.arythma.shared.log.ArLog

class ArythmaWearApp : Application() {
    lateinit var graph: WearGraph
        private set

    override fun onCreate() {
        super.onCreate()
        ArLog.verbose = BuildConfig.DEBUG
        graph = WearGraph(this)
        graph.connector.connect()
        graph.start()
        ArLog.i("wear", "app started")
    }
}
