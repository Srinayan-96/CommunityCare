package com.example.communitycare.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.communitycare.data.CommunityCareRepository
import com.example.communitycare.model.AppResult
import com.example.communitycare.ui.components.AppTextField
import com.example.communitycare.ui.components.PrimaryButton
import com.example.communitycare.ui.components.SecondaryButton
import kotlinx.coroutines.launch

/**
 * Screen 2: Community Setup
 * - Incharge sees "Create community" (name, location, then the code with Copy and Share)
 * - Resident sees "Join with code" (6 boxes) and "Join a household"
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WelcomeScreen(
    onStartCommunity: () -> Unit,
    onJoinCommunity: () -> Unit,
    onJoinHousehold: () -> Unit,
    onContinueToHome: () -> Unit,
    onLogout: () -> Unit = {}
) {
    val repository = CommunityCareRepository
    val currentUser = repository.currentUser
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // If user is Incharge, render Incharge setup: "Create community"
    // If user is Resident, render Resident setup: "Join with code" and "Join a household"
    if (currentUser.role.isIncharge) {
        InchargeCommunitySetup(
            onCommunityCreatedAndReady = onContinueToHome,
            onSignOut = onLogout,
            snackbarHostState = snackbarHostState
        )
    } else {
        ResidentCommunitySetup(
            onJoined = onContinueToHome,
            onNavigateToHousehold = onJoinHousehold,
            onSignOut = onLogout,
            snackbarHostState = snackbarHostState
        )
    }
}

/**
 * Incharge setup: Create community (name, location, then code with Copy & Share).
 */
@Composable
fun InchargeCommunitySetup(
    onCommunityCreatedAndReady: () -> Unit,
    onSignOut: () -> Unit,
    snackbarHostState: SnackbarHostState
) {
    val repository = CommunityCareRepository
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var createdCode by rememberSaveable { mutableStateOf<String?>(null) }
    var createdCommunityName by rememberSaveable { mutableStateOf("") }

    val isFormValid = name.trim().length >= 3 && location.trim().isNotBlank()

    fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Join Code", text)
        clipboard.setPrimaryClip(clip)
        scope.launch { snackbarHostState.showSnackbar("Code copied to clipboard: $text") }
    }

    fun shareCode(code: String, commName: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Join $commName on CommunityCare")
            putExtra(Intent.EXTRA_TEXT, "Use code $code to join $commName on CommunityCare.")
        }
        context.startActivity(Intent.createChooser(intent, "Share Join Code"))
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "COMMUNITY SETUP",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onSignOut) {
                    Text(
                        text = "Sign out",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (createdCode == null) {
                Text(
                    text = "Create community",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "As Incharge, create your residential community. You will receive a 6-character code for residents to join.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(32.dp))

                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    AppTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = "Community Name",
                        placeholder = "e.g. Greenfield Heights",
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        )
                    )

                    AppTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = "Location",
                        placeholder = "e.g. North Sector, Block A",
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        )
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    PrimaryButton(
                        text = "Create Community",
                        enabled = isFormValid,
                        onClick = {
                            when (val result = repository.createCommunity(name, "Residential Community", location)) {
                                is AppResult.Success -> {
                                    createdCode = result.data.joinCode
                                    createdCommunityName = result.data.name
                                }
                                is AppResult.Error -> {
                                    scope.launch { snackbarHostState.showSnackbar(result.message) }
                                }
                            }
                        }
                    )
                }
            } else {
                // Community Created State: Display 6-char code with Copy and Share
                Text(
                    text = createdCommunityName,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Community successfully created. Share this 6-character code with your residents to let them join.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(32.dp))

                // 6-Character Join Code Block in Monospace
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(vertical = 24.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "COMMUNITY CODE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = createdCode ?: "",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 8.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SecondaryButton(
                        text = "Copy code",
                        icon = Icons.Default.ContentCopy,
                        onClick = { copyToClipboard(createdCode ?: "") },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryButton(
                        text = "Share",
                        icon = Icons.Default.Share,
                        onClick = { shareCode(createdCode ?: "", createdCommunityName) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                PrimaryButton(
                    text = "Continue to community",
                    onClick = onCommunityCreatedAndReady,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * Resident setup: Join with code (6 boxes / monospace input) and Join a household.
 */
@Composable
fun ResidentCommunitySetup(
    onJoined: () -> Unit,
    onNavigateToHousehold: () -> Unit,
    onSignOut: () -> Unit,
    snackbarHostState: SnackbarHostState
) {
    val repository = CommunityCareRepository
    val scope = rememberCoroutineScope()

    var joinCode by rememberSaveable { mutableStateOf("") }
    var isJoining by rememberSaveable { mutableStateOf(false) }
    val isCodeValid = joinCode.trim().length >= 6

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "COMMUNITY SETUP",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onSignOut) {
                    Text(
                        text = "Sign out",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val currentCommunity = repository.getCurrentCommunitySafe()
            if (currentCommunity != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(20.dp)
                ) {
                    Text(
                        text = "CURRENTLY JOINED COMMUNITY",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = currentCommunity.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = currentCommunity.location.ifBlank { "Residential Community" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    PrimaryButton(
                        text = "Continue to Community Home",
                        onClick = onJoined,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SecondaryButton(
                        text = "Leave community",
                        isDestructive = true,
                        onClick = {
                            repository.leaveCommunity()
                            scope.launch { snackbarHostState.showSnackbar("You have left the community") }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Text(
                    text = "Join community",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Enter the 6-character code provided by your Incharge to join your residential community.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(28.dp))

                // 6 Boxes / Input for code
                Text(
                    text = "COMMUNITY CODE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                // 6-box visual representation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (i in 0 until 6) {
                        val char = if (i < joinCode.length) joinCode[i].toString() else ""
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .border(
                                    1.dp,
                                    if (char.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(12.dp)
                                )
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = char,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Hidden or clean text field to capture the characters
                AppTextField(
                    value = joinCode,
                    onValueChange = { input ->
                        val clean = input.filter { it.isLetterOrDigit() }.uppercase().take(8)
                        joinCode = clean
                    },
                    label = "Type 6-character code",
                    placeholder = "Enter 6-char code",
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                PrimaryButton(
                    text = if (isJoining) "Joining community..." else "Join with code",
                    enabled = isCodeValid && !isJoining,
                    isLoading = isJoining,
                    onClick = {
                        isJoining = true
                        repository.joinCommunityWithCloud(joinCode) { result ->
                            isJoining = false
                            when (result) {
                                is AppResult.Success -> {
                                    onJoined()
                                }
                                is AppResult.Error -> {
                                    scope.launch { snackbarHostState.showSnackbar(result.message) }
                                }
                            }
                        }
                    }
                )
            }
        }
    }
}

/**
 * Dedicated CreateCommunityScreen route.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateCommunityScreen(
    onNavigateBack: () -> Unit,
    onCommunityCreated: (String) -> Unit
) {
    val repository = CommunityCareRepository
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    InchargeCommunitySetup(
        onCommunityCreatedAndReady = onNavigateBack,
        onSignOut = onNavigateBack,
        snackbarHostState = snackbarHostState
    )
}

/**
 * Dedicated JoinCommunityScreen route.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinCommunityScreen(
    onNavigateBack: () -> Unit,
    onCommunityJoined: (String) -> Unit
) {
    val repository = CommunityCareRepository
    val snackbarHostState = remember { SnackbarHostState() }

    ResidentCommunitySetup(
        onJoined = onNavigateBack,
        onNavigateToHousehold = onNavigateBack,
        onSignOut = onNavigateBack,
        snackbarHostState = snackbarHostState
    )
}
