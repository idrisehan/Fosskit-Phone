package com.fosskit.phone.telecom

import android.content.Intent
import android.os.Build
import android.os.OutcomeReceiver
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import com.fosskit.phone.CallActivity
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class FosskitInCallService : InCallService() {

    private lateinit var notificationManager: CallNotificationManager
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var availableEndpoints: List<CallEndpoint> = emptyList()
    private var currentMuted: Boolean = false
    private var currentRoute: AudioRoute = AudioRoute.EARPIECE
    private var bluetoothAvailable: Boolean = false

    override fun onCreate() {
        super.onCreate()
        notificationManager = CallNotificationManager(applicationContext)
    }

    fun updateCallNotification(state: ActiveCallUiState) {
        if (state.status == FosskitCallStatus.RINGING) {
            startRinging()
        } else {
            stopRinging()
        }
        if (::notificationManager.isInitialized) {
            notificationManager.showOrUpdate(state)
        }
    }

    fun cancelCallNotification() {
        stopRinging()
        if (::notificationManager.isInitialized) {
            notificationManager.cancel()
        }
    }

    private fun startRinging() {
        val audioManager = getSystemService(AudioManager::class.java) ?: return
        val ringerMode = audioManager.ringerMode
        if (ringerMode == AudioManager.RINGER_MODE_SILENT) return

        // Ringtone
        if (ringerMode == AudioManager.RINGER_MODE_NORMAL && ringtone?.isPlaying != true) {
            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ringtone = RingtoneManager.getRingtone(applicationContext, uri)?.apply {
                    audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    isLooping = true
                    play()
                }
            } catch (_: Exception) {}
        }

        // Vibration
        if (vibrator == null) {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            }
            vibrator = vib
            val pattern = longArrayOf(0, 800, 1000)
            vib?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    private fun stopRinging() {
        try {
            if (ringtone?.isPlaying == true) ringtone?.stop()
        } catch (_: Exception) {}
        ringtone = null

        try {
            vibrator?.cancel()
        } catch (_: Exception) {}
        vibrator = null
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.attachService(this)
        CallManager.onCallAdded(call)

        val intent = Intent(this, CallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.onCallRemoved(call)
        if (calls.isEmpty()) {
            CallManager.detachService()
        }
    }

    // Android 14+ (API 34+) Audio Endpoint Callbacks
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            this.availableEndpoints = availableEndpoints
            bluetoothAvailable = availableEndpoints.any { it.endpointType == CallEndpoint.TYPE_BLUETOOTH }
            CallManager.updateAudioState(currentMuted, currentRoute, bluetoothAvailable)
        }
    }

    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            currentRoute = when (callEndpoint.endpointType) {
                CallEndpoint.TYPE_SPEAKER -> AudioRoute.SPEAKER
                CallEndpoint.TYPE_BLUETOOTH -> AudioRoute.BLUETOOTH
                else -> AudioRoute.EARPIECE
            }
            CallManager.updateAudioState(currentMuted, currentRoute, bluetoothAvailable)
        }
    }

    override fun onMuteStateChanged(isMuted: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            currentMuted = isMuted
            CallManager.updateAudioState(currentMuted, currentRoute, bluetoothAvailable)
        }
    }

    // Android 10–13 (API 29–33) Legacy Audio Callback
    @Deprecated("Deprecated in API 34")
    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE && audioState != null) {
            currentMuted = audioState.isMuted
            bluetoothAvailable = (audioState.supportedRouteMask and CallAudioState.ROUTE_BLUETOOTH) != 0
            currentRoute = when (audioState.route) {
                CallAudioState.ROUTE_SPEAKER -> AudioRoute.SPEAKER
                CallAudioState.ROUTE_BLUETOOTH -> AudioRoute.BLUETOOTH
                else -> AudioRoute.EARPIECE
            }
            CallManager.updateAudioState(currentMuted, currentRoute, bluetoothAvailable)
        }
    }

    fun setAudioRoute(route: AudioRoute) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val targetType = when (route) {
                AudioRoute.SPEAKER -> CallEndpoint.TYPE_SPEAKER
                AudioRoute.BLUETOOTH -> CallEndpoint.TYPE_BLUETOOTH
                AudioRoute.EARPIECE -> CallEndpoint.TYPE_EARPIECE
            }
            val targetEndpoint = availableEndpoints.firstOrNull { it.endpointType == targetType }
                ?: availableEndpoints.firstOrNull {
                    route == AudioRoute.EARPIECE && it.endpointType == CallEndpoint.TYPE_WIRED_HEADSET
                }

            if (targetEndpoint != null) {
                requestCallEndpointChange(
                    targetEndpoint,
                    mainExecutor,
                    object : OutcomeReceiver<Void, CallEndpointException> {
                        override fun onResult(result: Void?) {}
                        override fun onError(error: CallEndpointException) {}
                    }
                )
            }
        } else {
            @Suppress("DEPRECATION")
            val legacyRoute = when (route) {
                AudioRoute.SPEAKER -> CallAudioState.ROUTE_SPEAKER
                AudioRoute.BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
                AudioRoute.EARPIECE -> CallAudioState.ROUTE_WIRED_OR_EARPIECE
            }
            setAudioRoute(legacyRoute)
        }
    }
}