package com.example.tools

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

class ContactManager(private val context: Context) {

    private val kinshipAliases = mapOf(
        "father" to listOf("father", "dad", "papa", "baba", "abbu", "abba", "বাবা", "আব্বু", "আব্বা"),
        "mother" to listOf("mother", "mom", "mama", "ammu", "amma", "ma", "মা", "আম্মু", "আম্মা"),
        "brother" to listOf("brother", "bro", "bhai", "vai", "dada", "ভাই", "দাদা"),
        "sister" to listOf("sister", "sis", "apu", "apa", "didi", "আপু", "আপা", "দিদি", "বোন"),
        "wife" to listOf("wife", "bou", "স্ত্রী", "বউ"),
        "husband" to listOf("husband", "স্বামী"),
        "friend" to listOf("friend", "bondhu", "বন্ধু")
    )

    fun hasReadContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    fun findContacts(rawQuery: String, limit: Int = 8): List<ContactCandidate> {
        if (!hasReadContactsPermission()) return emptyList()
        val query = rawQuery.trim().lowercase()
        val expandedTerms = buildList {
            if (query.isNotEmpty()) add(query)
            kinshipAliases.forEach { (key, synonyms) ->
                if (query == key || synonyms.any { it.lowercase() == query || query.contains(it.lowercase()) }) {
                    addAll(synonyms)
                }
            }
        }.distinct()

        val results = mutableListOf<ContactCandidate>()
        val seenNumbers = mutableSetOf<String>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE
        )

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)

                while (cursor.moveToNext() && results.size < limit * 2) {
                    val id = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx)?.trim() ?: continue
                    val number = cursor.getString(numIdx)?.trim() ?: continue
                    val normalizedNum = number.replace(Regex("[^+0-9]"), "")
                    if (normalizedNum.isEmpty() || !seenNumbers.add(normalizedNum)) continue

                    val matches = expandedTerms.isEmpty() || expandedTerms.any { term ->
                        name.lowercase().contains(term) || normalizedNum.contains(term)
                    }
                    if (matches) {
                        val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                            context.resources,
                            cursor.getInt(typeIdx),
                            "Mobile"
                        ).toString()
                        results.add(
                            ContactCandidate(
                                id = id,
                                name = name,
                                phoneNumber = number,
                                label = typeLabel
                            )
                        )
                    }
                }
            }
        }
        return results.take(limit)
    }

    fun normalizePhoneDigits(phone: String): String =
        phone.replace(Regex("[^+0-9]"), "").removePrefix("+")
}
