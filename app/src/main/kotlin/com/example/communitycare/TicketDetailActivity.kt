package com.example.communitycare

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.communitycare.ui.screens.AssignWorkerScreen
import com.example.communitycare.ui.screens.TicketDetailScreen
import com.example.communitycare.ui.theme.CommunityCareTheme

/**
 * Dedicated Activity demonstrating Explicit Intent navigation and full Activity Lifecycle callbacks.
 * Receives EXTRA_TICKET_ID via Intent and renders ticket details.
 */
class TicketDetailActivity : ComponentActivity() {

    companion object {
        const val EXTRA_TICKET_ID = "com.example.communitycare.EXTRA_TICKET_ID"
        private const val TAG = "CommunityCareLifecycle"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ticketId = intent.getStringExtra(EXTRA_TICKET_ID) ?: ""
        Log.d(TAG, "TicketDetailActivity: onCreate called for ticketId=$ticketId (Explicit Intent)")

        enableEdgeToEdge()
        setContent {
            CommunityCareTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var showAssignWorker by remember { mutableStateOf(false) }

                    if (showAssignWorker) {
                        AssignWorkerScreen(
                            ticketId = ticketId,
                            onNavigateBack = { showAssignWorker = false },
                            onAssignedSuccess = { showAssignWorker = false }
                        )
                    } else {
                        TicketDetailScreen(
                            ticketId = ticketId,
                            onNavigateBack = { finish() },
                            onNavigateToAssignWorker = { showAssignWorker = true }
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Log.d(TAG, "TicketDetailActivity: onStart called")
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "TicketDetailActivity: onResume called")
    }

    override fun onPause() {
        super.onPause()
        Log.d(TAG, "TicketDetailActivity: onPause called")
    }

    override fun onStop() {
        super.onStop()
        Log.d(TAG, "TicketDetailActivity: onStop called")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "TicketDetailActivity: onDestroy called")
    }
}
