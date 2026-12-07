package com.example.communitycare.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.communitycare.data.CommunityCareRepository
import com.example.communitycare.data.FirebaseManager
import com.example.communitycare.model.TicketStatus
import com.example.communitycare.ui.components.EmptyState
import com.example.communitycare.ui.components.MeetingRow
import com.example.communitycare.ui.components.PrimaryButton
import com.example.communitycare.ui.components.SecondaryButton
import com.example.communitycare.ui.components.SectionHeader
import com.example.communitycare.ui.components.StatusDot
import com.example.communitycare.ui.components.TicketRow

/**
 * Screen 3: Home
 * - Header label: "Community · Role" (e.g. "Greenfield · Incharge")
 * - Title + Avatar initials
 * - Counts strip (Open / Active / Done, tap to filter Issues)
 * - Resident: Primary "Report an issue" button (52dp), Recent issues list, Next meeting row
 * - Incharge: Three outlined quick actions (Post alert, Meeting, Workers), "Needs your action" list with Assign button per row
 * - No hero banner, no cards, no emojis, no crowns. Flat divided rows.
 */
@Composable
fun HomeScreen(
    onNavigateToTickets: (TicketStatus?) -> Unit,
    onNavigateToTicketDetail: (String) -> Unit,
    onNavigateToRaiseTicket: () -> Unit,
    onNavigateToAlerts: () -> Unit,
    onNavigateToDiscuss: () -> Unit,
    onNavigateToCreateAlert: () -> Unit = {},
    onNavigateToCreateMeeting: () -> Unit = {},
    onNavigateToAssignWorker: (String) -> Unit = {},
    onNavigateToHousehold: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val repository = CommunityCareRepository
    val user = repository.currentUser
    val currentCommunity = repository.getCurrentCommunitySafe()
    val communityName = currentCommunity?.name ?: "Community"

    LaunchedEffect(user.communityId, user.id) {
        val commId = user.communityId
        if (!commId.isNullOrBlank()) {
            try {
                FirebaseManager.fetchAllCommunities()
                FirebaseManager.fetchAllHouseholds(commId)
                FirebaseManager.fetchAllHouseholdMembers()
                FirebaseManager.fetchAllHouseholdInvites()
                FirebaseManager.fetchCommunityUsers(commId)
            } catch (_: Exception) {}
        }
    }

    val openCount = repository.tickets.count { it.status == TicketStatus.OPEN }
    val activeCount = repository.tickets.count { it.status == TicketStatus.ACTIVE }
    val doneCount = repository.tickets.count { it.status == TicketStatus.DONE }

    // Initials for avatar
    val initials = user.name
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .map { it.first().uppercase() }
        .joinToString("")
        .ifEmpty { "U" }

    val nextMeeting = repository.getUpcomingMeetings().firstOrNull()
    val needsActionTickets = repository.tickets.filter { it.status == TicketStatus.OPEN }
    val recentTickets = repository.getLatestTickets(5)

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header: Label "Community · Role", Title, Avatar initials
            item {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            // Section label: 12sp uppercase with letter spacing
                            Text(
                                text = "${communityName.uppercase()} · ${user.role.displayName.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            // Large title: 30sp bold
                            Text(
                                text = "Home",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        // Avatar Initials
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Counts strip: Open / Active / Done (tap to filter Issues)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Open
                        CountStripItem(
                            count = openCount,
                            label = "Open",
                            status = TicketStatus.OPEN,
                            onClick = { onNavigateToTickets(TicketStatus.OPEN) }
                        )

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(32.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )

                        // Active
                        CountStripItem(
                            count = activeCount,
                            label = "Active",
                            status = TicketStatus.ACTIVE,
                            onClick = { onNavigateToTickets(TicketStatus.ACTIVE) }
                        )

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(32.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )

                        // Done
                        CountStripItem(
                            count = doneCount,
                            label = "Done",
                            status = TicketStatus.DONE,
                            onClick = { onNavigateToTickets(TicketStatus.DONE) }
                        )
                    }
                }
            }

            // Role-Specific Sections
            if (user.role.isIncharge) {
                // ==========================================
                // INCHARGE VIEW
                // ==========================================
                // Three outlined quick actions: [Post alert], [Meeting], [Workers]
                item {
                    Text(
                        text = "QUICK ACTIONS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SecondaryButton(
                            text = "Post alert",
                            icon = Icons.Default.Campaign,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            onClick = onNavigateToCreateAlert,
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "Meeting",
                            icon = Icons.Default.Event,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            onClick = onNavigateToCreateMeeting,
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "Workers",
                            icon = Icons.Default.Group,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            onClick = { onNavigateToTickets(TicketStatus.ACTIVE) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Section: "Needs your action" list with an Assign button per row
                item {
                    SectionHeader(
                        title = "Needs your action",
                        subtitle = "${needsActionTickets.size} unassigned or pending tickets"
                    )
                }

                if (needsActionTickets.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Default.CheckCircle,
                            title = "All caught up",
                            message = "No tickets currently pending action."
                        )
                    }
                } else {
                    items(needsActionTickets) { ticket ->
                        TicketRow(
                            ticket = ticket,
                            onClick = { onNavigateToTicketDetail(ticket.id) },
                            trailingContent = {
                                SecondaryButton(
                                    text = "Assign",
                                    onClick = { onNavigateToAssignWorker(ticket.id) },
                                    modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                                )
                            }
                        )
                    }
                }

                // Next meeting row for Incharge
                if (nextMeeting != null) {
                    item {
                        SectionHeader(
                            title = "Upcoming meeting",
                            actionText = "All meetings",
                            onActionClick = onNavigateToDiscuss
                        )
                        MeetingRow(
                            meeting = nextMeeting,
                            isAttending = nextMeeting.isAttending(user.id),
                            onAttendToggle = { repository.toggleMeetingAttendance(nextMeeting.id) }
                        )
                    }
                }
            } else {
                // ==========================================
                // RESIDENT VIEW
                // ==========================================
                // Primary "Report an issue" button
                item {
                    PrimaryButton(
                        text = "Report an issue",
                        icon = Icons.Default.Add,
                        onClick = onNavigateToRaiseTicket,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Next meeting row
                if (nextMeeting != null) {
                    item {
                        SectionHeader(
                            title = "Next meeting",
                            actionText = "View all",
                            onActionClick = onNavigateToDiscuss
                        )
                        MeetingRow(
                            meeting = nextMeeting,
                            isAttending = nextMeeting.isAttending(user.id),
                            onAttendToggle = { repository.toggleMeetingAttendance(nextMeeting.id) }
                        )
                    }
                }

                // Recent issues list
                item {
                    SectionHeader(
                        title = "Recent issues",
                        actionText = "See all",
                        onActionClick = { onNavigateToTickets(null) }
                    )
                }

                if (recentTickets.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Default.Inbox,
                            title = "No issues reported",
                            message = "Everything looks clean. Report an issue if you spot any maintenance problems."
                        )
                    }
                } else {
                    items(recentTickets) { ticket ->
                        TicketRow(
                            ticket = ticket,
                            onClick = { onNavigateToTicketDetail(ticket.id) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Minimal item for the counts strip.
 */
@Composable
private fun CountStripItem(
    count: Int,
    label: String,
    status: TicketStatus,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .semantics { contentDescription = "$count $label tickets" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusDot(status = status)
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
