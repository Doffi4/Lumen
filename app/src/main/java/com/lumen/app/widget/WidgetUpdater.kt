package com.lumen.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import com.lumen.app.LumenApp
import kotlinx.coroutines.flow.first

object WidgetUpdater {
    suspend fun updateAll(context: Context) {
        runCatching { LumenCompactWidget().updateAll(context) }
        runCatching { LumenTimelineWidget().updateAll(context) }
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val app = context.applicationContext as LumenApp
        val settings = app.container.repository.settings.first()
        app.container.repository.refresh().onSuccess { outcome ->
            app.container.alarmScheduler.syncAlarmsAndIsland(outcome.snapshot, settings)
        }
        WidgetUpdater.updateAll(context)
    }
}
