package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CardMembership
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CardMembership
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.repository.PrimeRepository
import com.example.data.repository.attemptAutoSignIn
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutoPayMandatesScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.MembershipPlansScreen
import com.example.ui.screens.MySubscriptionScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PaymentsAndInvoicesScreen
import com.example.ui.screens.ProfileAndSupportScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.GoldWash
import com.example.ui.theme.IvoryText
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrimeClubTheme
import com.example.ui.theme.PrimeGold
import com.example.ui.theme.WarmSilver
import com.example.ui.viewmodel.PrimeViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object PrimeRoutes {
    const val HOME = "home"
    const val PLANS = "plans"
    const val SUBSCRIPTION = "subscription"
    const val MANDATES = "mandates"
    const val PAYMENTS = "payments"
    const val PROFILE = "profile"
    const val NOTIFICATIONS = "notifications"
    const val ADMIN = "admin"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val primaryTabs = listOf(
    NavTab(PrimeRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    NavTab(PrimeRoutes.PLANS, "Plans", Icons.Filled.Diamond, Icons.Outlined.Diamond, "nav_plans"),
    NavTab(PrimeRoutes.SUBSCRIPTION, "Pass", Icons.Filled.CardMembership, Icons.Outlined.CardMembership, "nav_subscription"),
    NavTab(PrimeRoutes.MANDATES, "AutoPay", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_mandates"),
    NavTab(PrimeRoutes.PAYMENTS, "Ledger", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_payments"),
    NavTab(PrimeRoutes.PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PrimeClubTheme {
                PrimeClubAppRoot()
            }
        }
    }
}

@Composable
fun PrimeClubAppRoot() {
    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = {},
            scope = scope
        )
    }

    if (showSplash) {
        SplashScreen(onFinished = { showSplash = false })
    } else {
        val user = currentUser
        if (user == null) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        } else {
            key(user.uid) {
                PrimeAuthenticatedShell(
                    currentUserId = user.uid,
                    userEmail = user.email.orEmpty(),
                    isEmailVerified = user.isEmailVerified
                )
            }
        }
    }
}

@Composable
private fun PrimeAuthenticatedShell(
    currentUserId: String,
    userEmail: String,
    isEmailVerified: Boolean
) {
    val viewModel: PrimeViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                PrimeViewModel(
                    repository = PrimeRepository(db),
                    currentUserId = currentUserId,
                    userEmail = userEmail,
                    isEmailVerified = isEmailVerified
                )
            }
        }
    )

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val plansState by viewModel.plansState.collectAsStateWithLifecycle()
    val subscriptionsState by viewModel.subscriptionsState.collectAsStateWithLifecycle()
    val paymentOrdersState by viewModel.paymentOrdersState.collectAsStateWithLifecycle()
    val mandatesState by viewModel.mandatesState.collectAsStateWithLifecycle()
    val paymentsState by viewModel.paymentsState.collectAsStateWithLifecycle()
    val invoicesState by viewModel.invoicesState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()

    val adminUsersState by viewModel.adminUsersState.collectAsStateWithLifecycle()
    val adminSubsState by viewModel.adminSubscriptionsState.collectAsStateWithLifecycle()
    val adminPaymentOrdersState by viewModel.adminPaymentOrdersState.collectAsStateWithLifecycle()
    val adminPaymentsState by viewModel.adminPaymentsState.collectAsStateWithLifecycle()
    val adminMandatesState by viewModel.adminMandatesState.collectAsStateWithLifecycle()
    val adminGatewayConfigState by viewModel.adminGatewayConfigState.collectAsStateWithLifecycle()

    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val checkoutResult by viewModel.checkoutResult.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: PrimeRoutes.HOME

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        val fb = feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(fb.message)
        viewModel.clearFeedback()
    }

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val showChrome = currentRoute in primaryTabs.map { it.route }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            containerColor = ObsidianVoid,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ObsidianElevated,
                        contentColor = IvoryText,
                        actionColor = PrimeGold
                    )
                }
            },
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        contentColor = IvoryText
                    ) {
                        primaryTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ChampagneGold,
                                    selectedTextColor = ChampagneGold,
                                    indicatorColor = GoldWash,
                                    unselectedIconColor = WarmSilver,
                                    unselectedTextColor = WarmSilver
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        contentColor = IvoryText
                    ) {
                        primaryTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ChampagneGold,
                                    selectedTextColor = ChampagneGold,
                                    indicatorColor = GoldWash,
                                    unselectedIconColor = WarmSilver,
                                    unselectedTextColor = WarmSilver
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 820.dp)) {
                        NavHost(
                            navController = navController,
                            startDestination = PrimeRoutes.HOME
                        ) {
                            composable(PrimeRoutes.HOME) {
                                HomeDashboardScreen(
                                    profileState = profileState,
                                    subscriptionsState = subscriptionsState,
                                    mandatesState = mandatesState,
                                    paymentsState = paymentsState,
                                    notificationsState = notificationsState,
                                    settingsState = settingsState,
                                    isAdmin = viewModel.isAdmin,
                                    onNavigateToPlans = { navigateTab(PrimeRoutes.PLANS) },
                                    onNavigateToSubscription = { navigateTab(PrimeRoutes.SUBSCRIPTION) },
                                    onNavigateToMandates = { navigateTab(PrimeRoutes.MANDATES) },
                                    onNavigateToPayments = { navigateTab(PrimeRoutes.PAYMENTS) },
                                    onNavigateToNotifications = {
                                        navController.navigate(PrimeRoutes.NOTIFICATIONS)
                                    },
                                    onNavigateToAdmin = {
                                        navController.navigate(PrimeRoutes.ADMIN)
                                    }
                                )
                            }

                            composable(PrimeRoutes.PLANS) {
                                MembershipPlansScreen(
                                    plansState = plansState,
                                    subscriptionsState = subscriptionsState,
                                    settingsState = settingsState,
                                    isBusy = isBusy,
                                    isAdmin = viewModel.isAdmin,
                                    checkoutResult = checkoutResult,
                                    onCreateDynamicQrOrder = viewModel::createDynamicQrOrder,
                                    onVerifyOrSubmitQrOrder = viewModel::submitOrVerifyQrOrder,
                                    onStartAutoPayCheckout = viewModel::startUpiAutoPayCheckout,
                                    onDismissCheckoutResult = viewModel::clearCheckoutResult,
                                    onSeedPlansAsAdmin = viewModel::adminSeedPlans,
                                    onNavigateToMandates = { navigateTab(PrimeRoutes.MANDATES) }
                                )
                            }

                            composable(PrimeRoutes.SUBSCRIPTION) {
                                MySubscriptionScreen(
                                    subscriptionsState = subscriptionsState,
                                    mandatesState = mandatesState,
                                    isBusy = isBusy,
                                    onCancelSubscription = viewModel::cancelSubscription,
                                    onNavigateToPlans = { navigateTab(PrimeRoutes.PLANS) },
                                    onNavigateToMandates = { navigateTab(PrimeRoutes.MANDATES) }
                                )
                            }

                            composable(PrimeRoutes.MANDATES) {
                                AutoPayMandatesScreen(
                                    mandatesState = mandatesState,
                                    isBusy = isBusy,
                                    onUpdateMandateStatus = viewModel::updateMandateStatus,
                                    onNavigateToPlans = { navigateTab(PrimeRoutes.PLANS) }
                                )
                            }

                            composable(PrimeRoutes.PAYMENTS) {
                                PaymentsAndInvoicesScreen(
                                    paymentsState = paymentsState,
                                    paymentOrdersState = paymentOrdersState,
                                    invoicesState = invoicesState,
                                    isBusy = isBusy,
                                    onVerifyOrSubmitQrOrder = viewModel::submitOrVerifyQrOrder
                                )
                            }

                            composable(PrimeRoutes.PROFILE) {
                                ProfileAndSupportScreen(
                                    profileState = profileState,
                                    settingsState = settingsState,
                                    isBusy = isBusy,
                                    isAdmin = viewModel.isAdmin,
                                    onSaveProfile = viewModel::updateProfile,
                                    onSubmitInquiry = viewModel::submitInquiry,
                                    onNavigateToAdmin = { navController.navigate(PrimeRoutes.ADMIN) }
                                )
                            }

                            composable(PrimeRoutes.NOTIFICATIONS) {
                                BackHandler { navController.popBackStack() }
                                NotificationsScreen(
                                    notificationsState = notificationsState,
                                    onMarkRead = viewModel::markNotificationRead,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(PrimeRoutes.ADMIN) {
                                BackHandler { navController.popBackStack() }
                                AdminDashboardScreen(
                                    isAdmin = viewModel.isAdmin,
                                    usersState = adminUsersState,
                                    plansState = plansState,
                                    subscriptionsState = adminSubsState,
                                    paymentOrdersState = adminPaymentOrdersState,
                                    paymentsState = adminPaymentsState,
                                    mandatesState = adminMandatesState,
                                    settingsState = settingsState,
                                    gatewayConfigState = adminGatewayConfigState,
                                    isBusy = isBusy,
                                    onSeedPlans = viewModel::adminSeedPlans,
                                    onSavePlan = viewModel::adminSavePlan,
                                    onApproveSandboxQrOrder = viewModel::adminApproveSandboxQrOrder,
                                    onApproveSandboxSubscription = viewModel::adminApproveSandboxSubscription,
                                    onSavePaymentGatewaySettings = viewModel::adminSavePaymentGatewaySettings,
                                    onSendRenewalReminders = viewModel::adminSendRenewalReminders,
                                    onIssueRefund = viewModel::adminIssueRefund,
                                    onSaveSettings = viewModel::adminSaveSettings,
                                    onSendNotification = viewModel::adminSendNotification,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
