package com.hakkanshah.wingman

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.hakkanshah.wingman.data.RetentionWorker
import com.hakkanshah.wingman.feedback.Journal
import com.hakkanshah.wingman.update.UpdateWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class WingmanApp : Application(), Configuration.Provider {
    @Inject lateinit var workers: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workers).build()

    override fun onCreate() {
        super.onCreate()
        Journal.open(this)
        RetentionWorker.schedule(this)
        UpdateWorker.schedule(this)
    }
}
