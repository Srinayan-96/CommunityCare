package com.example.communitycare.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.communitycare.data.CommunityCareRepository
import com.example.communitycare.model.AppResult
import com.example.communitycare.model.Ticket
import com.example.communitycare.model.TicketCategory
import com.example.communitycare.model.TicketPriority
import com.example.communitycare.model.TicketStatus
import com.example.communitycare.model.toFormattedDateTime
import com.example.communitycare.model.toRelativeTime
import com.example.communitycare.ui.components.AppTextField
import com.example.communitycare.ui.components.CategoryFilterChip
import com.example.communitycare.ui.components.EmptyState
import com.example.communitycare.ui.components.PrimaryButton
import com.example.communitycare.ui.components.PriorityChip
import com.example.communitycare.ui.components.SecondaryButton
import com.example.communitycare.ui.components.SectionHeader
import com.example.communitycare.ui.components.SegmentedControl
import com.example.communitycare.ui.components.StatusDot
import com.example.communitycare.ui.components.TicketRow
import com.example.communitycare.ui.components.UriImage
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

private const val TAG = "TicketScreens"

/**
 * Screen 4: Issues
 * - Tabs: Open / Active / Done with counts
 * - Search field
 * - Category filter chips (outlined; selected is filled ink)
 * - Divided list rows (status dot, title, reporter, priority text, thumbnail)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicketListScreen(
    initialStatus: TicketStatus? = null,
    onNavigateToDetail: (String) -> Unit,
    onNavigateToRaiseTicket: () -> Unit
) {
    val repository = CommunityCareRepository
    val user = repository.currentUser

    var selectedTabIndex by rememberSaveable {
        mutableIntStateOf(
            when (initialStatus) {
                TicketStatus.OPEN, null -> 0
                TicketStatus.ACTIVE -> 1
                TicketStatus.DONE -> 2
            }
        )
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<TicketCategory?>(null) }

    val currentStatus = when (selectedTabIndex) {
        0 -> TicketStatus.OPEN
        1 -> TicketStatus.ACTIVE
        else -> TicketStatus.DONE
    }

    val openCount = repository.tickets.count { it.status == TicketStatus.OPEN }
    val activeCount = repository.tickets.count { it.status == TicketStatus.ACTIVE }
    val doneCount = repository.tickets.count { it.status == TicketStatus.DONE }

    val filteredTickets = repository.filterTickets(
        status = currentStatus,
        category = selectedCategory,
        query = searchQuery
    )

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
            // Header: Large title "Issues" + optional "Report" button for Residents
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
                        text = "Issues",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (!user.role.isIncharge) {
                    SecondaryButton(
                        text = "Report",
                        icon = Icons.Default.Add,
                        onClick = onNavigateToRaiseTicket
                    )
                }
            }

            // Tabs: Open / Active / Done with counts
            TabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                        height = 3.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                divider = {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            ) {
                val tabTitles = listOf(
                    "Open ($openCount)",
                    "Active ($activeCount)",
                    "Done ($doneCount)"
                )
                tabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTabIndex == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                }
            }

            // Search Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(text = "Search issues...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                )
            }

            // Category Chips (outlined; selected is filled ink)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    CategoryFilterChip(
                        category = null,
                        label = "All",
                        selected = selectedCategory == null,
                        onSelected = { selectedCategory = null }
                    )
                }
                items(TicketCategory.values()) { category ->
                    CategoryFilterChip(
                        category = category,
                        label = category.displayName,
                        selected = selectedCategory == category,
                        onSelected = { selectedCategory = category }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Divided List Rows
            if (filteredTickets.isEmpty()) {
                EmptyState(
                    icon = Icons.Default.Inbox,
                    title = "No issues found",
                    message = "No issues match the selected filters or search term.",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filteredTickets, key = { it.id }) { ticket ->
                        TicketRow(
                            ticket = ticket,
                            onClick = { onNavigateToDetail(ticket.id) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Screen 5: Report Issue
 * - Back arrow + title "Report an issue"
 * - Dashed photo row (handles camera permission)
 * - Title (min 5 chars)
 * - Category chips (outlined; selected is filled ink)
 * - Priority segmented control (Low, Medium, High)
 * - Description (min 15 chars)
 * - Submit button: full width, 52dp, ink background with white text, disabled until valid
 * - Confirmation snackbar
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RaiseTicketScreen(
    onNavigateBack: () -> Unit,
    onTicketSubmitted: (String) -> Unit
) {
    val context = LocalContext.current
    val repository = CommunityCareRepository
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(TicketCategory.Water) }
    var selectedPriority by rememberSaveable { mutableStateOf(TicketPriority.Medium) }
    var capturedImageUri by rememberSaveable { mutableStateOf<String?>(null) }
    var isSubmitting by rememberSaveable { mutableStateOf(false) }

    var showPermissionRationale by remember { mutableStateOf(false) }
    var showPermissionDeniedSettingsDialog by remember { mutableStateOf(false) }

    // Camera capture launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            try {
                val file = File(context.cacheDir, "issue_${System.currentTimeMillis()}.jpg")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                capturedImageUri = Uri.fromFile(file).toString()
                Log.d(TAG, "Photo captured successfully: $capturedImageUri")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save camera bitmap", e)
                scope.launch { snackbarHostState.showSnackbar("Failed to process captured image") }
            }
        }
    }

    // Permission request launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            try {
                cameraLauncher.launch(null)
            } catch (e: Exception) {
                scope.launch { snackbarHostState.showSnackbar("Could not launch camera") }
            }
        } else {
            showPermissionDeniedSettingsDialog = true
        }
    }

    fun requestCamera() {
        val permission = android.Manifest.permission.CAMERA
        val isGranted = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            permission
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (isGranted) {
            try {
                cameraLauncher.launch(null)
            } catch (e: Exception) {
                scope.launch { snackbarHostState.showSnackbar("Could not launch camera") }
            }
        } else {
            showPermissionRationale = true
        }
    }

    // Validation
    val titleError = if (title.isNotEmpty()) repository.validateTitle(title) else null
    val descError = if (description.isNotEmpty()) repository.validateDescription(description) else null
    val photoError = if (title.isNotEmpty() && capturedImageUri == null) "Photo is required to report an issue" else null

    val isFormValid = title.trim().length >= 5 &&
            description.trim().length >= 15 &&
            capturedImageUri != null &&
            !isSubmitting

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Report an issue",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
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
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Dashed photo row
            val borderColor = MaterialTheme.colorScheme.outline
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .drawBehind {
                        val stroke = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 16f), 0f)
                        )
                        drawRoundRect(
                            color = borderColor,
                            cornerRadius = CornerRadius(12.dp.toPx()),
                            style = stroke
                        )
                    }
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { requestCamera() },
                contentAlignment = Alignment.Center
            ) {
                if (capturedImageUri != null) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        UriImage(
                            uriString = capturedImageUri,
                            modifier = Modifier.fillMaxSize(),
                            contentDescription = "Captured photo preview"
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                                .clickable { requestCamera() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Retake",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "Take photo",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Add photo (required)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap to open camera",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (photoError != null) {
                Text(
                    text = photoError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // Title (min 5 chars)
            AppTextField(
                value = title,
                onValueChange = { title = it },
                label = "Issue title (min 5 characters)",
                placeholder = "e.g. Water pipe leaking near Tower B",
                errorMessage = titleError
            )

            // Category Chips (outlined; selected is filled ink)
            Column {
                Text(
                    text = "CATEGORY",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TicketCategory.values()) { cat ->
                        CategoryFilterChip(
                            category = cat,
                            label = cat.displayName,
                            selected = selectedCategory == cat,
                            onSelected = { selectedCategory = cat }
                        )
                    }
                }
            }

            // Priority Segmented Control
            Column {
                Text(
                    text = "PRIORITY",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                SegmentedControl(
                    items = listOf(TicketPriority.Low, TicketPriority.Medium, TicketPriority.High),
                    selectedItem = selectedPriority,
                    onItemSelected = { selectedPriority = it },
                    labelProvider = { it.displayName },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Description (min 15 chars)
            AppTextField(
                value = description,
                onValueChange = { description = it },
                label = "Description (min 15 characters)",
                placeholder = "Describe the problem, location, and urgency...",
                errorMessage = descError,
                singleLine = false,
                minLines = 4
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Submit Button: full width, 52dp, ink background with white text
            PrimaryButton(
                text = if (isSubmitting) "Submitting issue..." else "Submit issue",
                enabled = isFormValid,
                isLoading = isSubmitting,
                onClick = {
                    if (isSubmitting) return@PrimaryButton
                    isSubmitting = true

                    val result = repository.raiseTicket(
                        title = title,
                        description = description,
                        category = selectedCategory,
                        priority = selectedPriority,
                        imageUri = capturedImageUri
                    )

                    when (result) {
                        is AppResult.Success -> {
                            scope.launch {
                                snackbarHostState.showSnackbar("Issue reported successfully!")
                            }
                            onTicketSubmitted(result.data.id)
                        }
                        is AppResult.Error -> {
                            isSubmitting = false
                            scope.launch {
                                snackbarHostState.showSnackbar(result.message)
                            }
                        }
                    }
                }
            )
        }
    }

    // Permission Dialog
    if (showPermissionRationale) {
        AlertDialog(
            onDismissRequest = { showPermissionRationale = false },
            title = { Text(text = "Camera access needed") },
            text = { Text(text = "A photo is required to report an issue so the Incharge can verify the problem.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionRationale = false
                        permissionLauncher.launch(android.Manifest.permission.CAMERA)
                    }
                ) {
                    Text(text = "Allow")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionRationale = false }) {
                    Text(text = "Cancel")
                }
            }
        )
    }

    if (showPermissionDeniedSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDeniedSettingsDialog = false },
            title = { Text(text = "Camera permission required") },
            text = { Text(text = "Camera access was denied. You can enable it in device settings to take photos.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionDeniedSettingsDialog = false
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    }
                ) {
                    Text(text = "Open settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDeniedSettingsDialog = false }) {
                    Text(text = "Cancel")
                }
            }
        )
    }
}

/**
 * Ticket Detail Screen
 * - Status dot + title + reporter + category + priority
 * - Photo if present
 * - Worker info (call worker)
 * - Incharge actions: Assign (Open -> Active), Mark Done (Active -> Done).
 * - Hidden from Residents (never disabled).
 * - Divided timeline & comments.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicketDetailScreen(
    ticketId: String,
    onNavigateBack: () -> Unit,
    onNavigateToAssignWorker: (String) -> Unit
) {
    val context = LocalContext.current
    val repository = CommunityCareRepository
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val ticket = repository.getTicketById(ticketId)
    val currentUser = repository.currentUser
    val isIncharge = currentUser.role.isIncharge

    var commentText by rememberSaveable { mutableStateOf("") }
    var showVerifyDialog by remember { mutableStateOf(false) }

    if (ticket == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(text = "Issue Details") },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            EmptyState(
                icon = Icons.Default.Inbox,
                title = "Issue not found",
                message = "The requested issue could not be found.",
                modifier = Modifier.padding(padding)
            )
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Issue #${ticket.id.takeLast(6).uppercase()}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Issue: ${ticket.title}\nStatus: ${ticket.status.displayName}\nReporter: ${ticket.reporter}\n${ticket.description}"
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Issue"))
                        }
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = "Share")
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
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Status and Priority Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusDot(status = ticket.status)
                    Text(
                        text = ticket.status.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                PriorityChip(priority = ticket.priority)
            }

            // Title
            Text(
                text = ticket.title,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Metadata row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = ticket.reporter,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = ticket.category.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = ticket.createdAt.toRelativeTime(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // Photo (if available)
            if (!ticket.imageUri.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant)
                ) {
                    UriImage(
                        uriString = ticket.imageUri,
                        modifier = Modifier.fillMaxSize(),
                        contentDescription = "Photo of issue",
                        contentScale = ContentScale.Crop
                    )
                }
            }

            // Description
            Column {
                Text(
                    text = "DESCRIPTION",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = ticket.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Worker Info (if assigned)
            if (!ticket.assignedWorker.isNullOrBlank()) {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ASSIGNED WORKER",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = ticket.assignedWorker,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (!ticket.targetDate.isNullOrBlank()) {
                        Text(
                            text = "Target completion: ${ticket.targetDate}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!ticket.workerPhone.isNullOrBlank()) {
                        SecondaryButton(
                            text = "Call worker (${ticket.workerPhone})",
                            icon = Icons.Default.Call,
                            onClick = {
                                val intent = Intent(Intent.ACTION_DIAL).apply {
                                    data = Uri.parse("tel:${ticket.workerPhone}")
                                }
                                context.startActivity(intent)
                            }
                        )
                    }
                }
            }

            // Incharge actions: Assign (Open -> Active) or Mark Done (Active -> Done)
            // Note: Incharge-only buttons are completely hidden from Residents!
            if (isIncharge) {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                when (ticket.status) {
                    TicketStatus.OPEN -> {
                        PrimaryButton(
                            text = "Assign worker",
                            onClick = { onNavigateToAssignWorker(ticket.id) }
                        )
                    }
                    TicketStatus.ACTIVE -> {
                        PrimaryButton(
                            text = "Mark done",
                            onClick = { showVerifyDialog = true }
                        )
                    }
                    TicketStatus.DONE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusDot(status = TicketStatus.DONE)
                            Text(
                                text = "Issue resolved and verified",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // Timeline / History
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "STATUS HISTORY",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ticket.history.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(top = 6.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Moved to ${entry.toStatus.displayName} by ${entry.changedBy}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${entry.comment} · ${entry.timestamp.toRelativeTime()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // Comments
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "COMMENTS (${ticket.comments.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ticket.comments.forEach { comment ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = comment.authorName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = comment.createdAt.toRelativeTime(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = comment.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Add comment input
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = commentText,
                        onValueChange = { commentText = it },
                        placeholder = { Text(text = "Add comment...") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (commentText.trim().isNotBlank()) {
                                repository.addTicketComment(ticket.id, commentText)
                                commentText = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = "Send",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }

    if (showVerifyDialog) {
        AlertDialog(
            onDismissRequest = { showVerifyDialog = false },
            title = { Text(text = "Mark issue as done?") },
            text = { Text(text = "This will close the ticket and notify the resident that work is completed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showVerifyDialog = false
                        repository.markTicketVerified(ticket.id)
                    }
                ) {
                    Text(text = "Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showVerifyDialog = false }) {
                    Text(text = "Cancel")
                }
            }
        )
    }
}

/**
 * Assign Worker Screen (Incharge Only)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignWorkerScreen(
    ticketId: String,
    onNavigateBack: () -> Unit,
    onAssignedSuccess: () -> Unit
) {
    val repository = CommunityCareRepository
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val ticket = repository.getTicketById(ticketId)

    var workerName by rememberSaveable { mutableStateOf("") }
    var workerPhone by rememberSaveable { mutableStateOf("") }
    var targetDateText by rememberSaveable { mutableStateOf("Tomorrow, 5:00 PM") }

    val isFormValid = workerName.trim().length >= 3 &&
            workerPhone.filter { it.isDigit() }.length == 10 &&
            targetDateText.trim().isNotBlank()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Assign worker",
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
            if (ticket != null) {
                Text(
                    text = ticket.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Assigning a technician will move this ticket from Open to Active.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AppTextField(
                value = workerName,
                onValueChange = { workerName = it },
                label = "Worker name",
                placeholder = "e.g. Ramesh Kumar (Plumbing)"
            )

            AppTextField(
                value = workerPhone,
                onValueChange = { input ->
                    val clean = input.filter { it.isDigit() }.take(10)
                    workerPhone = clean
                },
                label = "Phone (10 digits)",
                placeholder = "9876543210",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
            )

            AppTextField(
                value = targetDateText,
                onValueChange = { targetDateText = it },
                label = "Target completion date",
                placeholder = "e.g. Tomorrow, 5:00 PM"
            )

            Spacer(modifier = Modifier.height(16.dp))

            PrimaryButton(
                text = "Assign & activate ticket",
                enabled = isFormValid,
                onClick = {
                    val result = repository.assignAndVerifyTicket(
                        ticketId = ticketId,
                        workerName = workerName,
                        workerPhone = workerPhone,
                        targetDate = targetDateText,
                        targetDateMillis = System.currentTimeMillis() + 86400000L
                    )
                    when (result) {
                        is AppResult.Success -> {
                            onAssignedSuccess()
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
