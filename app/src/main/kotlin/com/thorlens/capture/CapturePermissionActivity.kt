package com.thorlens.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.util.Log
import com.thorlens.service.CaptureSessionService

/**
 * Transparent activity solely for launching the MediaProjection consent dialog.
 * Passes the result to CaptureSessionService and finishes immediately.
 */
class CapturePermissionActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(projectionManager.createScreenCaptureIntent(), REQUEST_CODE)
    }

    @Deprecated("Using legacy API for Activity base class compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == REQUEST_CODE) {
            if (resultCode == RESULT_OK && data != null) {
                Log.d(TAG, "MediaProjection permission granted")
                CaptureSessionService.start(this, resultCode, data)
            } else {
                Log.d(TAG, "MediaProjection permission denied")
            }
            finish()
        }
    }

    companion object {
        private const val TAG = "CapturePermission"
        private const val REQUEST_CODE = 1001

        fun launch(context: Context) {
            val intent = Intent(context, CapturePermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
