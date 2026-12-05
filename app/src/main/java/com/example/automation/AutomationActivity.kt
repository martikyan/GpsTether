package com.example.automation

import android.app.Activity
import android.os.Bundle
import com.example.model.TransportType
import kotlinx.coroutines.runBlocking

/**
 * Lightweight translucent Activity invoked by Samsung Modes & Routines app actions,
 * MacroDroid activity/shortcut launches, and gpstether:// deep links so foreground
 * service startup executes in a foreground-eligible context and immediately finishes.
 */
open class AutomationActivity : Activity() {

    protected open val defaultAction: String? = null
    protected open val defaultTransport: TransportType? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runBlocking {
            TetherAutomationContract.handleIntent(
                context = this@AutomationActivity,
                intent = intent,
                allowTrampolineFallback = false,
                defaultAction = defaultAction,
                defaultTransport = defaultTransport,
            )
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}

class StartWifiSharingActivity : AutomationActivity() {
    override val defaultAction: String = TetherAutomationContract.ACTION_START_SHARING
    override val defaultTransport: TransportType = TransportType.WIFI
}

class StartBluetoothSharingActivity : AutomationActivity() {
    override val defaultAction: String = TetherAutomationContract.ACTION_START_SHARING
    override val defaultTransport: TransportType = TransportType.BLUETOOTH
}

class ToggleSharingActivity : AutomationActivity() {
    override val defaultAction: String = TetherAutomationContract.ACTION_TOGGLE_SHARING
}

class StartWifiReceivingActivity : AutomationActivity() {
    override val defaultAction: String = TetherAutomationContract.ACTION_START_RECEIVING
    override val defaultTransport: TransportType = TransportType.WIFI
}

class StartBluetoothReceivingActivity : AutomationActivity() {
    override val defaultAction: String = TetherAutomationContract.ACTION_START_RECEIVING
    override val defaultTransport: TransportType = TransportType.BLUETOOTH
}

class StopTetherActivity : AutomationActivity() {
    override val defaultAction: String = TetherAutomationContract.ACTION_STOP_SHARING
}
