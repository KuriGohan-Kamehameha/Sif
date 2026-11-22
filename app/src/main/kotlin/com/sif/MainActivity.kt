package com.sif

import android.os.Bundle
import androidx.activity.ComponentActivity
import com.sif.capture.CapturePermissionActivity
import com.sif.service.CaptureSessionService
import org.woheller69.freeDroidWarn.FreeDroidWarn

/**
 * Transparent launcher activity. Starts the capture service if not already
 * running, then finishes immediately so nothing appears on the top screen.
 * All Sif UI is rendered exclusively on the bottom screen via ThorPresentation.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        FreeDroidWarn.showWarningOnUpgrade(this, BuildConfig.VERSION_CODE)

        if (!CaptureSessionService.isRunning.value) {
            CapturePermissionActivity.launch(this)
        }

        finish()
    }
}
