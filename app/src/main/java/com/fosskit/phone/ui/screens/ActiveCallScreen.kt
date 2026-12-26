package com.fosskit.phone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fosskit.phone.telecom.ActiveCallUiState
import com.fosskit.phone.telecom.FosskitCallStatus
import com.fosskit.phone.ui.theme.CallAcceptGreen
import com.fosskit.phone.ui.theme.CallEndRed
import com.fosskit.phone.ui.theme.PureWhite
import kotlinx.coroutines.delay
import com.fosskit.phone.telecom.AudioRoute
import com.fosskit.phone.telecom.SecondaryCallInfo

@Composable
fun ActiveCallScreen(
    state: ActiveCallUiState,
    onAnswer: () -> Unit,
    onEndOrReject: () -> Unit,
    onAnswerSecondary: () -> Unit,
    onRejectSecondary: () -> Unit,
    onSwapCalls: () -> Unit,
    onMergeCalls: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onSelectAudioRoute: (AudioRoute) -> Unit,
    onToggleHold: () -> Unit,
    onDtmfDigit: (Char) -> Unit
) {
    var showKeypad by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.status, state.connectTimeMillis) {
        if (state.status == FosskitCallStatus.ACTIVE) {
            val baseTime = if (state.connectTimeMillis > 0L) state.connectTimeMillis else System.currentTimeMillis()
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - baseTime) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        }
    }

    val displayTitle = state.callerName ?: state.callerNumber
    val initial = displayTitle.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
    val statusText = when (state.status) {
        FosskitCallStatus.RINGING -> "Incoming call"
        FosskitCallStatus.DIALING -> "Dialing..."
        FosskitCallStatus.CONNECTING -> "Connecting..."
        FosskitCallStatus.HOLDING -> "On hold"
        FosskitCallStatus.DISCONNECTED -> "Call ended"
        FosskitCallStatus.ACTIVE -> "%02d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Caller Info + Call Waiting / On-Hold Banner
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                state.secondaryCall?.let { secondary ->
                    SecondaryCallBanner(
                        secondary = secondary,
                        canMerge = state.canMerge,
                        onAnswer = onAnswerSecondary,
                        onReject = onRejectSecondary,
                        onSwap = onSwapCalls,
                        onMerge = onMergeCalls
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initial,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.callerName != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = state.callerNumber,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Middle: Inline DTMF Keypad (when toggled)
            if (showKeypad && state.status != FosskitCallStatus.RINGING) {
                InCallDtmfPad(onDigit = onDtmfDigit)
            }

            // Bottom Controls
            if (state.status == FosskitCallStatus.RINGING) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    // Decline
                    FloatingActionButton(
                        onClick = onEndOrReject,
                        shape = CircleShape,
                        containerColor = CallEndRed,
                        contentColor = PureWhite,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Icon(Icons.Rounded.CallEnd, contentDescription = "Decline", modifier = Modifier.size(32.dp))
                    }
                    // Answer
                    FloatingActionButton(
                        onClick = onAnswer,
                        shape = CircleShape,
                        containerColor = CallAcceptGreen,
                        contentColor = PureWhite,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = "Answer", modifier = Modifier.size(32.dp))
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CallActionToggle(
                            icon = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = "Mute",
                            isActive = state.isMuted,
                            onClick = onToggleMute
                        )
                        CallActionToggle(
                            icon = Icons.Rounded.Dialpad,
                            label = "Keypad",
                            isActive = showKeypad,
                            onClick = { showKeypad = !showKeypad }
                        )
                        val audioIcon = when (state.audioRoute) {
                            AudioRoute.BLUETOOTH -> Icons.Rounded.BluetoothAudio
                            AudioRoute.SPEAKER -> Icons.AutoMirrored.Rounded.VolumeUp
                            AudioRoute.EARPIECE -> Icons.AutoMirrored.Rounded.VolumeUp
                        }
                        val audioLabel = when {
                            state.audioRoute == AudioRoute.BLUETOOTH -> "Bluetooth"
                            state.isBluetoothAvailable -> "Audio"
                            else -> "Speaker"
                        }
                        CallActionToggle(
                            icon = audioIcon,
                            label = audioLabel,
                            isActive = state.audioRoute != AudioRoute.EARPIECE,
                            onClick = {
                                if (state.isBluetoothAvailable) {
                                    showAudioDialog = true
                                } else {
                                    onToggleSpeaker()
                                }
                            }
                        )
                        CallActionToggle(
                            icon = Icons.Rounded.Pause,
                            label = "Hold",
                            isActive = state.isOnHold,
                            onClick = onToggleHold
                        )
                    }

                    Spacer(modifier = Modifier.height(36.dp))

                    FloatingActionButton(
                        onClick = onEndOrReject,
                        shape = CircleShape,
                        containerColor = CallEndRed,
                        contentColor = PureWhite,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Icon(Icons.Rounded.CallEnd, contentDescription = "End Call", modifier = Modifier.size(32.dp))
                    }
                }
            }
        }
    }

    if (showAudioDialog) {
        AlertDialog(
            onDismissRequest = { showAudioDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Audio output") },
            text = {
                Column {
                    listOf(
                        AudioRoute.BLUETOOTH to "Bluetooth",
                        AudioRoute.SPEAKER to "Speaker",
                        AudioRoute.EARPIECE to "Phone earpiece"
                    ).forEach { (route, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectAudioRoute(route)
                                    showAudioDialog = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.audioRoute == route,
                                onClick = {
                                    onSelectAudioRoute(route)
                                    showAudioDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun CallActionToggle(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(
                    if (isActive) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SecondaryCallBanner(
    secondary: SecondaryCallInfo,
    canMerge: Boolean,
    onAnswer: () -> Unit,
    onReject: () -> Unit,
    onSwap: () -> Unit,
    onMerge: () -> Unit
) {
    val title = secondary.callerName ?: secondary.callerNumber
    val isRinging = secondary.status == FosskitCallStatus.RINGING

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isRinging) "Incoming call waiting" else "On hold",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isRinging) CallAcceptGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!isRinging) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (canMerge) {
                            TextButton(onClick = onMerge) {
                                Text("Merge")
                            }
                        }
                        TextButton(onClick = onSwap) {
                            Text("Swap")
                        }
                    }
                }
            }

            if (isRinging) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onReject,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CallEndRed,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Decline")
                    }
                    Button(
                        onClick = onAnswer,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CallAcceptGreen,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Hold & Answer")
                    }
                }
            }
        }
    }
}

@Composable
private fun InCallDtmfPad(onDigit: (Char) -> Unit) {
    val rows = listOf(
        listOf('1', '2', '3'),
        listOf('4', '5', '6'),
        listOf('7', '8', '9'),
        listOf('*', '0', '#')
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { digit ->
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onDigit(digit) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = digit.toString(),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}