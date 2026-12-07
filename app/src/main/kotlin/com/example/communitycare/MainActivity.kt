package com.example.communitycare

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.example.communitycare.navigation.AppNavigation
import com.example.communitycare.ui.theme.CommunityCareTheme

/**
 * Main Activity hosting the Navigation Compose NavHost.
 * Fully logs all Activity lifecycle events with consistent TAG and manages runtime notification permissions.
 */
class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "CommunityCareLifecycle"
    }

    // Activity Result Launcher for POST_NOTIFICATIONS (Android 13+)
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            Log.d(TAG, "MainActivity: POST_NOTIFICATIONS permission granted")
        } else {
            Log.w(TAG, "MainActivity: POST_NOTIFICATIONS permission denied by user (app remains fully functional)")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "MainActivity: onCreate called")

        // Initialize Firebase and local database
        try {
            com.google.firebase.FirebaseApp.initializeApp(this)
            Log.d(TAG, "MainActivity: FirebaseApp initialized successfully")
            com.example.communitycare.data.FirebaseManager.fetchAllCommunities()
            com.example.communitycare.data.FirebaseManager.startRealtimeListeners()
        } catch (e: Exception) {
            Log.w(TAG, "MainActivity: FirebaseApp initialization notice: ${e.message}")
        }
        com.example.communitycare.data.CommunityCareRepository.initDatabase(this)
        com.example.communitycare.data.NetworkSyncManager.init(this)

        // Request runtime notification permission on Android 13+ (API 33+)
        requestNotificationPermissionIfNeeded()

        enableEdgeToEdge()
        setContent {
            CommunityCareTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permission = Manifest.permission.POST_NOTIFICATIONS
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "MainActivity: Requesting POST_NOTIFICATIONS runtime permission")
                notificationPermissionLauncher.launch(permission)
            } else {
                Log.d(TAG, "MainActivity: POST_NOTIFICATIONS permission already granted")
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Log.d(TAG, "MainActivity: onStart called")
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "MainActivity: onResume called")
    }

    override fun onPause() {
        super.onPause()
        Log.d(TAG, "MainActivity: onPause called")
    }

    override fun onStop() {
        super.onStop()
        Log.d(TAG, "MainActivity: onStop called")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "MainActivity: onDestroy called")
    }
}
