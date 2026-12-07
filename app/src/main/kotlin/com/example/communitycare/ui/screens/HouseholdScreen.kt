package com.example.communitycare.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.communitycare.data.CommunityCareRepository
import com.example.communitycare.data.FirebaseManager
import com.example.communitycare.model.AdminHouseholdSummary
import com.example.communitycare.model.AppResult
import com.example.communitycare.model.CommunityMemberDetail
import com.example.communitycare.model.HouseholdInvite
import com.example.communitycare.model.HouseholdMemberDetail
import com.example.communitycare.model.HouseholdRole
import com.example.communitycare.model.HouseholdWithMembers
import com.example.communitycare.ui.components.AppTextField
import com.example.communitycare.ui.components.EmptyState
import com.example.communitycare.ui.components.PrimaryButton
import com.example.communitycare.ui.components.SecondaryButton
import com.example.communitycare.ui.components.SectionHeader
import com.example.communitycare.ui.components.SegmentedControl
import kotlinx.coroutines.launch

@Composable
fun HouseholdScreen(
    repository: CommunityCareRepository,
    modifier: Modifier = Modifier
) {
    val user = repository.currentUser
    val community = repository.getCurrentCommunitySafe()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Fetch latest community members from cloud when tab is opened
    LaunchedEffect(user.communityId, user.id) {
        val commId = user.communityId
        if (!commId.isNullOrBlank()) {
            FirebaseManager.fetchCommunityUsers(commId) { cloudUsers ->
                cloudUsers.forEach { repository.addOrUpdateUser(it) }
            }
        }
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {

            Text(
                text = (community?.name ?: "Community").uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (user.role.isIncharge) "Households & Members" else "My Household",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (user.role.isIncharge) {
                AdminHouseholdView(
                    repository = repository,
                    modifier = Modifier.weight(1f)
                )
            } else {
                ResidentHouseholdView(
                    repository = repository,
                    onShowMessage = { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AdminHouseholdView(
    repository: CommunityCareRepository,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf("Households") }
    val households = repository.getAdminHouseholds().getOrNull().orEmpty()
    val unassignedCount = repository.getUnassignedResidentsCount().getOrNull() ?: 0
    val allMembers = repository.getCommunityMembers().getOrNull().orEmpty()

    Column(modifier = modifier.fillMaxSize()) {
        SegmentedControl(
            items = listOf("Households", "All Members"),
            selectedItem = selectedTab,
            onItemSelected = { selectedTab = it },
            labelProvider = { it }
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedTab == "Households") {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionHeader(
                        title = "${households.size} Households · $unassignedCount unassigned residents"
                    )
                }

                if (households.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Default.Home,
                            title = "No households yet",
                            message = "Residents have not created any households yet."
                        )
                    }
                } else {
                    items(households, key = { it.id }) { summary ->
                        val detail = repository.getAdminHouseholdDetail(summary.id).getOrNull()
                        AdminHouseholdCard(summary = summary, detail = detail)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                item {
                    SectionHeader(title = "${allMembers.size} Community Members")
                }

                if (allMembers.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Default.Groups,
                            title = "No members yet",
                            message = "Share your community join code from Profile so residents can join."
                        )
                    }
                } else {
                    items(allMembers, key = { it.id }) { member ->
                        val household = member.householdId?.let { hhId ->
                            repository.households.find { it.id == hhId }
                        }
                        CommunityMemberRow(member = member, flatNumber = household?.unitNumber)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminHouseholdCard(
    summary: AdminHouseholdSummary,
    detail: HouseholdWithMembers?
) {
    var expanded by remember { mutableStateOf(true) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Flat ${summary.flatNumber} · ${summary.name}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${summary.memberCount} member${if (summary.memberCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))

                val members = detail?.members.orEmpty()
                if (members.isEmpty()) {
                    Text(
                        text = "No members found in this household.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    members.forEachIndexed { index, member ->
                        HouseholdMemberRow(member = member)
                        if (index < members.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommunityMemberRow(
    member: CommunityMemberDetail,
    flatNumber: String?
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = member.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = member.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (!flatNumber.isNullOrBlank()) "Flat $flatNumber" else "No household",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = member.role.displayName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ResidentHouseholdView(
    repository: CommunityCareRepository,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var emailQuery by remember { mutableStateOf("") }

    val myHousehold = repository.getMyHousehold().getOrNull()
    val myPendingInvites = repository.getMyPendingInvites().getOrNull().orEmpty()
    val isHouseholdAdmin = myHousehold?.currentUserRole == HouseholdRole.HOUSEHOLD_ADMIN
    val sentPendingInvites = if (myHousehold != null && isHouseholdAdmin) {
        repository.getHouseholdPendingInvites(myHousehold.household.id).getOrNull().orEmpty()
    } else {
        emptyList()
    }
    val emailCandidates = if (myHousehold != null && isHouseholdAdmin && emailQuery.isNotBlank()) {
        repository.searchCommunityMembersByEmail(emailQuery).getOrNull().orEmpty()
    } else {
        emptyList()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. My Household card or Create Household prompt
        item {
            if (myHousehold == null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "No household yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Create your own household to become Household Admin, or accept an invitation below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        PrimaryButton(
                            text = "Create Household",
                            onClick = { showCreateDialog = true },
                            icon = Icons.Default.Add
                        )
                    }
                }
            } else {
                MyHouseholdSummaryCard(
                    householdWithMembers = myHousehold,
                    onLeaveClick = {
                        when (val res = repository.leaveHousehold()) {
                            is AppResult.Success -> onShowMessage("Left household")
                            is AppResult.Error -> onShowMessage(res.message)
                        }
                    }
                )
            }
        }

        // 2. Household Admin only: search community members by email & send invite request
        if (myHousehold != null && isHouseholdAdmin) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Invite Community Member",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Search members in your community by email to send a household request.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        AppTextField(
                            value = emailQuery,
                            onValueChange = { emailQuery = it },
                            label = "Search by member email",
                            placeholder = "resident@example.com",
                            leadingIcon = Icons.Default.Search
                        )

                        if (emailQuery.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            if (emailCandidates.isEmpty()) {
                                Text(
                                    text = "No matching member found in your community.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                emailCandidates.forEachIndexed { idx, candidate ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = candidate.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = candidate.email,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        when {
                                            candidate.hasPendingInvite -> {
                                                Text(
                                                    text = "Requested",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            candidate.alreadyInHousehold -> {
                                                Text(
                                                    text = "In household",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            else -> {
                                                SecondaryButton(
                                                    text = "Send Request",
                                                    onClick = {
                                                        repository.inviteToHouseholdWithCloud(
                                                            householdId = myHousehold.household.id,
                                                            name = candidate.name,
                                                            email = candidate.email
                                                        ) { res ->
                                                            when (res) {
                                                                is AppResult.Success -> {
                                                                    emailQuery = ""
                                                                    onShowMessage("Request sent to ${candidate.name}")
                                                                }
                                                                is AppResult.Error -> onShowMessage(res.message)
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    if (idx < emailCandidates.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                            }
                        }

                        if (sentPendingInvites.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "PENDING SENT REQUESTS (${sentPendingInvites.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            sentPendingInvites.forEach { invite ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = invite.invitedName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = invite.invitedEmail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    SecondaryButton(
                                        text = "Cancel",
                                        isDestructive = true,
                                        onClick = {
                                            when (val res = repository.cancelHouseholdInvite(myHousehold.household.id, invite.id)) {
                                                is AppResult.Success -> onShowMessage("Invite cancelled")
                                                is AppResult.Error -> onShowMessage(res.message)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Incoming Invitations for the Resident
        item {
            SectionHeader(title = "Invitations (${myPendingInvites.size})")
        }

        if (myPendingInvites.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.MailOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "No pending household invitations.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(myPendingInvites, key = { it.id }) { invite ->
                IncomingInviteCard(
                    invite = invite,
                    canAccept = myHousehold == null,
                    onAccept = {
                        when (val res = repository.acceptHouseholdInvite(invite.id)) {
                            is AppResult.Success -> onShowMessage("Joined Flat ${invite.flatNumber}")
                            is AppResult.Error -> onShowMessage(res.message)
                        }
                    },
                    onDecline = {
                        when (val res = repository.declineHouseholdInvite(invite.id)) {
                            is AppResult.Success -> onShowMessage("Invitation declined")
                            is AppResult.Error -> onShowMessage(res.message)
                        }
                    }
                )
            }
        }
    }

    if (showCreateDialog) {
        CreateHouseholdDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { hhName, flatNum ->
                when (val res = repository.createHousehold(hhName, flatNum)) {
                    is AppResult.Success -> {
                        showCreateDialog = false
                        onShowMessage("Created ${res.data.household.name} (Flat ${res.data.household.unitNumber})")
                    }
                    is AppResult.Error -> onShowMessage(res.message)
                }
            }
        )
    }
}

@Composable
private fun MyHouseholdSummaryCard(
    householdWithMembers: HouseholdWithMembers,
    onLeaveClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = householdWithMembers.household.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Flat ${householdWithMembers.household.unitNumber} · ${householdWithMembers.currentUserRole?.displayName ?: "Member"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SecondaryButton(
                    text = "Leave",
                    isDestructive = true,
                    onClick = onLeaveClick
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "HOUSEHOLD MEMBERS (${householdWithMembers.members.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            householdWithMembers.members.forEachIndexed { index, member ->
                HouseholdMemberRow(member = member)
                if (index < householdWithMembers.members.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HouseholdMemberRow(member: HouseholdMemberDetail) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = member.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = member.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = member.role.displayName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (member.role == HouseholdRole.HOUSEHOLD_ADMIN) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun IncomingInviteCard(
    invite: HouseholdInvite,
    canAccept: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "${invite.householdName} (Flat ${invite.flatNumber})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Invited by ${invite.invitedByName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(
                    text = "Accept",
                    enabled = canAccept,
                    onClick = onAccept,
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Decline",
                    isDestructive = true,
                    onClick = onDecline,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CreateHouseholdDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, flatNumber: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var flatNumber by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Create Household",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "You will become Household Admin for this flat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AppTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Household Name",
                    placeholder = "e.g., Green Villa"
                )
                AppTextField(
                    value = flatNumber,
                    onValueChange = { flatNumber = it },
                    label = "Flat / Unit Number",
                    placeholder = "e.g., 302"
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name, flatNumber) },
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Create", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}
