package com.fosskit.phone.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.delay
import android.net.Uri
import android.os.Environment
import android.provider.ContactsContract
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import java.io.File
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fosskit.phone.data.CallLogItem
import com.fosskit.phone.data.CallLogRepository
import com.fosskit.phone.data.CallType
import com.fosskit.phone.ui.theme.CallEndRed
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import com.fosskit.phone.data.ContactItem
import com.fosskit.phone.data.ContactsRepository

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecentsScreen(
    groupCalls: Boolean,
    onPlaceCall: (String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val isImeVisible = WindowInsets.isImeVisible

    LaunchedEffect(isImeVisible) {
        if (!isImeVisible) {
            focusManager.clearFocus()
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }

    val repository = remember { CallLogRepository(context) }
    val contactsRepo = remember { ContactsRepository(context) }
    var callLogs by remember { mutableStateOf<List<CallLogItem>>(emptyList()) }
    var favorites by remember { mutableStateOf<List<ContactItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var showMissedOnly by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasPermission = results[Manifest.permission.READ_CALL_LOG] == true
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    suspend fun loadUniqueFavorites(): List<ContactItem> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        return contactsRepo.getContacts()
            .filter { it.isStarred }
            .distinctBy { contact ->
                "${contact.name.trim().lowercase()}_${normalizeForGrouping(contact.number)}"
            }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            isLoading = true
            callLogs = repository.getRecentCalls()
            favorites = loadUniqueFavorites()
            isLoading = false
        }
    }

    DisposableEffect(lifecycleOwner, hasPermission) {
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && hasPermission) {
                scope.launch {
                    callLogs = repository.getRecentCalls()
                    favorites = loadUniqueFavorites()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (hasPermission) {
                    scope.launch { callLogs = repository.getRecentCalls() }
                }
            }
        }
        if (hasPermission) {
            context.contentResolver.registerContentObserver(
                CallLog.Calls.CONTENT_URI,
                true,
                contentObserver
            )
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            context.contentResolver.unregisterContentObserver(contentObserver)
        }
    }

    if (!hasPermission) {
        PermissionRequestView(
            onGrantClick = {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_CALL_LOG,
                        Manifest.permission.CALL_PHONE
                    )
                )
            }
        )
        return
    }

    val filteredCalls = remember(callLogs, showMissedOnly, searchQuery) {
        val base = if (showMissedOnly) callLogs.filter { it.type == CallType.MISSED } else callLogs
        if (searchQuery.isBlank()) {
            base
        } else {
            val q = searchQuery.trim().lowercase()
            base.filter { call ->
                (call.name?.lowercase()?.contains(q) == true) ||
                    call.number.lowercase().contains(q)
            }
        }
    }
    val groupedCalls = remember(filteredCalls, groupCalls) {
        if (groupCalls) {
            groupConsecutiveCalls(filteredCalls)
        } else {
            filteredCalls.map { call ->
                CallLogGroup(
                    id = call.id,
                    name = call.name,
                    number = call.number,
                    latestCall = call,
                    calls = listOf(call)
                )
            }
        }
    }
    var selectedGroup by remember { mutableStateOf<CallLogGroup?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search Recents Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search call logs") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )

        // Filter Chips Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !showMissedOnly,
                onClick = { showMissedOnly = false },
                label = { Text("All") }
            )
            FilterChip(
                selected = showMissedOnly,
                onClick = { showMissedOnly = true },
                label = { Text("Missed") }
            )
        }

        if (!isLoading) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 88.dp)
            ) {
                if (favorites.isNotEmpty() && searchQuery.isBlank()) {
                    item(key = "favorites_section") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Favorites",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(favorites, key = { "${it.id}_${it.number}" }) { fav ->
                                    val initial = fav.name.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(64.dp)
                                            .clip(MaterialTheme.shapes.medium)
                                            .clickable { onPlaceCall(fav.number) }
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceVariant),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = initial,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = fav.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }

                if (groupedCalls.isEmpty()) {
                    item(key = "empty_state") {
                        Box(
                            modifier = Modifier
                                .fillParentMaxWidth()
                                .padding(top = 80.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (showMissedOnly) "No missed calls" else "No recent calls",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(groupedCalls, key = { it.id }) { group ->
                        CallLogRow(
                            group = group,
                            onRowClick = { selectedGroup = group },
                            onCallClick = { onPlaceCall(group.number) }
                        )
                    }
                }
            }
        }
    }

    val clipboardManager = LocalClipboardManager.current
    var pendingDeleteGroup by remember { mutableStateOf<CallLogGroup?>(null) }

    val writeLogPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val toDelete = pendingDeleteGroup
        pendingDeleteGroup = null
        if (granted && toDelete != null) {
            scope.launch {
                if (repository.deleteCallLogs(toDelete.calls.map { it.id })) {
                    callLogs = repository.getRecentCalls()
                    Toast.makeText(context, "Deleted from call history", Toast.LENGTH_SHORT).show()
                }
            }
        } else if (!granted) {
            Toast.makeText(context, "Write Call Log permission required to delete", Toast.LENGTH_SHORT).show()
        }
    }

    selectedGroup?.let { group ->
        CallHistorySheet(
            group = group,
            onCallClick = {
                selectedGroup = null
                onPlaceCall(group.number)
            },
            onAddContactClick = {
                selectedGroup = null
                val addIntent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
                    type = ContactsContract.RawContacts.CONTENT_TYPE
                    putExtra(ContactsContract.Intents.Insert.PHONE, group.number)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                runCatching { context.startActivity(addIntent) }
            },
            onCopyClick = {
                clipboardManager.setText(AnnotatedString(group.number))
                Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
            },
            onSmsClick = {
                selectedGroup = null
                val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(group.number)}")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                runCatching { context.startActivity(smsIntent) }
            },
            onBlockClick = {
                val blocked = repository.blockNumber(group.number)
                Toast.makeText(
                    context,
                    if (blocked) "Blocked ${group.number}" else "Could not block number",
                    Toast.LENGTH_SHORT
                ).show()
                selectedGroup = null
            },
            onDeleteClick = {
                selectedGroup = null
                val hasWrite = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_CALL_LOG
                ) == PackageManager.PERMISSION_GRANTED
                if (hasWrite) {
                    scope.launch {
                        if (repository.deleteCallLogs(group.calls.map { it.id })) {
                            callLogs = repository.getRecentCalls()
                            Toast.makeText(context, "Deleted from call history", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    pendingDeleteGroup = group
                    writeLogPermissionLauncher.launch(Manifest.permission.WRITE_CALL_LOG)
                }
            },
            onDismiss = { selectedGroup = null }
        )
    }
}

private data class CallLogGroup(
    val id: Long,
    val name: String?,
    val number: String,
    val latestCall: CallLogItem,
    val calls: List<CallLogItem>
)

private fun normalizeForGrouping(number: String): String {
    val digits = number.filter { it.isDigit() }
    return if (digits.length >= 10) digits.takeLast(10) else digits.ifEmpty { number.trim() }
}

private fun groupConsecutiveCalls(calls: List<CallLogItem>): List<CallLogGroup> {
    if (calls.isEmpty()) return emptyList()

    val groups = mutableListOf<CallLogGroup>()
    var currentBucket = mutableListOf(calls.first())
    var currentKey = normalizeForGrouping(calls.first().number)

    fun flushBucket() {
        val latest = currentBucket.first()
        val bestName = currentBucket.firstNotNullOfOrNull { it.name }
        groups.add(
            CallLogGroup(
                id = latest.id,
                name = bestName,
                number = latest.number,
                latestCall = latest,
                calls = currentBucket.toList()
            )
        )
    }

    for (i in 1 until calls.size) {
        val call = calls[i]
        val key = normalizeForGrouping(call.number)
        if (key == currentKey) {
            currentBucket.add(call)
        } else {
            flushBucket()
            currentBucket = mutableListOf(call)
            currentKey = key
        }
    }
    flushBucket()
    return groups
}

@Composable
private fun CallLogRow(
    group: CallLogGroup,
    onRowClick: () -> Unit,
    onCallClick: () -> Unit
) {
    val latest = group.latestCall
    val baseTitle = group.name ?: group.number
    val displayTitle = if (group.calls.size > 1) "$baseTitle (${group.calls.size})" else baseTitle
    val initial = baseTitle.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
    val isMissed = latest.type == CallType.MISSED

    val timeText = remember(latest.timestamp) {
        DateUtils.getRelativeTimeSpanString(
            latest.timestamp,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE
        ).toString()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Monochrome Avatar Circle
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (group.name == null) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        // Caller Name / Number & Call Metadata
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                color = if (isMissed) CallEndRed else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                val (icon, tint) = callTypeIconAndTint(latest.type)
                Icon(
                    imageVector = icon,
                    contentDescription = latest.type.name,
                    tint = tint,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "$timeText • ${formatDuration(latest.durationSeconds)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Quick Call Action
        IconButton(onClick = onCallClick) {
            Icon(
                imageVector = Icons.Rounded.Call,
                contentDescription = "Call $baseTitle",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallHistorySheet(
    group: CallLogGroup,
    onCallClick: () -> Unit,
    onAddContactClick: () -> Unit,
    onCopyClick: () -> Unit,
    onSmsClick: () -> Unit,
    onBlockClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.name ?: group.number,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (group.name != null) {
                        Text(
                            text = group.number,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onCallClick) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Call",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Quick Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                if (group.name == null) {
                    HistoryQuickAction(
                        icon = Icons.Rounded.PersonAdd,
                        label = "Add",
                        onClick = onAddContactClick
                    )
                }
                HistoryQuickAction(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Copy",
                    onClick = onCopyClick
                )
                HistoryQuickAction(
                    icon = Icons.AutoMirrored.Rounded.Message,
                    label = "SMS",
                    onClick = onSmsClick
                )
                HistoryQuickAction(
                    icon = Icons.Rounded.Block,
                    label = "Block",
                    onClick = onBlockClick
                )
                HistoryQuickAction(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete",
                    onClick = onDeleteClick
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(modifier = Modifier.height(8.dp))

            // Individual Calls in Group
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
            ) {
                items(group.calls, key = { it.id }) { call ->
                    val (icon, tint) = callTypeIconAndTint(call.type)
                    val label = when (call.type) {
                        CallType.INCOMING -> "Incoming"
                        CallType.OUTGOING -> "Outgoing"
                        CallType.MISSED -> "Missed"
                        CallType.REJECTED -> "Rejected"
                        CallType.BLOCKED -> "Blocked"
                        CallType.UNKNOWN -> "Call"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = tint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (call.type == CallType.MISSED) CallEndRed else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = dateFormat.format(Date(call.timestamp)),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatDuration(call.durationSeconds),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryQuickAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun callTypeIconAndTint(type: CallType) = when (type) {
    CallType.INCOMING -> Icons.Rounded.CallReceived to MaterialTheme.colorScheme.onSurfaceVariant
    CallType.OUTGOING -> Icons.Rounded.CallMade to MaterialTheme.colorScheme.onSurfaceVariant
    CallType.MISSED -> Icons.Rounded.CallMissed to CallEndRed
    CallType.REJECTED, CallType.BLOCKED -> Icons.Rounded.Block to CallEndRed
    CallType.UNKNOWN -> Icons.Rounded.Phone to MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun PermissionRequestView(onGrantClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.History,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Call Log Access Needed",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Grant permission to view your recent calls and place calls directly from Fosskit Phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onGrantClick) {
            Text("Grant Permission")
        }
    }
}

private fun formatDuration(seconds: Long): String {
    if (seconds <= 0L) return "0s"
    val mins = seconds / 60
    val secs = seconds % 60
    return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
}