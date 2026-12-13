package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.model.ScannerMode
import com.example.data.remote.CloudSyncRepository
import com.example.ui.AccountSummary
import com.example.ui.ScannerViewModel
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutUser
import com.example.ui.components.PdfExportSheet
import com.example.ui.navigation.ConverterRoute
import com.example.ui.navigation.DetailRoute
import com.example.ui.navigation.EditorRoute
import com.example.ui.navigation.LegalRoute
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.QrStudioRoute
import com.example.ui.navigation.ScannerRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ConverterScreen
import com.example.ui.screens.DocumentDetailScreen
import com.example.ui.screens.DocumentEditorScreen
import com.example.ui.screens.LegalDocumentScreen
import com.example.ui.screens.LegalDocumentType
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.QrStudioScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ScanCraftTheme
import com.example.util.AppThemeMode
import com.example.util.SecurityVault
import com.example.util.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            var themeMode by remember {
                mutableStateOf(SecurityVault.getThemeMode(applicationContext))
            }
            val darkTheme = when (themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            ScanCraftTheme(darkTheme = darkTheme) {
                AppNavigation(
                    themeMode = themeMode,
                    onThemeModeChanged = { newMode ->
                        SecurityVault.setThemeMode(applicationContext, newMode)
                        themeMode = newMode
                    }
                )
            }
        }
    }
}

@Composable
fun AppNavigation(
    themeMode: AppThemeMode,
    onThemeModeChanged: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val cloudSyncRepository = remember(appContext) {
        val databaseId = appContext.getString(R.string.firestore_database_id)
        val firestore = FirebaseFirestore.getInstance(databaseId)
        CloudSyncRepository(db = firestore, auth = Firebase.auth)
    }

    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var isGuest by remember { mutableStateOf(SecurityVault.isGuestMode(appContext)) }
    var isAppUnlocked by rememberSaveable { mutableStateOf(!SecurityVault.isAppLockEnabled(appContext)) }

    // If user signs in with Google, exit Guest Mode automatically
    LaunchedEffect(currentUser) {
        if (currentUser != null && isGuest) {
            SecurityVault.setGuestMode(appContext, false)
            isGuest = false
        }
    }

    if (currentUser == null && !isGuest) {
        AuthScreen(
            onUserSignedIn = { signedInUser ->
                SecurityVault.setGuestMode(appContext, false)
                isGuest = false
                cloudSyncRepository.ensureUserProfile(signedInUser)
            },
            onContinueAsGuest = {
                SecurityVault.setGuestMode(appContext, true)
                isGuest = true
            }
        )
    } else if (SecurityVault.isAppLockEnabled(appContext) && !isAppUnlocked) {
        AppLockScreen(
            onUnlocked = { isAppUnlocked = true }
        )
    } else {
        val signedInUser = currentUser
        val sessionKey = signedInUser?.uid ?: "guest_local_session"

        if (signedInUser != null) {
            LaunchedEffect(signedInUser.uid) {
                cloudSyncRepository.ensureUserProfile(signedInUser)
            }
        }

        key(sessionKey) {
            val scope = rememberCoroutineScope()
            val accountSummary = remember(
                sessionKey,
                signedInUser?.displayName,
                signedInUser?.email,
                signedInUser?.photoUrl,
                isGuest
            ) {
                if (signedInUser != null) {
                    AccountSummary(
                        userId = signedInUser.uid,
                        displayName = signedInUser.displayName?.takeIf { it.isNotBlank() }
                            ?: signedInUser.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                            ?: "PDF Scaner User",
                        email = signedInUser.email,
                        photoUrl = signedInUser.photoUrl?.toString(),
                        isGuest = false
                    )
                } else {
                    AccountSummary(
                        userId = "guest_local",
                        displayName = "Guest Mode",
                        email = "On-device storage • Sign in for Cloud Sync",
                        photoUrl = null,
                        isGuest = true
                    )
                }
            }

            val scannerViewModel: ScannerViewModel = viewModel(
                key = sessionKey,
                factory = viewModelFactory {
                    initializer {
                        ScannerViewModel(
                            appContext = appContext,
                            cloudSyncRepository = if (accountSummary.isGuest) null else cloudSyncRepository,
                            accountSummary = accountSummary
                        )
                    }
                }
            )

            ScanCraftApp(
                viewModel = scannerViewModel,
                themeMode = themeMode,
                onThemeModeChanged = onThemeModeChanged,
                onSignOut = {
                    if (accountSummary.isGuest) {
                        SecurityVault.setGuestMode(appContext, false)
                        isGuest = false
                    } else {
                        scope.launch {
                            signOutUser(context)
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun ScanCraftApp(
    viewModel: ScannerViewModel,
    themeMode: AppThemeMode,
    onThemeModeChanged: (AppThemeMode) -> Unit,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val activePdfExport by viewModel.activePdfExport.collectAsStateWithLifecycle()

    val isLibrarySelected = currentDestination?.hasRoute(LibraryRoute::class) == true
    val isConverterSelected = currentDestination?.hasRoute(ConverterRoute::class) == true
    val isQrStudioSelected = currentDestination?.hasRoute(QrStudioRoute::class) == true
    val isSettingsSelected = currentDestination?.hasRoute(SettingsRoute::class) == true
    val showBottomNav = isLibrarySelected || isConverterSelected || isQrStudioSelected || isSettingsSelected

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomNav) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp
                ) {
                    NavigationBarItem(
                        selected = isLibrarySelected,
                        onClick = {
                            if (!isLibrarySelected) {
                                navController.navigate(LibraryRoute) {
                                    popUpTo(LibraryRoute) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (isLibrarySelected) Icons.Rounded.FolderCopy else Icons.Outlined.FolderCopy,
                                contentDescription = stringResource(R.string.nav_library)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_library)) },
                        modifier = Modifier.testTag("nav_library_tab")
                    )

                    NavigationBarItem(
                        selected = false,
                        onClick = {
                            navController.navigate(ScannerRoute(initialMode = ScannerMode.DOCUMENT.name))
                        },
                        icon = {
                            FloatingActionButton(
                                onClick = {
                                    navController.navigate(ScannerRoute(initialMode = ScannerMode.DOCUMENT.name))
                                },
                                shape = CircleShape,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("nav_scan_fab")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DocumentScanner,
                                    contentDescription = stringResource(R.string.nav_scan),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        },
                        label = { Text(stringResource(R.string.nav_scan)) }
                    )

                    NavigationBarItem(
                        selected = isConverterSelected,
                        onClick = {
                            if (!isConverterSelected) {
                                navController.navigate(ConverterRoute) {
                                    popUpTo(LibraryRoute) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (isConverterSelected) Icons.Rounded.SwapHoriz else Icons.Outlined.SwapHoriz,
                                contentDescription = stringResource(R.string.nav_convert)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_convert)) },
                        modifier = Modifier.testTag("nav_convert_tab")
                    )

                    NavigationBarItem(
                        selected = isQrStudioSelected,
                        onClick = {
                            if (!isQrStudioSelected) {
                                navController.navigate(QrStudioRoute) {
                                    popUpTo(LibraryRoute) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (isQrStudioSelected) Icons.Rounded.QrCode2 else Icons.Outlined.QrCode2,
                                contentDescription = stringResource(R.string.nav_tools)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_tools)) },
                        modifier = Modifier.testTag("nav_qr_studio_tab")
                    )

                    NavigationBarItem(
                        selected = isSettingsSelected,
                        onClick = {
                            if (!isSettingsSelected) {
                                navController.navigate(SettingsRoute) {
                                    popUpTo(LibraryRoute) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (isSettingsSelected) Icons.Rounded.Settings else Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.nav_settings)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_settings)) },
                        modifier = Modifier.testTag("nav_settings_tab")
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = LibraryRoute,
            modifier = Modifier.fillMaxSize()
        ) {
            composable<LibraryRoute> {
                LibraryScreen(
                    viewModel = viewModel,
                    contentPadding = innerPadding,
                    onLaunchScanner = { mode ->
                        navController.navigate(ScannerRoute(initialMode = mode.name))
                    },
                    onOpenEditor = {
                        navController.navigate(EditorRoute)
                    },
                    onOpenDetail = { scanId ->
                        navController.navigate(DetailRoute(scanId = scanId))
                    },
                    onOpenSettings = {
                        navController.navigate(SettingsRoute) {
                            popUpTo(LibraryRoute) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                    onSignOut = onSignOut
                )
            }

            composable<ScannerRoute> { entry ->
                val args = entry.toRoute<ScannerRoute>()
                val mode = runCatching { ScannerMode.valueOf(args.initialMode) }
                    .getOrDefault(ScannerMode.DOCUMENT)
                ScannerScreen(
                    viewModel = viewModel,
                    initialMode = mode,
                    appendToScanId = args.appendToScanId,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenEditor = {
                        navController.navigate(EditorRoute) {
                            launchSingleTop = true
                        }
                    },
                    onAppendedToExisting = { scanId ->
                        navController.popBackStack()
                        navController.navigate(DetailRoute(scanId = scanId)) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<EditorRoute> {
                DocumentEditorScreen(
                    viewModel = viewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onAddPageFromCamera = {
                        navController.navigate(ScannerRoute(initialMode = ScannerMode.DOCUMENT.name))
                    },
                    onSavedToDetail = { newId ->
                        navController.navigate(DetailRoute(scanId = newId)) {
                            popUpTo(LibraryRoute) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<DetailRoute> { entry ->
                val args = entry.toRoute<DetailRoute>()
                DocumentDetailScreen(
                    scanId = args.scanId,
                    viewModel = viewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onAddPageToScan = { scanId ->
                        navController.navigate(
                            ScannerRoute(
                                initialMode = ScannerMode.DOCUMENT.name,
                                appendToScanId = scanId
                            )
                        )
                    }
                )
            }

            composable<ConverterRoute> {
                ConverterScreen(
                    viewModel = viewModel,
                    contentPadding = innerPadding
                )
            }

            composable<QrStudioRoute> {
                QrStudioScreen(
                    viewModel = viewModel,
                    contentPadding = innerPadding,
                    onSignOut = onSignOut
                )
            }

            composable<SettingsRoute> {
                SettingsScreen(
                    viewModel = viewModel,
                    contentPadding = innerPadding,
                    themeMode = themeMode,
                    onThemeModeChanged = onThemeModeChanged,
                    onOpenPrivacyPolicy = {
                        navController.navigate(LegalRoute(LegalDocumentType.PRIVACY_POLICY.name))
                    },
                    onOpenTermsOfService = {
                        navController.navigate(LegalRoute(LegalDocumentType.TERMS_OF_SERVICE.name))
                    },
                    onSignOut = onSignOut
                )
            }

            composable<LegalRoute> { entry ->
                val args = entry.toRoute<LegalRoute>()
                val docType = runCatching { LegalDocumentType.valueOf(args.documentType) }
                    .getOrDefault(LegalDocumentType.PRIVACY_POLICY)
                LegalDocumentScreen(
                    initialDocument = docType,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }

    activePdfExport?.let { exportRequest ->
        PdfExportSheet(
            request = exportRequest,
            viewModel = viewModel,
            onDismiss = { viewModel.dismissPdfExport() }
        )
    }
}
