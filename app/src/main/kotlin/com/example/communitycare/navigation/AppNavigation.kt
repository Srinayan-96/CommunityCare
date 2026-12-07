package com.example.communitycare.navigation

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.communitycare.TicketDetailActivity
import com.example.communitycare.data.CommunityCareRepository
import com.example.communitycare.model.TicketStatus
import com.example.communitycare.ui.screens.AlertListScreen
import com.example.communitycare.ui.screens.AssignWorkerScreen
import com.example.communitycare.ui.screens.CreateAlertScreen
import com.example.communitycare.ui.screens.CreateCommunityScreen
import com.example.communitycare.ui.screens.CreateMeetingScreen
import com.example.communitycare.ui.screens.DiscussScreen
import com.example.communitycare.ui.screens.HomeScreen
import com.example.communitycare.ui.screens.HouseholdScreen
import com.example.communitycare.ui.screens.JoinCommunityScreen
import com.example.communitycare.ui.screens.LoginScreen
import com.example.communitycare.ui.screens.ProfileScreen
import com.example.communitycare.ui.screens.RaiseTicketScreen
import com.example.communitycare.ui.screens.RegisterScreen
import com.example.communitycare.ui.screens.TicketDetailScreen
import com.example.communitycare.ui.screens.TicketListScreen
import com.example.communitycare.ui.screens.TopicDetailScreen
import com.example.communitycare.ui.screens.WelcomeScreen

/**
 * Route constants for type-safe destination references.
 */
object AppRoutes {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val ONBOARDING = "onboarding"
    const val CREATE_COMMUNITY = "createCommunity"
    const val JOIN_COMMUNITY = "joinCommunity"
    const val HOUSEHOLDS = "households"

    const val HOME = "home"
    const val TICKETS = "tickets"
    const val TICKET_DETAIL = "ticketDetail/{id}"
    const val RAISE_TICKET = "raiseTicket"
    const val ASSIGN_WORKER = "assignWorker/{id}"

    const val DISCUSS = "discuss"
    const val TOPIC = "topic/{id}"
    const val CREATE_MEETING = "createMeeting"

    const val ALERTS = "alerts"
    const val CREATE_ALERT = "createAlert"

    const val PROFILE = "profile"

    fun ticketDetail(id: String) = "ticketDetail/$id"
    fun assignWorker(id: String) = "assignWorker/$id"
    fun topic(id: String) = "topic/$id"
}

/**
 * Bottom navigation destinations: Home, Issues, Community, Alerts, Profile.
 */
sealed class BottomNavItem(
    val route: String,
    val icon: ImageVector,
    val label: String
) {
    object Home : BottomNavItem(AppRoutes.HOME, Icons.Default.Home, "Home")
    object Issues : BottomNavItem(AppRoutes.TICKETS, Icons.Default.ConfirmationNumber, "Issues")
    object Household : BottomNavItem(AppRoutes.HOUSEHOLDS, Icons.Default.Groups, "Household")
    object Community : BottomNavItem(AppRoutes.DISCUSS, Icons.Default.Forum, "Community")
    object Alerts : BottomNavItem(AppRoutes.ALERTS, Icons.Default.Notifications, "Alerts")
    object Profile : BottomNavItem(AppRoutes.PROFILE, Icons.Default.Person, "Profile")

    companion object {
        val items = listOf(Home, Issues, Household, Community, Alerts, Profile)
    }
}

/**
 * Main App Navigation Host with editorial bottom bar:
 * Flat surface, 1dp top hairline.
 * Active item has bold label and 3dp x 28dp ink indicator above icon.
 */
@Composable
fun AppNavigation(
    navController: NavHostController = rememberNavController()
) {
    val context = LocalContext.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Restore existing session on app launch
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.example.communitycare.data.FirebaseManager.restoreCurrentSession { result ->
            if (result is com.example.communitycare.model.AppResult.Success) {
                val user = result.data
                val hasCommunity = !user.communityId.isNullOrBlank()
                if (hasCommunity) {
                    navController.navigate(AppRoutes.HOME) {
                        popUpTo(0) { inclusive = true }
                    }
                } else {
                    navController.navigate(AppRoutes.ONBOARDING) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
        }
    }

    // Show bottom bar only on the 6 core tabs
    val isBottomBarVisible = currentRoute in listOf(
        AppRoutes.HOME,
        AppRoutes.TICKETS,
        AppRoutes.HOUSEHOLDS,
        AppRoutes.DISCUSS,
        AppRoutes.ALERTS,
        AppRoutes.PROFILE
    )

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = isBottomBarVisible,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it })
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BottomNavItem.items.forEach { item ->
                            val isSelected = currentRoute == item.route
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clickable {
                                        if (currentRoute != item.route) {
                                            navController.navigate(item.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    }
                                    .semantics {
                                        contentDescription = "${item.label} tab button"
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                // 3dp x 28dp ink indicator above active icon
                                Box(
                                    modifier = Modifier
                                        .width(28.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                                        )
                                )

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = "${item.label} icon",
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        maxLines = 1,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = AppRoutes.LOGIN,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Authentication Destinations
            composable(AppRoutes.LOGIN) {
                LoginScreen(
                    onLoginSuccess = {
                        val user = CommunityCareRepository.currentUser
                        val hasCommunity = !user.communityId.isNullOrBlank()
                        if (hasCommunity) {
                            navController.navigate(AppRoutes.HOME) {
                                popUpTo(AppRoutes.LOGIN) { inclusive = true }
                            }
                        } else {
                            navController.navigate(AppRoutes.ONBOARDING) {
                                popUpTo(AppRoutes.LOGIN) { inclusive = true }
                            }
                        }
                    },
                    onNavigateToRegister = {
                        navController.navigate(AppRoutes.REGISTER)
                    },
                    onNavigateToOnboarding = {
                        navController.navigate(AppRoutes.ONBOARDING)
                    }
                )
            }

            composable(AppRoutes.REGISTER) {
                RegisterScreen(
                    onRegisterSuccess = {
                        val user = CommunityCareRepository.currentUser
                        val hasCommunity = !user.communityId.isNullOrBlank()
                        if (hasCommunity) {
                            navController.navigate(AppRoutes.HOME) {
                                popUpTo(AppRoutes.REGISTER) { inclusive = true }
                            }
                        } else {
                            navController.navigate(AppRoutes.ONBOARDING) {
                                popUpTo(AppRoutes.REGISTER) { inclusive = true }
                            }
                        }
                    },
                    onNavigateToLogin = {
                        navController.popBackStack()
                    }
                )
            }

            // Onboarding Destinations
            composable(AppRoutes.ONBOARDING) {
                WelcomeScreen(
                    onStartCommunity = { navController.navigate(AppRoutes.CREATE_COMMUNITY) },
                    onJoinCommunity = { navController.navigate(AppRoutes.JOIN_COMMUNITY) },
                    onJoinHousehold = { navController.navigate(AppRoutes.HOUSEHOLDS) },
                    onContinueToHome = {
                        navController.navigate(AppRoutes.HOME) {
                            popUpTo(AppRoutes.ONBOARDING) { inclusive = true }
                        }
                    },
                    onLogout = {
                        com.example.communitycare.data.FirebaseManager.signOut()
                        navController.navigate(AppRoutes.LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(AppRoutes.CREATE_COMMUNITY) {
                CreateCommunityScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onCommunityCreated = {
                        navController.navigate(AppRoutes.HOME) {
                            popUpTo(AppRoutes.ONBOARDING) { inclusive = true }
                        }
                    }
                )
            }

            composable(AppRoutes.JOIN_COMMUNITY) {
                JoinCommunityScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onCommunityJoined = {
                        navController.navigate(AppRoutes.HOME) {
                            popUpTo(AppRoutes.ONBOARDING) { inclusive = true }
                        }
                    }
                )
            }

            composable(AppRoutes.HOUSEHOLDS) {
                HouseholdScreen(repository = CommunityCareRepository)
            }

            // Core Bottom Bar Destinations
            composable(AppRoutes.HOME) {
                HomeScreen(
                    onNavigateToTickets = { status ->
                        navController.navigate(AppRoutes.TICKETS)
                    },
                    onNavigateToTicketDetail = { ticketId ->
                        launchTicketDetailActivity(context, ticketId)
                    },
                    onNavigateToRaiseTicket = { navController.navigate(AppRoutes.RAISE_TICKET) },
                    onNavigateToAlerts = { navController.navigate(AppRoutes.ALERTS) },
                    onNavigateToDiscuss = { navController.navigate(AppRoutes.DISCUSS) },
                    onNavigateToCreateAlert = { navController.navigate(AppRoutes.CREATE_ALERT) },
                    onNavigateToCreateMeeting = { navController.navigate(AppRoutes.CREATE_MEETING) },
                    onNavigateToAssignWorker = { ticketId ->
                        navController.navigate(AppRoutes.assignWorker(ticketId))
                    },
                    onNavigateToHousehold = {
                        navController.navigate(AppRoutes.HOUSEHOLDS) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onLogout = {
                        navController.navigate(AppRoutes.LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(AppRoutes.TICKETS) {
                TicketListScreen(
                    initialStatus = null,
                    onNavigateToDetail = { ticketId ->
                        launchTicketDetailActivity(context, ticketId)
                    },
                    onNavigateToRaiseTicket = { navController.navigate(AppRoutes.RAISE_TICKET) }
                )
            }

            composable(
                route = AppRoutes.TICKET_DETAIL,
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { backStackEntry ->
                val ticketId = backStackEntry.arguments?.getString("id") ?: ""
                TicketDetailScreen(
                    ticketId = ticketId,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToAssignWorker = { id ->
                        navController.navigate(AppRoutes.assignWorker(id))
                    }
                )
            }

            composable(AppRoutes.RAISE_TICKET) {
                RaiseTicketScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onTicketSubmitted = { newTicketId ->
                        navController.popBackStack()
                        launchTicketDetailActivity(context, newTicketId)
                    }
                )
            }

            composable(
                route = AppRoutes.ASSIGN_WORKER,
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { backStackEntry ->
                val ticketId = backStackEntry.arguments?.getString("id") ?: ""
                AssignWorkerScreen(
                    ticketId = ticketId,
                    onNavigateBack = { navController.popBackStack() },
                    onAssignedSuccess = {
                        navController.popBackStack()
                    }
                )
            }

            composable(AppRoutes.DISCUSS) {
                DiscussScreen(
                    onNavigateToTopic = { topicId ->
                        navController.navigate(AppRoutes.topic(topicId))
                    },
                    onNavigateToCreateMeeting = {
                        navController.navigate(AppRoutes.CREATE_MEETING)
                    }
                )
            }

            composable(
                route = AppRoutes.TOPIC,
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { backStackEntry ->
                val topicId = backStackEntry.arguments?.getString("id") ?: ""
                TopicDetailScreen(
                    topicId = topicId,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(AppRoutes.CREATE_MEETING) {
                CreateMeetingScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onMeetingCreated = { navController.popBackStack() }
                )
            }

            composable(AppRoutes.ALERTS) {
                AlertListScreen(
                    onNavigateToCreateAlert = { navController.navigate(AppRoutes.CREATE_ALERT) }
                )
            }

            composable(AppRoutes.CREATE_ALERT) {
                CreateAlertScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onAlertCreated = { navController.popBackStack() }
                )
            }

            composable(AppRoutes.PROFILE) {
                ProfileScreen(
                    onNavigateToOnboarding = {
                        navController.navigate(AppRoutes.ONBOARDING) {
                            popUpTo(AppRoutes.HOME) { inclusive = true }
                        }
                    },
                    onNavigateToJoinHousehold = {
                        navController.navigate(AppRoutes.HOUSEHOLDS) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onLogout = {
                        navController.navigate(AppRoutes.LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }
        }
    }
}

/**
 * Demonstrates Explicit Intent invocation to start a dedicated TicketDetailActivity.
 */
fun launchTicketDetailActivity(context: Context, ticketId: String) {
    val intent = Intent(context, TicketDetailActivity::class.java).apply {
        putExtra(TicketDetailActivity.EXTRA_TICKET_ID, ticketId)
    }
    context.startActivity(intent)
}
