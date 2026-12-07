package com.example.communitycare.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.communitycare.data.CommunityCareRepository
import com.example.communitycare.data.FirebaseManager
import com.example.communitycare.model.AlertSeverity
import com.example.communitycare.model.AppResult
import com.example.communitycare.ui.components.AlertRow
import com.example.communitycare.ui.components.AppTextField
import com.example.communitycare.ui.components.CategoryFilterChip
import com.example.communitycare.ui.components.EmptyState
import com.example.communitycare.ui.components.PrimaryButton
import com.example.communitycare.ui.components.SecondaryButton
import com.example.communitycare.ui.components.SegmentedControl
import kotlinx.coroutines.launch

/**
 * Screen 7: Alerts
 * - Filter chips: All, Info, Warning, Critical
 * - Text rows with a left severity marker (outline for Info, ink for Warning, error colour for Critical)
 * - "Post alert" is Incharge only (completely hidden from Residents)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertListScreen(
    onNavigateToCreateAlert: () -> Unit
) {
    val repository = CommunityCareRepository
    val user = repository.currentUser
    val isIncharge = user.role.isIncharge

    var selectedFilter by rememberSaveable { mutableStateOf<AlertSeverity?>(null) }

    val filteredAlerts = if (selectedFilter == null) {
        repository.alerts
    } else {
        repository.alerts.filter { it.severity == selectedFilter }
    }

    LaunchedEffect(Unit) {
        FirebaseManager.fetchAllAlerts()
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
        ) {
            // Header: Large title "Alerts" + Post alert button for Incharge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "COMMUNITY CARE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Alerts",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (isIncharge) {
                    SecondaryButton(
                        text = "Post alert",
                        icon = Icons.Default.Add,
                        onClick = onNavigateToCreateAlert
                    )
                }
            }

            // Filter chips: All / Info / Warning / Critical
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    CategoryFilterChip(
                        category = null,
                        label = "All",
                        selected = selectedFilter == null,
                        onSelected = { selectedFilter = null }
                    )
                }
                items(AlertSeverity.values()) { severity ->
                    CategoryFilterChip(
                        category = null,
                        label = severity.name.lowercase().replaceFirstChar { it.uppercase() },
                        selected = selectedFilter == severity,
                        onSelected = { selectedFilter = severity }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Alerts list (text rows with left severity marker)
            if (filteredAlerts.isEmpty()) {
                EmptyState(
                    icon = Icons.Default.NotificationsNone,
                    title = "No active alerts",
                    message = "There are no community alerts matching this severity.",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filteredAlerts, key = { it.id }) { alert ->
                        AlertRow(alert = alert)
                    }
                }
            }
        }
    }
}

/**
 * Post Community Alert Screen (Incharge Only)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateAlertScreen(
    onNavigateBack: () -> Unit,
    onAlertCreated: () -> Unit
) {
    val repository = CommunityCareRepository
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var title by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var selectedSeverity by rememberSaveable { mutableStateOf(AlertSeverity.WARNING) }
    var dateTimeText by rememberSaveable { mutableStateOf("") }

    val isFormValid = title.trim().length >= 3 && message.trim().length >= 5

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Post alert",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Alert Notice",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Severity Segmented Control
            Column {
                Text(
                    text = "SEVERITY LEVEL",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                SegmentedControl(
                    items = listOf(AlertSeverity.INFO, AlertSeverity.WARNING, AlertSeverity.CRITICAL),
                    selectedItem = selectedSeverity,
                    onItemSelected = { selectedSeverity = it },
                    labelProvider = { it.name.lowercase().replaceFirstChar { char -> char.uppercase() } },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            AppTextField(
                value = title,
                onValueChange = { title = it },
                label = "Alert title (min 3 characters)",
                placeholder = "e.g. Water Supply Interruption"
            )

            AppTextField(
                value = message,
                onValueChange = { message = it },
                label = "Notice message (min 5 characters)",
                placeholder = "Maintenance team will service overhead tanks from 2 PM to 5 PM...",
                singleLine = false,
                minLines = 4
            )

            AppTextField(
                value = dateTimeText,
                onValueChange = { dateTimeText = it },
                label = "Scheduled time / window (optional)",
                placeholder = "e.g. Today, 2:00 PM – 5:00 PM"
            )

            Spacer(modifier = Modifier.height(16.dp))

            PrimaryButton(
                text = "Publish alert",
                enabled = isFormValid,
                onClick = {
                    val result = repository.createAlert(
                        title = title,
                        message = message,
                        severity = selectedSeverity,
                        dateTime = dateTimeText.ifBlank { null }
                    )
                    when (result) {
                        is AppResult.Success -> {
                            onAlertCreated()
                        }
                        is AppResult.Error -> {
                            scope.launch {
                                snackbarHostState.showSnackbar(result.message)
                            }
                        }
                    }
                }
            )
        }
    }
}
