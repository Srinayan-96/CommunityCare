package com.example.communitycare.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Manages automatic network connectivity detection and bi-directional synchronization
 * between local SQLite database and Cloud Firestore.
 *
 * When the device is offline, data is safely persisted in local SQLite.
 * When internet connectivity is restored, this manager automatically detects network availability
 * and flushes all pending local SQLite records (alerts, tickets, meetings, communities, households)
 * to Cloud Firestore, and reconnects real-time snapshot listeners.
 */
object NetworkSyncManager {
    private const val TAG = "NetworkSyncManager"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var isInitialized = false

    private val _isOnline = mutableStateOf(false)
    val isOnline: State<Boolean> = _isOnline

    /**
     * Initializes the network callback listener.
     */
    fun init(context: Context) {
        if (isInitialized) return
        isInitialized = true

        try {
            connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (connectivityManager == null) {
                Log.w(TAG, "ConnectivityManager not available on this device")
                return
            }

            // Check initial network state
            _isOnline.value = checkCurrentConnectivity()
            Log.d(TAG, "NetworkSyncManager initialized. Initial online status: ${_isOnline.value}")

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    Log.d(TAG, "Network connection RESTORED / AVAILABLE: $network")
                    _isOnline.value = true
                    syncPendingData()
                }

                override fun onLost(network: Network) {
                    Log.w(TAG, "Network connection LOST: $network - Switching to offline SQLite mode")
                    _isOnline.value = false
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                            networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    if (hasInternet && !_isOnline.value) {
                        Log.d(TAG, "Validated internet connection detected")
                        _isOnline.value = true
                        syncPendingData()
                    }
                }
            }

            networkCallback = callback

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                connectivityManager?.registerDefaultNetworkCallback(callback)
            } else {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                connectivityManager?.registerNetworkCallback(request, callback)
            }

            // Trigger an initial sync if currently connected
            if (_isOnline.value) {
                syncPendingData()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error registering NetworkCallback", e)
        }
    }

    /**
     * Checks current active network capabilities.
     */
    fun checkCurrentConnectivity(): Boolean {
        return try {
            val cm = connectivityManager ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            Log.w(TAG, "Error checking connectivity", e)
            false
        }
    }

    /**
     * Explicitly triggers synchronization from local SQLite to Firebase Firestore.
     */
    fun triggerSync() {
        syncPendingData()
    }

    /**
     * Synchronizes all local SQLite records (alerts, tickets, meetings, communities, households)
     * to Cloud Firestore, and refreshes real-time listeners.
     */
    private fun syncPendingData() {
        scope.launch {
            try {
                Log.d(TAG, "Starting automatic offline-to-cloud synchronization...")
                val dbHelper = CommunityCareRepository.databaseHelper

                if (dbHelper != null) {
                    // 1. Sync Alerts from SQLite to Firestore
                    val alerts = dbHelper.getAllAlerts()
                    Log.d(TAG, "Pushing ${alerts.size} SQLite alerts to Firestore...")
                    for (alert in alerts) {
                        FirebaseManager.syncAlertToFirestore(alert)
                    }

                    // 2. Sync Tickets from SQLite to Firestore
                    val tickets = dbHelper.getAllTickets()
                    Log.d(TAG, "Pushing ${tickets.size} SQLite tickets to Firestore...")
                    for (ticket in tickets) {
                        FirebaseManager.syncTicketToFirestore(ticket)
                    }

                    // 3. Sync Meetings from SQLite to Firestore
                    val meetings = dbHelper.getAllMeetings()
                    Log.d(TAG, "Pushing ${meetings.size} SQLite meetings to Firestore...")
                    for (meeting in meetings) {
                        FirebaseManager.syncMeetingToFirestore(meeting)
                    }

                    // 4. Sync Communities from SQLite to Firestore
                    val communities = dbHelper.getAllCommunities()
                    Log.d(TAG, "Pushing ${communities.size} SQLite communities to Firestore...")
                    for (community in communities) {
                        FirebaseManager.syncCommunityToFirestore(community)
                    }

                    // 5. Sync Households, Members & Invites from SQLite to Firestore
                    val households = dbHelper.getAllHouseholds()
                    Log.d(TAG, "Pushing ${households.size} SQLite households to Firestore...")
                    for (household in households) {
                        FirebaseManager.syncHouseholdToFirestore(household)
                    }

                    val members = dbHelper.getAllHouseholdMembers()
                    for (member in members) {
                        FirebaseManager.syncHouseholdMemberToFirestore(member)
                    }

                    val invites = dbHelper.getAllHouseholdInvites()
                    for (invite in invites) {
                        FirebaseManager.syncInviteToFirestore(invite)
                    }

                    // 6. Sync Users from SQLite to Firestore
                    val localUsers = dbHelper.getAllUsers()
                    for (u in localUsers) {
                        if (u.id.isNotBlank()) {
                            FirebaseManager.saveUserProfile(u)
                        }
                    }
                }

                // 6. Refresh real-time listeners and fetch latest cloud data
                FirebaseManager.startRealtimeListeners()
                FirebaseManager.fetchAllAlerts()
                FirebaseManager.fetchAllTickets()
                FirebaseManager.fetchAllMeetings()
                FirebaseManager.fetchAllCommunities()
                val commId = CommunityCareRepository.currentUser.communityId
                FirebaseManager.fetchAllHouseholds(commId)
                FirebaseManager.fetchAllHouseholdMembers()
                FirebaseManager.fetchAllHouseholdInvites()
                if (!commId.isNullOrBlank()) {
                    FirebaseManager.fetchCommunityUsers(commId)
                }

                Log.d(TAG, "Offline-to-cloud synchronization completed successfully.")
            } catch (e: Exception) {
                Log.e(TAG, "Error during offline-to-cloud synchronization", e)
            }
        }
    }
}
