package com.fosskit.phone.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.VideoProfile
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class FosskitCallStatus {
    RINGING, DIALING, CONNECTING, ACTIVE, HOLDING, DISCONNECTED
}

enum class AudioRoute {
    EARPIECE, SPEAKER, BLUETOOTH
}

data class SecondaryCallInfo(
    val callerName: String?,
    val callerNumber: String,
    val status: FosskitCallStatus
)

data class ActiveCallUiState(
    val callerName: String?,
    val callerNumber: String,
    val status: FosskitCallStatus,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val audioRoute: AudioRoute = AudioRoute.EARPIECE,
    val isBluetoothAvailable: Boolean = false,
    val isOnHold: Boolean = false,
    val connectTimeMillis: Long = 0L,
    val secondaryCall: SecondaryCallInfo? = null,
    val canMerge: Boolean = false,
    val isConference: Boolean = false
)

object CallManager {

    private val activeCalls = mutableListOf<Call>()
    private var inCallService: FosskitInCallService? = null
    @Volatile
    var isCallActivityVisible: Boolean = false
        private set

    fun setCallActivityVisible(visible: Boolean) {
        isCallActivityVisible = visible
        val current = _callState.value ?: return
        if (visible && current.status == FosskitCallStatus.RINGING) {
            inCallService?.cancelCallNotification()
        } else {
            inCallService?.updateCallNotification(current)
        }
    }
    private val nameCache = mutableMapOf<String, String?>()

    private val _callState = MutableStateFlow<ActiveCallUiState?>(null)
    val callState: StateFlow<ActiveCallUiState?> = _callState.asStateFlow()

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            refreshCallState()
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            refreshCallState()
        }
    }

    fun attachService(service: FosskitInCallService) {
        inCallService = service
    }

    fun detachService() {
        inCallService = null
    }

    fun onCallAdded(call: Call) {
        if (!activeCalls.contains(call)) {
            activeCalls.add(call)
            call.registerCallback(callCallback)
        }
        refreshCallState()
    }

    fun onCallRemoved(call: Call) {
        call.unregisterCallback(callCallback)
        activeCalls.remove(call)
        if (activeCalls.isEmpty()) {
            nameCache.clear()
            _callState.value = null
            inCallService?.cancelCallNotification()
        } else {
            refreshCallState()
        }
    }

    private fun topLevelCalls(): List<Call> {
        return activeCalls.filter { it.parent == null }
    }

    private fun primaryCall(): Call? {
        val calls = topLevelCalls()
        return calls.firstOrNull { it.state == Call.STATE_ACTIVE }
            ?: calls.firstOrNull { it.state == Call.STATE_DIALING || it.state == Call.STATE_CONNECTING }
            ?: calls.firstOrNull { it.state == Call.STATE_RINGING }
            ?: calls.firstOrNull { it.state == Call.STATE_HOLDING }
            ?: calls.firstOrNull()
    }

    private fun secondaryCall(primary: Call?): Call? {
        val calls = topLevelCalls()
        return calls.firstOrNull { it != primary && it.state == Call.STATE_RINGING }
            ?: calls.firstOrNull { it != primary && it.state == Call.STATE_HOLDING }
            ?: calls.firstOrNull { it != primary }
    }

    fun updateAudioState(
        isMuted: Boolean,
        audioRoute: AudioRoute,
        isBluetoothAvailable: Boolean
    ) {
        _callState.update { current ->
            current?.copy(
                isMuted = isMuted,
                isSpeakerOn = audioRoute == AudioRoute.SPEAKER,
                audioRoute = audioRoute,
                isBluetoothAvailable = isBluetoothAvailable
            )
        }
    }

    fun answer() {
        primaryCall()?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun rejectOrEnd() {
        val call = primaryCall() ?: return
        if (call.state == Call.STATE_RINGING) {
            call.reject(false, null)
        } else {
            call.disconnect()
        }
    }

    fun answerSecondaryCall() {
        val primary = primaryCall()
        val secondary = secondaryCall(primary) ?: return
        if (primary != null && primary.state == Call.STATE_ACTIVE) {
            primary.hold()
        }
        secondary.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun rejectSecondaryCall() {
        val primary = primaryCall()
        val secondary = secondaryCall(primary) ?: return
        if (secondary.state == Call.STATE_RINGING) {
            secondary.reject(false, null)
        } else {
            secondary.disconnect()
        }
    }

    fun swapCalls() {
        val primary = primaryCall() ?: return
        val secondary = secondaryCall(primary) ?: return
        if (primary.state == Call.STATE_ACTIVE) {
            primary.hold()
        }
        if (secondary.state == Call.STATE_HOLDING) {
            secondary.unhold()
        }
    }

    fun mergeCalls() {
        val primary = primaryCall() ?: return
        val secondary = secondaryCall(primary)

        if (primary.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) {
            primary.mergeConference()
        } else if (secondary != null && primary.conferenceableCalls.contains(secondary)) {
            primary.conference(secondary)
        } else if (secondary != null) {
            primary.conference(secondary)
        }
    }

    fun toggleMute() {
        val service = inCallService ?: return
        val newMuted = !(_callState.value?.isMuted ?: false)
        service.setMuted(newMuted)
        _callState.update { it?.copy(isMuted = newMuted) }
    }

    fun toggleSpeaker() {
        val enableSpeaker = !(_callState.value?.isSpeakerOn ?: false)
        selectAudioRoute(if (enableSpeaker) AudioRoute.SPEAKER else AudioRoute.EARPIECE)
    }

    fun selectAudioRoute(route: AudioRoute) {
        val service = inCallService ?: return
        service.setAudioRoute(route)
        _callState.update {
            it?.copy(
                audioRoute = route,
                isSpeakerOn = route == AudioRoute.SPEAKER
            )
        }
    }

    fun toggleHold() {
        val call = primaryCall() ?: return
        if (call.state == Call.STATE_HOLDING) {
            call.unhold()
        } else if (call.state == Call.STATE_ACTIVE) {
            call.hold()
        }
    }

    fun playDtmf(digit: Char) {
        primaryCall()?.let { call ->
            call.playDtmfTone(digit)
            call.stopDtmfTone()
        }
    }

    private fun mapCallStatus(state: Int): FosskitCallStatus = when (state) {
        Call.STATE_RINGING -> FosskitCallStatus.RINGING
        Call.STATE_DIALING -> FosskitCallStatus.DIALING
        Call.STATE_CONNECTING -> FosskitCallStatus.CONNECTING
        Call.STATE_ACTIVE -> FosskitCallStatus.ACTIVE
        Call.STATE_HOLDING -> FosskitCallStatus.HOLDING
        else -> FosskitCallStatus.DISCONNECTED
    }

    private fun refreshCallState() {
        val primary = primaryCall() ?: return
        val secondary = secondaryCall(primary)

        val status = mapCallStatus(primary.state)
        val isConference = primary.details?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true
        val rawNumber = primary.details?.handle?.schemeSpecificPart ?: "Unknown"
        val number = if (isConference) {
            val count = primary.children.size
            if (count > 0) "$count callers" else "Multiple callers"
        } else {
            rawNumber
        }
        val name = if (isConference) {
            "Conference call"
        } else {
            primary.details?.callerDisplayName?.takeIf { it.isNotBlank() }
                ?: resolveContactName(rawNumber)
        }
        val connectTime = primary.details?.connectTimeMillis ?: 0L

        val canMerge = secondary != null &&
            secondary.state != Call.STATE_RINGING &&
            (primary.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true ||
                primary.conferenceableCalls.contains(secondary))

        val secondaryInfo = secondary?.let { sec ->
            val secNumber = sec.details?.handle?.schemeSpecificPart ?: "Unknown"
            val secName = sec.details?.callerDisplayName?.takeIf { it.isNotBlank() }
                ?: resolveContactName(secNumber)
            SecondaryCallInfo(
                callerName = secName,
                callerNumber = secNumber,
                status = mapCallStatus(sec.state)
            )
        }

        val prev = _callState.value
        val newState = ActiveCallUiState(
            callerName = name,
            callerNumber = number,
            status = status,
            isMuted = prev?.isMuted ?: false,
            isSpeakerOn = prev?.isSpeakerOn ?: false,
            audioRoute = prev?.audioRoute ?: AudioRoute.EARPIECE,
            isBluetoothAvailable = prev?.isBluetoothAvailable ?: false,
            isOnHold = status == FosskitCallStatus.HOLDING,
            connectTimeMillis = connectTime,
            secondaryCall = secondaryInfo,
            canMerge = canMerge,
            isConference = isConference
        )
        _callState.value = newState
        inCallService?.updateCallNotification(newState)
    }

    private fun resolveContactName(number: String): String? {
        if (number.isBlank() || number == "Unknown") return null
        if (nameCache.containsKey(number)) return nameCache[number]

        val context = inCallService?.applicationContext ?: return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }

        var resolvedName: String? = null
        try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    resolvedName = cursor.getString(0)?.takeIf { it.isNotBlank() }
                }
            }
        } catch (_: Exception) {
            // Fall back to showing the phone number
        }

        nameCache[number] = resolvedName
        return resolvedName
    }
}