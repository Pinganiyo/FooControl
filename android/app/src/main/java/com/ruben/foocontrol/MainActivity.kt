package com.ruben.foocontrol

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ruben.foocontrol.ui.FooControlApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Hide top status bar (phone info such as hour, battery, notifications)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        // Android 11+ (API 30+) requires MANAGE_EXTERNAL_STORAGE permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }
        }

        // Configure Coil to ignore server cache headers and force offline caching
        val imageLoader = coil.ImageLoader.Builder(this)
            .respectCacheHeaders(false)
            .build()
        coil.Coil.setImageLoader(imageLoader)

        // Request POST_NOTIFICATIONS on Android 13+ for media controls
        if (Build.VERSION.SDK_INT >= 33) { // Build.VERSION_CODES.TIRAMISU
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        // Start the Media3 Session Service for lock screen controls
        val sessionToken = androidx.media3.session.SessionToken(
            this,
            android.content.ComponentName(this, com.ruben.foocontrol.service.FooMediaService::class.java)
        )
        androidx.media3.session.MediaController.Builder(this, sessionToken).buildAsync()

        setContent {
            FooControlApp()
        }
    }
}
