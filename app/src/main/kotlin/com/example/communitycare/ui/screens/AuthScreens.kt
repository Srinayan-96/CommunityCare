package com.example.communitycare.ui.screens

import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.communitycare.data.CommunityCareRepository
import com.example.communitycare.data.FirebaseManager
import com.example.communitycare.model.AppResult
import com.example.communitycare.model.UserRole
import com.example.communitycare.ui.components.AppTextField
import com.example.communitycare.ui.components.PrimaryButton
import com.example.communitycare.ui.components.SegmentedControl
import kotlinx.coroutines.launch

private const val TAG = "AuthScreens"

/**
 * Editorial, minimal authentication screen:
 * - Segmented tabs: Sign In / Create Account
 * - Create Account:
 *   - Title: "Create account"
 *   - Role segmented toggle: Resident / Incharge with one-line description
 *   - Labelled fields: Name, Email, Phone (10 digits), Password (min 6 with show/hide)
 *   - Inline validation
 *   - Continue disabled until valid
 * - Sign In:
 *   - Title: "Sign in"
 *   - Labelled fields: Email, Password
 *   - No demo login, no visible password
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onNavigateToOnboarding: () -> Unit
) {
    val repository = CommunityCareRepository
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // 0: Sign In, 1: Create Account
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    // Sign In form state
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var isSubmitting by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    // Create Account form state
    var selectedRole by rememberSaveable { mutableStateOf(UserRole.RESIDENT) }
    var regFullName by rememberSaveable { mutableStateOf("") }
    var regEmail by rememberSaveable { mutableStateOf("") }
    var regPhone by rememberSaveable { mutableStateOf("") }
    var regPassword by rememberSaveable { mutableStateOf("") }
    var regPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var regErrorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    // Validation for Sign In
    val emailError = if (email.isNotEmpty()) repository.validateEmail(email) else null
    val passwordError = if (password.isNotEmpty()) repository.validatePassword(password) else null
    val isSignInValid = email.isNotBlank() && password.isNotBlank() && emailError == null && passwordError == null

    // Validation for Create Account
    val cleanPhone = regPhone.filter { it.isDigit() }
    val regNameError = if (regFullName.isNotEmpty()) repository.validateFullName(regFullName) else null
    val regEmailError = if (regEmail.isNotEmpty()) repository.validateEmail(regEmail) else null
    val regPhoneError = if (regPhone.isNotEmpty() && cleanPhone.length != 10) "Phone must be exactly 10 digits" else null
    val regPassError = if (regPassword.isNotEmpty()) repository.validatePassword(regPassword) else null

    val isRegisterValid = regFullName.trim().length >= 3 &&
            regEmail.trim().contains("@") && regEmail.trim().contains(".") &&
            cleanPhone.length == 10 &&
            regPassword.trim().length >= 6 &&
            !isSubmitting

    fun performLogin() {
        if (isSubmitting || !isSignInValid) return
        isSubmitting = true
        errorMessage = null

        FirebaseManager.signIn(email, password) { result ->
            isSubmitting = false
            when (result) {
                is AppResult.Success -> {
                    Log.d(TAG, "Logged in as ${result.data.name} (${result.data.role.displayName})")
                    if (result.data.communityId.isNullOrBlank()) {
                        onNavigateToOnboarding()
                    } else {
                        onLoginSuccess()
                    }
                }
                is AppResult.Error -> {
                    errorMessage = result.message
                    scope.launch {
                        snackbarHostState.showSnackbar(result.message)
                    }
                }
            }
        }
    }

    fun performRegister() {
        if (!isRegisterValid || isSubmitting) return
        isSubmitting = true
        regErrorMessage = null

        FirebaseManager.signUp(
            name = regFullName.trim(),
            email = regEmail.trim(),
            pass = regPassword.trim(),
            phone = cleanPhone,
            role = selectedRole,
            communityId = null,
            householdId = null
        ) { result ->
            isSubmitting = false
            when (result) {
                is AppResult.Success -> {
                    Log.d(TAG, "Registered new user: ${result.data.name} as ${result.data.role.displayName}")
                    onNavigateToOnboarding()
                }
                is AppResult.Error -> {
                    regErrorMessage = result.message
                    scope.launch {
                        snackbarHostState.showSnackbar(result.message)
                    }
                }
            }
        }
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
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.Start
        ) {
            // Mode switcher: segmented control between Sign In and Create Account
            SegmentedControl(
                items = listOf(0, 1),
                selectedItem = selectedTab,
                onItemSelected = {
                    selectedTab = it
                    errorMessage = null
                    regErrorMessage = null
                },
                labelProvider = { if (it == 0) "Sign in" else "Create account" },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(36.dp))

            if (selectedTab == 0) {
                // ==========================================
                // SIGN IN
                // ==========================================
                Text(
                    text = "COMMUNITYCARE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Sign in",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Enter your credentials to access your community.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(32.dp))

                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    AppTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            errorMessage = null
                        },
                        label = "Email",
                        placeholder = "name@example.com",
                        errorMessage = emailError,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        )
                    )

                    AppTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                        },
                        label = "Password",
                        placeholder = "Enter password",
                        errorMessage = passwordError,
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { isPasswordVisible = !isPasswordVisible },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (isPasswordVisible) "Hide password" else "Show password",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        )
                    )

                    AnimatedVisibility(
                        visible = errorMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    PrimaryButton(
                        text = if (isSubmitting) "Signing in..." else "Continue",
                        onClick = { performLogin() },
                        enabled = isSignInValid && !isSubmitting,
                        isLoading = isSubmitting
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "New here?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { selectedTab = 1 }) {
                        Text(
                            text = "Create account",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                // ==========================================
                // CREATE ACCOUNT
                // ==========================================
                Text(
                    text = "COMMUNITYCARE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Create account",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Role Segmented Toggle
                Text(
                    text = "SELECT ROLE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                SegmentedControl(
                    items = listOf(UserRole.RESIDENT, UserRole.INCHARGE),
                    selectedItem = selectedRole,
                    onItemSelected = { selectedRole = it },
                    labelProvider = { it.displayName },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (selectedRole.isIncharge) {
                        "Create the community, verify tickets, assign workers, post alerts."
                    } else {
                        "Join with 6-character code, report issues with photo, comment, RSVP."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(24.dp))

                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Full Name
                    AppTextField(
                        value = regFullName,
                        onValueChange = {
                            regFullName = it
                            regErrorMessage = null
                        },
                        label = "Full Name",
                        placeholder = "Alex Rivera",
                        errorMessage = regNameError,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                    )

                    // Email Address
                    AppTextField(
                        value = regEmail,
                        onValueChange = {
                            regEmail = it
                            regErrorMessage = null
                        },
                        label = "Email Address",
                        placeholder = "alex@example.com",
                        errorMessage = regEmailError,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        )
                    )

                    // Phone Number (10 Digits)
                    AppTextField(
                        value = regPhone,
                        onValueChange = { input ->
                            val digitsOnly = input.filter { it.isDigit() }.take(10)
                            regPhone = digitsOnly
                            regErrorMessage = null
                        },
                        label = "Phone (10 digits)",
                        placeholder = "9876543210",
                        errorMessage = regPhoneError,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Next
                        )
                    )

                    // Password (min 6 with show/hide)
                    AppTextField(
                        value = regPassword,
                        onValueChange = {
                            regPassword = it
                            regErrorMessage = null
                        },
                        label = "Password (min 6)",
                        placeholder = "Enter password",
                        errorMessage = regPassError,
                        visualTransformation = if (regPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { regPasswordVisible = !regPasswordVisible },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (regPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (regPasswordVisible) "Hide password" else "Show password",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        )
                    )

                    AnimatedVisibility(
                        visible = regErrorMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Text(
                            text = regErrorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    PrimaryButton(
                        text = if (isSubmitting) "Creating account..." else "Continue",
                        onClick = { performRegister() },
                        enabled = isRegisterValid && !isSubmitting,
                        isLoading = isSubmitting
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Already have an account?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { selectedTab = 0 }) {
                        Text(
                            text = "Sign in",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dedicated RegisterScreen route.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    onRegisterSuccess: () -> Unit,
    onNavigateToLogin: () -> Unit
) {
    LoginScreen(
        onLoginSuccess = onRegisterSuccess,
        onNavigateToRegister = {},
        onNavigateToOnboarding = onRegisterSuccess
    )
}
