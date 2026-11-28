package com.example.freegamesclaimer

import android.app.Application
import com.example.freegamesclaimer.notification.ClaimNotifier
import com.example.freegamesclaimer.worker.WorkScheduler

class ClaimerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        ClaimNotifier.ensureChannel(this)
        WorkScheduler.schedule(this, AppGraph.repo.checkIntervalHours())
    }
}
