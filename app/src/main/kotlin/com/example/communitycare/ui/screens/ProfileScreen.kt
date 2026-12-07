package com.example.communitycare.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.communitycare.data.CommunityCareRepository
import com.example.communitycare.ui.components.SecondaryButton
import kotlinx.coroutines.launch

/**
 * Screen 8: Profile
 * - Avatar initials, name, email
 * - Rows for Role, Phone, Community, Location
 * - Join code block in monospace with Copy
 * - Sign out outlined button in error colour (#B42318)
 * - No password anywhere. No demo role toggle anywhere.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onNavigateToOnboarding: () -> Unit,
    onNavigateToJoinHousehold: () -> Unit,
    onLogout: () -> Unit = {}
) {
    val context = LocalContext.current
    val repository = CommunityCareRepository
    val user = repository.currentUser
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val community = repository.getCurrentCommunitySafe()
    val householdResult = repository.getMyHousehold().getOrNull()
    val household = householdResult?.household
    val householdRole = householdResult?.currentUserRole

    var showLogoutDialog by remember { mutableStateOf(false) }
    var showLeaveCommunityDialog by remember { mutableStateOf(false) }
    var showLeaveHouseholdDialog by remember { mutableStateOf(false) }

    val initials = user.name
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .map { it.first().uppercase() }
        .joinToString("")
        .ifEmpty { "U" }

    fun copyCode(code: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Join Code", code)
        clipboard.setPrimaryClip(clip)
        scope.launch { snackbarHostState.showSnackbar("Join code copied: $code") }
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Column {
                    Text(
                        text = "COMMUNITY CARE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Profile",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // User Identity: Avatar, Name, Email
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column {
                        Text(
                            text = user.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = user.email,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Information Rows: Role, Phone, Community, Location, Household
            item {
                Text(
                    text = "ACCOUNT DETAILS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Role Row
            item {
                ProfileInfoRow(
                    label = "Role",
                    value = user.role.displayName
                )
            }

            // Phone Row
            item {
                ProfileInfoRow(
                    label = "Phone",
                    value = if (user.phone.isNotBlank()) user.phone else "Not set"
                )
            }

            // Community Row
            item {
                ProfileInfoRow(
                    label = "Community",
                    value = community?.name ?: "None"
                )
            }

            // Location Row
            item {
                ProfileInfoRow(
                    label = "Location",
                    value = community?.location ?: "None"
                )
            }

            // Household Row & Actions
            if (household != null) {
                item {
                    val roleSuffix = if (householdRole != null) " · ${householdRole.displayName}" else ""
                    ProfileInfoRow(
                        label = "Household",
                        value = "${household.name} (Flat ${household.unitNumber}$roleSuffix)"
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SecondaryButton(
                            text = "Manage household",
                            onClick = onNavigateToJoinHousehold,
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "Leave household",
                            isDestructive = true,
                            onClick = { showLeaveHouseholdDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                item {
                    ProfileInfoRow(
                        label = "Household",
                        value = "Not assigned"
                    )
                }
                item {
                    SecondaryButton(
                        text = "Create household",
                        onClick = onNavigateToJoinHousehold,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Leave Community action (if user belongs to one)
            if (community != null) {
                item {
                    SecondaryButton(
                        text = "Leave community",
                        isDestructive = true,
                        onClick = { showLeaveCommunityDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Join code block in monospace with Copy (Admin / Incharge ONLY)
            if (user.role.isIncharge && community != null && community.joinCode.isNotBlank()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "COMMUNITY JOIN CODE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = community.joinCode,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 4.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        SecondaryButton(
                            text = "Copy",
                            icon = Icons.Default.ContentCopy,
                            onClick = { copyCode(community.joinCode) }
                        )
                    }
                }
            }

            // Sign out outlined button in error colour
            item {
                Spacer(modifier = Modifier.height(16.dp))
                SecondaryButton(
                    text = "Sign out",
                    icon = Icons.Default.ExitToApp,
                    isDestructive = true,
                    onClick = { showLogoutDialog = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Sign out confirmation dialog
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(text = "Sign out?") },
            text = { Text(text = "Are you sure you want to sign out of your account?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        com.example.communitycare.data.FirebaseManager.signOut()
                        repository.logout()
                        onLogout()
                    }
                ) {
                    Text(
                        text = "Sign out",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(text = "Cancel")
                }
            }
        )
    }

    // Leave Household confirmation dialog
    if (showLeaveHouseholdDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveHouseholdDialog = false },
            title = { Text(text = "Leave household?") },
            text = { Text(text = "Are you sure you want to leave ${household?.name ?: "your household"} (Unit ${household?.unitNumber ?: ""})?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveHouseholdDialog = false
                        repository.leaveHousehold()
                        scope.launch { snackbarHostState.showSnackbar("You have left your household") }
                    }
                ) {
                    Text(
                        text = "Leave",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveHouseholdDialog = false }) {
                    Text(text = "Cancel")
                }
            }
        )
    }

    // Leave Community confirmation dialog
    if (showLeaveCommunityDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveCommunityDialog = false },
            title = { Text(text = "Leave community?") },
            text = { Text(text = "Are you sure you want to leave ${community?.name ?: "this community"}? This will also remove you from your current household.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveCommunityDialog = false
                        repository.leaveCommunity()
                        onNavigateToOnboarding()
                    }
                ) {
                    Text(
                        text = "Leave community",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveCommunityDialog = false }) {
                    Text(text = "Cancel")
                }
            }
        )
    }
}

/**
 * Clean divided profile info row.
 */
@Composable
private fun ProfileInfoRow(
    label: String,
    value: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}
