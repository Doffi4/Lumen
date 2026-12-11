package com.lumen.app

import android.app.Application
import com.lumen.app.data.provider.cherkasy.CherkasyTelegramProvider
import com.lumen.app.data.repository.ScheduleRepository
import com.lumen.app.data.storage.LumenStorage
import com.lumen.app.domain.sensor.NoOpPowerSensorSource
import com.lumen.app.domain.sensor.PowerSensorSource
import com.lumen.app.notifications.EventAlarmScheduler
import com.lumen.app.notifications.LiveUpdateManager
import com.lumen.app.worker.ScheduleSyncWorker

class AppContainer(app: Application) {
    val storage = LumenStorage(app)
    val provider = CherkasyTelegramProvider()
    val repository = ScheduleRepository(provider, storage)
    val liveUpdateManager = LiveUpdateManager(app)
    val alarmScheduler = EventAlarmScheduler(app, repository, liveUpdateManager)
    val powerSensorSource: PowerSensorSource = NoOpPowerSensorSource()
}

class LumenApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.liveUpdateManager.ensureChannels()
        ScheduleSyncWorker.enqueuePeriodic(this)
    }
}
