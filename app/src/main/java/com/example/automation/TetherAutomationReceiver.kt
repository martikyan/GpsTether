package com.example.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.TetherPreferencesRepository
import com.example.model.TetherMode
import com.example.model.TransportType
import com.example.service.TetherForegroundService
import com.example.service.TetherRuntimeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object TetherAutomationContract {
    const val ACTION_START_SHARING = "com.aistudio.gpstether.ACTION_START_SHARING"
    const val ACTION_STOP_SHARING = "com.aistudio.gpstether.ACTION_STOP_SHARING"
    const val ACTION_TOGGLE_SHARING = "com.aistudio.gpstether.ACTION_TOGGLE_SHARING"
    const val ACTION_START_RECEIVING = "com.aistudio.gpstether.ACTION_START_RECEIVING"
    const val ACTION_STOP_RECEIVING = "com.aistudio.gpstether.ACTION_STOP_RECEIVING"

    const val EXTRA_TRANSPORT = "transport"
    const val EXTRA_INTERVAL = "interval"
    const val EXTRA_PORT = "port"
    const val EXTRA_HOST = "host"

    fun parseTransport(raw: String?, fallback: TransportType): TransportType {
        return when (raw?.trim()?.lowercase()) {
            "wifi", "wi-fi", "tcp", "hotspot" -> TransportType.WIFI
            "bt", "bluetooth", "spp" -> TransportType.BLUETOOTH
            else -> fallback
        }
    }

    suspend fun handleIntent(
        context: Context,
        intent: Intent?,
        allowTrampolineFallback: Boolean = true,
        defaultAction: String? = null,
        defaultTransport: TransportType? = null,
    ) {
        val rawAction = intent?.action?.takeUnless { it == Intent.ACTION_MAIN }
        val action = rawAction ?: defaultAction ?: return
        val prefs = TetherPreferencesRepository(context.applicationContext)
        val currentConfig = prefs.getCurrentConfig()

        // Resolve optional overrides from extras or deep-link URI query params
        val dataUri = intent?.data
        val transportRaw = intent?.getStringExtra(EXTRA_TRANSPORT) ?: dataUri?.getQueryParameter("transport")
        val intervalSecondsParam = run {
            val extras = intent?.extras
            when {
                extras?.containsKey(EXTRA_INTERVAL) == true -> {
                    val raw = @Suppress("DEPRECATION") extras.get(EXTRA_INTERVAL)
                    when (raw) {
                        is Number -> raw.toDouble()
                        is String -> raw.toDoubleOrNull()
                        else -> null
                    }
                }
                else -> dataUri?.getQueryParameter("interval")?.toDoubleOrNull()
            }
        }
        val portExtra = intent?.getIntExtra(EXTRA_PORT, -1)
            ?.takeIf { it in 1024..65535 } ?: dataUri?.getQueryParameter("port")?.toIntOrNull()
        val hostExtra = intent?.getStringExtra(EXTRA_HOST) ?: dataUri?.getQueryParameter("host")

        if (intervalSecondsParam != null && intervalSecondsParam in 0.2..3600.0) {
            prefs.setIntervalMillis((intervalSecondsParam * 1000.0).toLong())
        }
        if (portExtra != null && portExtra in 1024..65535) {
            prefs.setTcpPort(portExtra)
        }
        val hostOverride = hostExtra?.trim()?.takeIf { it.isNotBlank() }

        val resolvedAction = if (action == Intent.ACTION_VIEW && dataUri?.scheme == "gpstether") {
            when (dataUri.host?.lowercase()) {
                "start" -> {
                    val modeParam = dataUri.getQueryParameter("mode")?.lowercase()
                    if (modeParam == "receiving") ACTION_START_RECEIVING else ACTION_START_SHARING
                }
                "stop" -> ACTION_STOP_SHARING
                "toggle" -> ACTION_TOGGLE_SHARING
                else -> action
            }
        } else {
            action
        }

        val fallbackTransport = defaultTransport ?: currentConfig.lastTransport

        when (resolvedAction) {
            ACTION_START_SHARING -> {
                val transport = parseTransport(transportRaw, fallbackTransport)
                if (transport == TransportType.WIFI && !currentConfig.wifiSharingEnabled) {
                    prefs.setWifiSharingEnabled(true)
                }
                prefs.saveLastSession(TetherMode.SHARING, transport)
                startServiceSafely(context, TetherMode.SHARING, transport, allowTrampolineFallback)
            }
            ACTION_START_RECEIVING -> {
                val transport = parseTransport(transportRaw, fallbackTransport)
                prefs.saveLastSession(TetherMode.RECEIVING, transport)
                startServiceSafely(context, TetherMode.RECEIVING, transport, allowTrampolineFallback, hostOverride)
            }
            ACTION_STOP_SHARING, ACTION_STOP_RECEIVING -> {
                TetherForegroundService.stop(context.applicationContext)
            }
            ACTION_TOGGLE_SHARING -> {
                val isCurrentlySharing = TetherRuntimeRepository.state.value.activeMode == TetherMode.SHARING
                if (isCurrentlySharing) {
                    TetherForegroundService.stop(context.applicationContext)
                } else {
                    val transport = parseTransport(transportRaw, fallbackTransport)
                    if (transport == TransportType.WIFI && !currentConfig.wifiSharingEnabled) {
                        prefs.setWifiSharingEnabled(true)
                    }
                    prefs.saveLastSession(TetherMode.SHARING, transport)
                    startServiceSafely(context, TetherMode.SHARING, transport, allowTrampolineFallback)
                }
            }
        }
    }

    private fun startServiceSafely(
        context: Context,
        mode: TetherMode,
        transport: TransportType,
        allowTrampolineFallback: Boolean,
        hostOverride: String? = null,
    ) {
        val result = runCatching {
            TetherForegroundService.start(context.applicationContext, mode, transport, hostOverride)
        }
        if (result.isFailure && allowTrampolineFallback) {
            // Fallback via foreground trampoline activity if Android 14+ blocks background FGS start
            val trampolineAction = if (mode == TetherMode.SHARING) ACTION_START_SHARING else ACTION_START_RECEIVING
            val activityIntent = Intent(context.applicationContext, AutomationActivity::class.java).apply {
                action = trampolineAction
                putExtra(EXTRA_TRANSPORT, transport.name.lowercase())
                if (!hostOverride.isNullOrBlank()) {
                    putExtra(EXTRA_HOST, hostOverride)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            runCatching { context.applicationContext.startActivity(activityIntent) }
        }
    }
}

/**
 * Exported BroadcastReceiver for MacroDroid, Tasker, Automate, and adb/shell automation.
 */
class TetherAutomationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                TetherAutomationContract.handleIntent(
                    context = context,
                    intent = intent,
                    allowTrampolineFallback = true,
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
