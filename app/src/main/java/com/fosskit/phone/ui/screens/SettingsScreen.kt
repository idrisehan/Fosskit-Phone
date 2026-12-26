package com.fosskit.phone.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.Preferences
import com.fosskit.phone.data.AppSettings
import com.fosskit.phone.data.CallLogRepository
import com.fosskit.phone.data.PreferencesManager
import com.fosskit.phone.ui.theme.FosskitAccentColor
import com.fosskit.phone.ui.theme.FosskitThemeMode
import kotlinx.coroutines.launch

private enum class SettingsPage(val title: String) {
    MAIN("Settings"),
    APPEARANCE("Appearance"),
    CALLS("Calls"),
    DIALPAD("Dialpad"),
    BACKUP("Backup & Restore")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onThemeSelected: (FosskitThemeMode) -> Unit,
    onAccentSelected: (FosskitAccentColor) -> Unit,
    onToggleSetting: (Preferences.Key<Boolean>, Boolean) -> Unit,
    onOpenBlockedNumbers: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val callLogRepo = remember { CallLogRepository(context) }
    var currentPage by remember { mutableStateOf(SettingsPage.MAIN) }

    BackHandler(enabled = currentPage != SettingsPage.MAIN) {
        currentPage = SettingsPage.MAIN
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                callLogRepo.exportCallHistory(uri)
                    .onSuccess { count ->
                        Toast.makeText(context, "Exported $count calls", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, "Export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                callLogRepo.importCallHistory(uri)
                    .onSuccess { count ->
                        Toast.makeText(context, "Imported $count calls", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, "Import failed: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    val writeCallLogPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            importLauncher.launch(arrayOf("application/json", "*/*"))
        } else {
            Toast.makeText(context, "Write Call Log permission required to import", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(currentPage.title, style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (currentPage == SettingsPage.MAIN) onBack()
                        else currentPage = SettingsPage.MAIN
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            when (currentPage) {
                SettingsPage.MAIN -> {
                    item {
                        SettingsCategoryRow(
                            icon = Icons.Rounded.Palette,
                            title = "Appearance",
                            subtitle = "${settings.themeMode.name} • ${settings.accentColor.label}",
                            onClick = { currentPage = SettingsPage.APPEARANCE }
                        )
                        SettingsCategoryRow(
                            icon = Icons.Rounded.Call,
                            title = "Calls",
                            subtitle = "Blocked numbers, grouping, confirmation",
                            onClick = { currentPage = SettingsPage.CALLS }
                        )
                        SettingsCategoryRow(
                            icon = Icons.Rounded.Dialpad,
                            title = "Dialpad",
                            subtitle = "Startup dialpad, vibrations, keypad tones",
                            onClick = { currentPage = SettingsPage.DIALPAD }
                        )
                        SettingsCategoryRow(
                            icon = Icons.Rounded.Backup,
                            title = "Backup & Restore",
                            subtitle = "Export or import call history (JSON)",
                            onClick = { currentPage = SettingsPage.BACKUP }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = MaterialTheme.colorScheme.outline
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text("Fosskit Phone v1.0.0", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Open-source • GPL-3.0 • 100% Offline",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                SettingsPage.APPEARANCE -> {
                    item {
                        SettingsSectionHeader("Theme")
                        ThemeOptionRow(
                            title = "Pure Black (OLED)",
                            selected = settings.themeMode == FosskitThemeMode.OLED,
                            onClick = { onThemeSelected(FosskitThemeMode.OLED) }
                        )
                        ThemeOptionRow(
                            title = "Dark",
                            selected = settings.themeMode == FosskitThemeMode.DARK,
                            onClick = { onThemeSelected(FosskitThemeMode.DARK) }
                        )
                        ThemeOptionRow(
                            title = "Light",
                            selected = settings.themeMode == FosskitThemeMode.LIGHT,
                            onClick = { onThemeSelected(FosskitThemeMode.LIGHT) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = MaterialTheme.colorScheme.outline
                        )
                        SettingsSectionHeader("Accent Color")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            FosskitAccentColor.entries.forEach { accent ->
                                val isSelected = settings.accentColor == accent
                                val swatchColor = if (accent == FosskitAccentColor.MONOCHROME) {
                                    MaterialTheme.colorScheme.onBackground
                                } else {
                                    Color(accent.colorHex)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .clickable { onAccentSelected(accent) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = accent.label,
                                            tint = if (accent == FosskitAccentColor.MONOCHROME) {
                                                MaterialTheme.colorScheme.background
                                            } else {
                                                Color.White
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsPage.CALLS -> {
                    item {
                        SettingsCategoryRow(
                            icon = Icons.Rounded.Block,
                            title = "Blocked numbers",
                            subtitle = "Manage system blocked callers",
                            onClick = onOpenBlockedNumbers
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outline
                        )
                        SettingsSwitchRow(
                            title = "Group subsequent calls",
                            subtitle = "Collapse consecutive calls from the same number",
                            checked = settings.groupCalls,
                            onCheckedChange = { onToggleSetting(PreferencesManager.GROUP_CALLS_KEY, it) }
                        )
                        SettingsSwitchRow(
                            title = "Confirm before calling",
                            subtitle = "Show a confirmation dialog before dialing",
                            checked = settings.confirmBeforeCall,
                            onCheckedChange = { onToggleSetting(PreferencesManager.CONFIRM_BEFORE_CALL_KEY, it) }
                        )
                    }
                }

                SettingsPage.DIALPAD -> {
                    item {
                        SettingsSwitchRow(
                            title = "Open dialpad on start",
                            subtitle = "Show the dialpad automatically when opening the app",
                            checked = settings.openDialpadOnStart,
                            onCheckedChange = { onToggleSetting(PreferencesManager.OPEN_DIALPAD_ON_START_KEY, it) }
                        )
                        SettingsSwitchRow(
                            title = "Dialpad vibrations",
                            subtitle = "Haptic feedback on button clicks",
                            checked = settings.dialpadVibrate,
                            onCheckedChange = { onToggleSetting(PreferencesManager.DIALPAD_VIBRATE_KEY, it) }
                        )
                        SettingsSwitchRow(
                            title = "Dialpad beeps",
                            subtitle = "Play DTMF keypad tones on button clicks",
                            checked = settings.dialpadBeep,
                            onCheckedChange = { onToggleSetting(PreferencesManager.DIALPAD_BEEP_KEY, it) }
                        )
                    }
                }

                SettingsPage.BACKUP -> {
                    item {
                        SettingsCategoryRow(
                            icon = Icons.Rounded.Upload,
                            title = "Export call history",
                            subtitle = "Save recent calls as a JSON backup",
                            onClick = { exportLauncher.launch("fosskit_call_history.json") }
                        )
                        SettingsCategoryRow(
                            icon = Icons.Rounded.Download,
                            title = "Import call history",
                            subtitle = "Restore calls from a JSON backup",
                            onClick = {
                                val hasWrite = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.WRITE_CALL_LOG
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasWrite) {
                                    importLauncher.launch(arrayOf("application/json", "*/*"))
                                } else {
                                    writeCallLogPermissionLauncher.launch(Manifest.permission.WRITE_CALL_LOG)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun ThemeOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}