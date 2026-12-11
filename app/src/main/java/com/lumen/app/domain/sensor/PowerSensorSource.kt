package com.lumen.app.domain.sensor

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Phase 2 hook for the stairwell ESP32 sensor mounted before the voltage relay ("защитка").
 * When 220V returns in the stairwell, the relay delays power by ~120s — enough to switch the plug.
 */
sealed interface SensorEvent {
    data object Disconnected : SensorEvent
    data class GridPreRelayDetected(
        val detectedAtMillis: Long,
        val relayDelaySeconds: Int = 120,
    ) : SensorEvent
    data class GridActive(val sinceMillis: Long) : SensorEvent
    data class GridLost(val atMillis: Long) : SensorEvent
}

interface PowerSensorSource {
    val events: StateFlow<SensorEvent>
}

class NoOpPowerSensorSource : PowerSensorSource {
    private val _events = MutableStateFlow<SensorEvent>(SensorEvent.Disconnected)
    override val events: StateFlow<SensorEvent> = _events.asStateFlow()
}
