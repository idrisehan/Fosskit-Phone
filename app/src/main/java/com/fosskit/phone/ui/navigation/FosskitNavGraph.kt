package com.fosskit.phone.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fosskit.phone.ui.screens.RecentsScreen
import com.fosskit.phone.ui.components.DialpadSheet
import com.fosskit.phone.ui.screens.ContactsScreen
import com.fosskit.phone.ui.screens.SettingsScreen
import com.fosskit.phone.ui.theme.FosskitAccentColor
import com.fosskit.phone.ui.theme.FosskitThemeMode
import com.fosskit.phone.ui.screens.BlockedNumbersScreen
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.Preferences
import com.fosskit.phone.data.AppSettings
import com.fosskit.phone.data.CallLogRepository
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.SimCard
import com.fosskit.phone.data.SimAccount
import androidx.compose.foundation.background

sealed class FosskitTab(val route: String, val label: String, val icon: ImageVector) {
    data object Recents : FosskitTab("recents", "Recents", Icons.Rounded.History)
    data object Contacts : FosskitTab("contacts", "Contacts", Icons.Rounded.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FosskitNavGraph(
    settings: AppSettings,
    initialDialNumber: String? = null,
    onConsumeDialNumber: () -> Unit = {},
    onThemeSelected: (FosskitThemeMode) -> Unit,
    onAccentSelected: (FosskitAccentColor) -> Unit,
    onToggleSetting: (Preferences.Key<Boolean>, Boolean) -> Unit
) {
    val context = LocalContext.current
    val callRepo = remember { CallLogRepository(context) }
    val navController = rememberNavController()
    val tabs = listOf(FosskitTab.Recents, FosskitTab.Contacts)
    var selectedTabRoute by rememberSaveable { mutableStateOf(FosskitTab.Recents.route) }

    var showDialpad by remember { mutableStateOf(false) }
    var dialpadInitialInput by remember { mutableStateOf("") }
    var didAutoOpenDialpad by remember { mutableStateOf(false) }
    var pendingCallNumber by remember { mutableStateOf<String?>(null) }
    var simPickerNumber by remember { mutableStateOf<String?>(null) }
    var availableSims by remember { mutableStateOf<List<SimAccount>>(emptyList()) }

    LaunchedEffect(initialDialNumber) {
        if (!initialDialNumber.isNullOrBlank()) {
            dialpadInitialInput = initialDialNumber
            showDialpad = true
            onConsumeDialNumber()
        }
    }

    LaunchedEffect(settings.openDialpadOnStart) {
        if (settings.openDialpadOnStart && !didAutoOpenDialpad) {
            showDialpad = true
            didAutoOpenDialpad = true
        }
    }

    val initiateCall: (String) -> Unit = { number ->
        val sims = callRepo.getAvailableSims()
        if (sims.size > 1) {
            availableSims = sims
            simPickerNumber = number
        } else {
            callRepo.placeCall(number)
        }
    }

    val handlePlaceCall: (String) -> Unit = { number ->
        if (settings.confirmBeforeCall) {
            pendingCallNumber = number
        } else {
            initiateCall(number)
        }
    }

    NavHost(
        navController = navController,
        startDestination = "main_tabs",
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        composable("main_tabs") {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = { Text("Phone", style = MaterialTheme.typography.headlineMedium) },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground
                        ),
                        actions = {
                            IconButton(onClick = { navController.navigate("settings") }) {
                                Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                            }
                        }
                    )
                },
                floatingActionButton = {
                    FloatingActionButton(
                        onClick = { showDialpad = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(Icons.Rounded.Dialpad, contentDescription = "Open Dialpad")
                    }
                },
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.background,
                        tonalElevation = 0.dp
                    ) {
                        tabs.forEach { tab ->
                            val selected = selectedTabRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTabRoute = tab.route },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    when (selectedTabRoute) {
                        FosskitTab.Recents.route -> RecentsScreen(
                            groupCalls = settings.groupCalls,
                            onPlaceCall = handlePlaceCall
                        )
                        FosskitTab.Contacts.route -> ContactsScreen(
                            onPlaceCall = handlePlaceCall
                        )
                    }
                }
            }
        }
        composable("settings") {
            SettingsScreen(
                settings = settings,
                onThemeSelected = onThemeSelected,
                onAccentSelected = onAccentSelected,
                onToggleSetting = onToggleSetting,
                onOpenBlockedNumbers = { navController.navigate("blocked_numbers") },
                onBack = { navController.popBackStack() }
            )
        }
        composable("blocked_numbers") {
            BlockedNumbersScreen(onBack = { navController.popBackStack() })
        }
    }

    if (showDialpad) {
        DialpadSheet(
            initialInput = dialpadInitialInput,
            vibrateEnabled = settings.dialpadVibrate,
            beepEnabled = settings.dialpadBeep,
            onPlaceCall = handlePlaceCall,
            onDismiss = {
                showDialpad = false
                dialpadInitialInput = ""
            }
        )
    }

    pendingCallNumber?.let { number ->
        AlertDialog(
            onDismissRequest = { pendingCallNumber = null },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Place call?") },
            text = { Text("Call $number?") },
            confirmButton = {
                TextButton(onClick = {
                    pendingCallNumber = null
                    initiateCall(number)
                }) { Text("Call") }
            },
            dismissButton = {
                TextButton(onClick = { pendingCallNumber = null }) { Text("Cancel") }
            }
        )
    }

    simPickerNumber?.let { number ->
        AlertDialog(
            onDismissRequest = { simPickerNumber = null },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Choose SIM") },
            text = {
                Column {
                    availableSims.forEach { sim ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    simPickerNumber = null
                                    callRepo.placeCall(number, sim.handle)
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SimCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(sim.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "SIM ${sim.slotNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { simPickerNumber = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PlaceholderTab(name: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = "$name — Ready for Batch 2",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}