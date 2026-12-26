package com.fosskit.phone.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ContactItem(
    val id: Long,
    val name: String,
    val number: String,
    val normalizedNumber: String,
    val isStarred: Boolean,
    val t9Name: String
)

class ContactsRepository(private val context: Context) {

    suspend fun getContacts(): List<ContactItem> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext emptyList()
        }

        val contacts = mutableListOf<ContactItem>()
        val seenKeys = HashSet<String>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numberIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val starredIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: continue
                val rawNumber = cursor.getString(numberIdx)?.takeIf { it.isNotBlank() } ?: continue
                val normalized = rawNumber.filter { it.isDigit() || it == '+' }
                val isStarred = cursor.getInt(starredIdx) == 1

                val uniqueKey = "$id-$normalized"
                if (seenKeys.add(uniqueKey)) {
                    contacts.add(
                        ContactItem(
                            id = id,
                            name = name,
                            number = rawNumber,
                            normalizedNumber = normalized,
                            isStarred = isStarred,
                            t9Name = nameToT9(name)
                        )
                    )
                }
            }
        }
        contacts
    }

    private fun nameToT9(name: String): String {
        val sb = StringBuilder(name.length)
        for (ch in name.uppercase()) {
            val digit = when (ch) {
                'A', 'B', 'C' -> '2'
                'D', 'E', 'F' -> '3'
                'G', 'H', 'I' -> '4'
                'J', 'K', 'L' -> '5'
                'M', 'N', 'O' -> '6'
                'P', 'Q', 'R', 'S' -> '7'
                'T', 'U', 'V' -> '8'
                'W', 'X', 'Y', 'Z' -> '9'
                in '0'..'9' -> ch
                else -> continue
            }
            sb.append(digit)
        }
        return sb.toString()
    }
}