package com.fosskit.phone.ui.screens

import android.content.ContentValues
import android.provider.BlockedNumberContract
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

data class BlockedEntry(val id: Long, val number: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedNumbersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var blockedList by remember { mutableStateOf<List<BlockedEntry>>(emptyList()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newNumber by remember { mutableStateOf("") }

    fun loadBlockedNumbers() {
        try {
            val result = mutableListOf<BlockedEntry>()
            context.contentResolver.query(
                BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                arrayOf(
                    BlockedNumberContract.BlockedNumbers.COLUMN_ID,
                    BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(BlockedNumberContract.BlockedNumbers.COLUMN_ID)
                val numIdx = cursor.getColumnIndexOrThrow(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER)
                while (cursor.moveToNext()) {
                    val number = cursor.getString(numIdx) ?: continue
                    result.add(BlockedEntry(cursor.getLong(idIdx), number))
                }
            }
            blockedList = result
        } catch (e: SecurityException) {
            Toast.makeText(
                context,
                "Set Fosskit Phone as default dialer to manage blocked numbers",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(Unit) { loadBlockedNumbers() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Blocked numbers", style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Block a number")
            }
        }
    ) { innerPadding ->
        if (blockedList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No blocked numbers",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                items(blockedList, key = { it.id }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = entry.number, style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = {
                            try {
                                BlockedNumberContract.unblock(context, entry.number)
                                loadBlockedNumbers()
                            } catch (_: SecurityException) {}
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Unblock",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Block number") },
            text = {
                OutlinedTextField(
                    value = newNumber,
                    onValueChange = { newNumber = it },
                    placeholder = { Text("Enter phone number") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = newNumber.trim()
                    if (trimmed.isNotEmpty()) {
                        try {
                            val values = ContentValues().apply {
                                put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, trimmed)
                            }
                            context.contentResolver.insert(
                                BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                                values
                            )
                            newNumber = ""
                            showAddDialog = false
                            loadBlockedNumbers()
                        } catch (_: SecurityException) {
                            Toast.makeText(context, "Default dialer permission required", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text("Block") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}