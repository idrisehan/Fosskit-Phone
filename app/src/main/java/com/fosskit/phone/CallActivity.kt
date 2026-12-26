package com.fosskit.phone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.fosskit.phone.telecom.CallManager
import com.fosskit.phone.telecom.FosskitCallStatus
import com.fosskit.phone.ui.screens.ActiveCallScreen
import com.fosskit.phone.ui.theme.FosskitPhoneTheme
import com.fosskit.phone.ui.theme.FosskitThemeMode
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import com.fosskit.phone.data.PreferencesManager
import android.Manifest
import android.content.pm.PackageManager
import android.os.PowerManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.fosskit.phone.data.AppSettings

class CallActivity : ComponentActivity() {

    private var proximityWakeLock: PowerManager.WakeLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK)
        )

        val powerManager = getSystemService(PowerManager::class.java)
        if (powerManager?.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK) == true) {
            proximityWakeLock = powerManager.newWakeLock(
                PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                "fosskit:proximity_call_lock"
            )
        }

        setContent {
            val callState by CallManager.callState.collectAsState()

            LaunchedEffect(callState?.status, callState?.isSpeakerOn) {
                val activeStatus = callState?.status in listOf(
                    FosskitCallStatus.DIALING,
                    FosskitCallStatus.CONNECTING,
                    FosskitCallStatus.ACTIVE
                )
                val shouldLock = activeStatus && callState?.isSpeakerOn == false
                updateProximityLock(shouldLock)
            }

            LaunchedEffect(callState?.status) {
                if (callState == null) {
                    updateProximityLock(false)
                    finish()
                } else if (callState?.status == FosskitCallStatus.DISCONNECTED) {
                    updateProximityLock(false)
                    delay(800)
                    finish()
                }
            }

            val prefs = remember { PreferencesManager(applicationContext) }
            val settings by prefs.settingsFlow.collectAsState(initial = AppSettings())

            FosskitPhoneTheme(
                themeMode = settings.themeMode,
                accentColor = settings.accentColor
            ) {
                callState?.let { state ->
                    ActiveCallScreen(
                        state = state,
                        onAnswer = { CallManager.answer() },
                        onEndOrReject = { CallManager.rejectOrEnd() },
                        onAnswerSecondary = { CallManager.answerSecondaryCall() },
                        onRejectSecondary = { CallManager.rejectSecondaryCall() },
                        onSwapCalls = { CallManager.swapCalls() },
                        onMergeCalls = { CallManager.mergeCalls() },
                        onToggleMute = { CallManager.toggleMute() },
                        onToggleSpeaker = { CallManager.toggleSpeaker() },
                        onSelectAudioRoute = { CallManager.selectAudioRoute(it) },
                        onToggleHold = { CallManager.toggleHold() },
                        onDtmfDigit = { CallManager.playDtmf(it) }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        CallManager.setCallActivityVisible(true)
    }

    override fun onPause() {
        super.onPause()
        CallManager.setCallActivityVisible(false)
    }

    override fun onDestroy() {
        CallManager.setCallActivityVisible(false)
        updateProximityLock(false)
        super.onDestroy()
    }

    private fun updateProximityLock(acquire: Boolean) {
        val lock = proximityWakeLock ?: return
        if (acquire && !lock.isHeld) {
            lock.acquire(60 * 60 * 1000L) // 1 hour safety timeout
        } else if (!acquire && lock.isHeld) {
            lock.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
        }
    }
}