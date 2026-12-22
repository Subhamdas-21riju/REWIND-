package com.example

import android.app.Application
import com.example.worker.UsageAggregationWorker

class RewindApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        UsageAggregationWorker.schedule(this)
    }
}
