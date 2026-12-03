package com.example.automation

import android.app.Activity
import android.os.Bundle
import kotlinx.coroutines.runBlocking

/**
 * Lightweight translucent Activity invoked by Samsung Modes & Routines app actions,
 * launcher shortcuts, and gpstether:// deep links so foreground service startup
 * executes in a foreground-eligible context and immediately finishes.
 */
class AutomationActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runBlocking {
            TetherAutomationContract.handleIntent(
                context = this@AutomationActivity,
                intent = intent,
                allowTrampolineFallback = false,
            )
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
