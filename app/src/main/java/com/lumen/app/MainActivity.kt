package com.lumen.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.app.data.provider.cherkasy.CherkasyScheduleParser
import com.lumen.app.data.storage.UserSettings
import com.lumen.app.domain.model.PowerState
import com.lumen.app.ui.home.HomeScreen
import com.lumen.app.ui.settings.SettingsScreen
import com.lumen.app.ui.theme.LumenTheme
import com.lumen.app.widget.WidgetUpdater
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as LumenApp).container

        setContent {
            LumenTheme {
                val scope = rememberCoroutineScope()
                val snapshot by container.repository.snapshot.collectAsStateWithLifecycle(initialValue = null)
                val settings by container.repository.settings.collectAsStateWithLifecycle(initialValue = UserSettings())

                var isRefreshing by remember { mutableStateOf(false) }
                var errorMessage by remember { mutableStateOf<String?>(null) }
                var showSettings by remember { mutableStateOf(false) }
                var canPostPromoted by remember {
                    mutableStateOf(container.liveUpdateManager.canPostPromotedIsland())
                }

                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) {
                    canPostPromoted = container.liveUpdateManager.canPostPromotedIsland()
                }

                fun doRefresh() {
                    scope.launch {
                        isRefreshing = true
                        errorMessage = null
                        val result = container.repository.refresh()
                        result.onSuccess { outcome ->
                            container.alarmScheduler.syncAlarmsAndIsland(outcome.snapshot, settings)
                            WidgetUpdater.updateAll(this@MainActivity)
                        }.onFailure { err ->
                            errorMessage = err.message ?: err.javaClass.simpleName
                        }
                        isRefreshing = false
                    }
                }

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !container.liveUpdateManager.canPostNotifications()
                    ) {
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    doRefresh()
                }

                if (showSettings) {
                    SettingsScreen(
                        settings = settings,
                        onBack = {
                            canPostPromoted = container.liveUpdateManager.canPostPromotedIsland()
                            showSettings = false
                        },
                        onLeadMinutesChange = { mins ->
                            scope.launch {
                                container.repository.setIslandLeadMinutes(mins)
                                container.alarmScheduler.syncAlarmsAndIsland(
                                    snapshot,
                                    settings.copy(islandLeadMinutes = mins),
                                )
                            }
                        },
                        onNotifyScheduleChange = { enabled ->
                            scope.launch { container.repository.setNotifyOnScheduleChange(enabled) }
                        },
                        onNotifyEmergencyChange = { enabled ->
                            scope.launch { container.repository.setNotifyOnEmergency(enabled) }
                        },
                        onAddPreset = { name, queue ->
                            scope.launch { container.repository.addPreset(name, queue) }
                        },
                        onDeletePreset = { id ->
                            scope.launch { container.repository.deletePreset(id) }
                        },
                        onTestIsland = {
                            container.liveUpdateManager.showCountdownIsland(
                                targetState = PowerState.POWER_OFF,
                                targetAtMillis = System.currentTimeMillis() + 60_000L,
                                leadMinutes = 1,
                                queue = settings.selectedQueue,
                                zoneId = CherkasyScheduleParser.KYIV_ZONE,
                            )
                        },
                        onOpenPromotedSettings = {
                            startActivity(container.liveUpdateManager.openPromotedSettingsIntent())
                        },
                    )
                } else {
                    HomeScreen(
                        repository = container.repository,
                        snapshot = snapshot,
                        settings = settings,
                        isRefreshing = isRefreshing,
                        errorMessage = errorMessage,
                        showPromotedHint = Build.VERSION.SDK_INT >= 36 && !canPostPromoted,
                        onRefresh = { doRefresh() },
                        onSelectQueue = { queue ->
                            scope.launch {
                                container.repository.selectQueue(queue)
                                container.alarmScheduler.syncAlarmsAndIsland(
                                    snapshot,
                                    settings.copy(selectedQueue = queue),
                                )
                                WidgetUpdater.updateAll(this@MainActivity)
                            }
                        },
                        onOpenSettings = { showSettings = true },
                        onOpenPromotedSettings = {
                            startActivity(container.liveUpdateManager.openPromotedSettingsIntent())
                        },
                    )
                }
            }
        }
    }
}
