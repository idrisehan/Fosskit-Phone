package com.fosskit.phone

import android.app.role.RoleManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import com.fosskit.phone.ui.navigation.FosskitNavGraph
import com.fosskit.phone.ui.theme.FosskitPhoneTheme
import com.fosskit.phone.ui.theme.FosskitThemeMode
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.fosskit.phone.data.PreferencesManager
import kotlinx.coroutines.launch
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.fosskit.phone.ui.screens.DefaultDialerScreen
import com.fosskit.phone.data.AppSettings
import android.content.Intent

class MainActivity : ComponentActivity() {

    private val isDefaultDialer = mutableStateOf(false)
    private val incomingDialNumber = mutableStateOf<String?>(null)

    private val roleRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        checkDefaultDialer()
    }

    private val callPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK)
        )

        checkDefaultDialer()
        handleDialIntent(intent)

        setContent {
            val prefs = remember { PreferencesManager(applicationContext) }
            val settings by prefs.settingsFlow.collectAsState(initial = AppSettings())
            val scope = rememberCoroutineScope()

            LaunchedEffect(settings.themeMode) {
                val barStyle = when (settings.themeMode) {
                    FosskitThemeMode.LIGHT -> SystemBarStyle.light(
                        android.graphics.Color.WHITE,
                        android.graphics.Color.WHITE
                    )
                    FosskitThemeMode.DARK -> SystemBarStyle.dark(android.graphics.Color.parseColor("#1E1E1E"))
                    FosskitThemeMode.OLED -> SystemBarStyle.dark(android.graphics.Color.BLACK)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            LaunchedEffect(isDefaultDialer.value) {
                if (isDefaultDialer.value) {
                    requestCoreCallPermissions()
                }
            }

            FosskitPhoneTheme(
                themeMode = settings.themeMode,
                accentColor = settings.accentColor
            ) {
                if (!isDefaultDialer.value) {
                    DefaultDialerScreen(
                        onSetDefaultClick = { requestDefaultDialerRole() }
                    )
                } else {
                    FosskitNavGraph(
                        settings = settings,
                        initialDialNumber = incomingDialNumber.value,
                        onConsumeDialNumber = { incomingDialNumber.value = null },
                        onThemeSelected = { newMode ->
                            scope.launch { prefs.setThemeMode(newMode) }
                        },
                        onAccentSelected = { newAccent ->
                            scope.launch { prefs.setAccentColor(newAccent) }
                        },
                        onToggleSetting = { key, value ->
                            scope.launch { prefs.setBoolean(key, value) }
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        checkDefaultDialer()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDialIntent(intent)
    }

    private fun handleDialIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "tel") {
            val number = data.schemeSpecificPart?.trim()
            if (!number.isNullOrBlank()) {
                incomingDialNumber.value = number
            }
        }
    }

    private fun checkDefaultDialer() {
        val roleManager = getSystemService(RoleManager::class.java)
        isDefaultDialer.value = roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
    }

    private fun requestDefaultDialerRole() {
        val roleManager = getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            roleRequestLauncher.launch(intent)
        }
    }

    private fun requestCoreCallPermissions() {
        val needed = arrayOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE
        ).filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            callPermissionLauncher.launch(needed.toTypedArray())
        }
    }
}