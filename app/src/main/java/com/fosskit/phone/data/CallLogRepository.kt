package com.fosskit.phone.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.Bundle
import android.provider.BlockedNumberContract
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.widget.Toast

enum class CallType {
    INCOMING, OUTGOING, MISSED, REJECTED, BLOCKED, UNKNOWN
}

data class CallLogItem(
    val id: Long,
    val name: String?,
    val number: String,
    val type: CallType,
    val timestamp: Long,
    val durationSeconds: Long
)

data class SimAccount(
    val handle: PhoneAccountHandle,
    val label: String,
    val slotNumber: Int
)

class CallLogRepository(private val context: Context) {

    @SuppressLint("MissingPermission")
    suspend fun getRecentCalls(limit: Int = 200): List<CallLogItem> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext emptyList()
        }

        val calls = mutableListOf<CallLogItem>()
        val uri = CallLog.Calls.CONTENT_URI.buildUpon()
            .appendQueryParameter(CallLog.Calls.LIMIT_PARAM_KEY, limit.toString())
            .build()

        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION
        )

        context.contentResolver.query(
            uri,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
            val numberIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
            val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
            val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
            val durationIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)

            while (cursor.moveToNext()) {
                val rawType = cursor.getInt(typeIdx)
                val callType = when (rawType) {
                    CallLog.Calls.INCOMING_TYPE -> CallType.INCOMING
                    CallLog.Calls.OUTGOING_TYPE -> CallType.OUTGOING
                    CallLog.Calls.MISSED_TYPE -> CallType.MISSED
                    CallLog.Calls.REJECTED_TYPE -> CallType.REJECTED
                    CallLog.Calls.BLOCKED_TYPE -> CallType.BLOCKED
                    else -> CallType.UNKNOWN
                }

                calls.add(
                    CallLogItem(
                        id = cursor.getLong(idIdx),
                        name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() },
                        number = cursor.getString(numberIdx) ?: "Unknown",
                        type = callType,
                        timestamp = cursor.getLong(dateIdx),
                        durationSeconds = cursor.getLong(durationIdx)
                    )
                )
            }
        }
        calls
    }

    @SuppressLint("MissingPermission")
    fun getAvailableSims(): List<SimAccount> {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) return emptyList()

        val telecomManager = context.getSystemService(TelecomManager::class.java) ?: return emptyList()
        return telecomManager.callCapablePhoneAccounts.mapIndexed { index, handle ->
            val account = telecomManager.getPhoneAccount(handle)
            val label = account?.label?.toString()?.takeIf { it.isNotBlank() } ?: "SIM ${index + 1}"
            SimAccount(handle = handle, label = label, slotNumber = index + 1)
        }
    }

    @SuppressLint("MissingPermission")
    fun placeCall(number: String, simHandle: PhoneAccountHandle? = null) {
        if (number.isBlank()) return

        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCallPermission) {
            Toast.makeText(
                context,
                "Please grant Phone permission to place calls",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val telecomManager = context.getSystemService(TelecomManager::class.java) ?: return
        val uri = Uri.fromParts("tel", number.trim(), null)
        val extras = Bundle()

        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (simHandle != null) {
            extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, simHandle)
        } else if (hasPhoneState) {
            val account = telecomManager.getDefaultOutgoingPhoneAccount(PhoneAccount.SCHEME_TEL)
                ?: telecomManager.callCapablePhoneAccounts.firstOrNull()
            if (account != null) {
                extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
            }
        }

        telecomManager.placeCall(uri, extras)
    }

    suspend fun deleteCallLogs(ids: List<Long>): Boolean = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext false
        }
        try {
            val placeholders = ids.joinToString(",") { "?" }
            val args = ids.map { it.toString() }.toTypedArray()
            val deleted = context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls._ID} IN ($placeholders)",
                args
            )
            deleted > 0
        } catch (_: Exception) {
            false
        }
    }

    fun blockNumber(number: String): Boolean {
        if (number.isBlank()) return false
        return try {
            val values = ContentValues().apply {
                put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number.trim())
            }
            context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, values) != null
        } catch (_: SecurityException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun exportCallHistory(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
                != PackageManager.PERMISSION_GRANTED
            ) {
                error("Call Log permission required")
            }

            val jsonArray = JSONArray()
            val projection = arrayOf(
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.NUMBER,
                CallLog.Calls.TYPE,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION
            )

            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val numberIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durationIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)

                while (cursor.moveToNext()) {
                    val obj = JSONObject().apply {
                        put("name", cursor.getString(nameIdx) ?: "")
                        put("number", cursor.getString(numberIdx) ?: "")
                        put("type", cursor.getInt(typeIdx))
                        put("date", cursor.getLong(dateIdx))
                        put("duration", cursor.getLong(durationIdx))
                    }
                    jsonArray.put(obj)
                }
            }

            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(jsonArray.toString(2).toByteArray(Charsets.UTF_8))
            } ?: error("Could not open file for writing")

            jsonArray.length()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun importCallHistory(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG)
                != PackageManager.PERMISSION_GRANTED
            ) {
                error("Write Call Log permission required")
            }

            val rawJson = context.contentResolver.openInputStream(uri)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: error("Could not read selected file")

            val jsonArray = JSONArray(rawJson)

            // Collect existing (number, date) pairs to avoid duplicates
            val existingKeys = HashSet<String>()
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
                == PackageManager.PERMISSION_GRANTED
            ) {
                context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.DATE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val num = cursor.getString(0) ?: ""
                        val date = cursor.getLong(1)
                        existingKeys.add("$num-$date")
                    }
                }
            }

            var importedCount = 0
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val number = obj.optString("number", "")
                val date = obj.optLong("date", 0L)
                if (number.isBlank() || date <= 0L) continue

                val key = "$number-$date"
                if (existingKeys.add(key)) {
                    val values = ContentValues().apply {
                        put(CallLog.Calls.NUMBER, number)
                        put(CallLog.Calls.TYPE, obj.optInt("type", CallLog.Calls.INCOMING_TYPE))
                        put(CallLog.Calls.DATE, date)
                        put(CallLog.Calls.DURATION, obj.optLong("duration", 0L))
                        val cachedName = obj.optString("name", "")
                        if (cachedName.isNotBlank()) {
                            put(CallLog.Calls.CACHED_NAME, cachedName)
                        }
                    }
                    context.contentResolver.insert(CallLog.Calls.CONTENT_URI, values)
                    importedCount++
                }
            }
            importedCount
        }
    }
}