package com.lumen.app.domain.provider

import com.lumen.app.domain.model.ScheduleSnapshot

interface ScheduleProvider {
    val regionId: String
    suspend fun fetchLatest(): Result<ScheduleSnapshot>
}
