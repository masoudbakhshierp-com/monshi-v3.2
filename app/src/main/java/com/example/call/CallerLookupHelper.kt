package com.example.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.data.model.Customer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CallerIdentity(
    val rawPhone: String = "",
    val normalizedPhone: String = "",
    val matchedCustomer: CachedCustomerRecord? = null,
    val contactName: String? = null,
    val contactPhotoUri: String? = null,
    val hasContactsPermission: Boolean = false,
    val isLookupComplete: Boolean = false
) {
    val primaryDisplayName: String
        get() = matchedCustomer?.name?.takeIf { it.isNotBlank() }
            ?: contactName?.takeIf { it.isNotBlank() }
            ?: if (normalizedPhone.isNotBlank()) "مشتری جدید" else "تماس‌گیرنده ناشناس"

    val preferredOrderName: String
        get() = matchedCustomer?.name?.takeIf { it.isNotBlank() }
            ?: contactName?.takeIf { it.isNotBlank() }
            ?: ""
}

object CallerLookupHelper {

    suspend fun lookupCaller(
        context: Context,
        rawPhone: String,
        inMemoryCustomers: List<Customer> = emptyList()
    ): CallerIdentity = withContext(Dispatchers.IO) {
        val normalized = CustomerCallCache.normalizePhone(rawPhone)
        val hasContactsPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        val matchedCustomer = if (normalized.isNotBlank() || rawPhone.isNotBlank()) {
            CustomerCallCache.findCustomerByPhone(
                context = context,
                rawPhone = normalized.ifBlank { rawPhone },
                inMemoryCustomers = inMemoryCustomers
            )
        } else {
            null
        }

        val contactResult = if (hasContactsPerm && (normalized.isNotBlank() || rawPhone.isNotBlank())) {
            lookupDeviceContact(context, rawPhone, normalized)
        } else {
            null
        }

        CallerIdentity(
            rawPhone = rawPhone,
            normalizedPhone = normalized.ifBlank { rawPhone },
            matchedCustomer = matchedCustomer,
            contactName = contactResult?.first,
            contactPhotoUri = contactResult?.second,
            hasContactsPermission = hasContactsPerm,
            isLookupComplete = true
        )
    }

    fun isPhoneInDeviceContacts(context: Context, rawPhone: String): Boolean {
        val hasContactsPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContactsPerm || rawPhone.isBlank()) return false
        val normalized = CustomerCallCache.normalizePhone(rawPhone)
        return lookupDeviceContactRow(
            context = context,
            rawPhone = rawPhone,
            normalizedPhone = normalized,
            requireDisplayName = false
        ) != null
    }

    private fun lookupDeviceContact(
        context: Context,
        rawPhone: String,
        normalizedPhone: String
    ): Pair<String, String?>? {
        val match = lookupDeviceContactRow(
            context = context,
            rawPhone = rawPhone,
            normalizedPhone = normalizedPhone,
            requireDisplayName = true
        ) ?: return null
        val name = match.first?.takeIf { it.isNotBlank() } ?: return null
        return name to match.second
    }

    private fun buildPhoneLookupCandidates(rawPhone: String, normalizedPhone: String): List<String> {
        return buildList {
            if (normalizedPhone.isNotBlank()) {
                add(normalizedPhone)
                if (normalizedPhone.startsWith("0") && normalizedPhone.length >= 10) {
                    add("+98" + normalizedPhone.drop(1))
                }
            }
            val trimmedRaw = rawPhone.trim()
            if (trimmedRaw.isNotBlank()) {
                add(trimmedRaw)
            }
        }.distinct()
    }

    private fun lookupDeviceContactRow(
        context: Context,
        rawPhone: String,
        normalizedPhone: String,
        requireDisplayName: Boolean
    ): Pair<String?, String?>? {
        val candidates = buildPhoneLookupCandidates(rawPhone, normalizedPhone)
        for (queryNum in candidates) {
            val fast = queryPhoneLookupUri(context, queryNum, requireDisplayName)
            if (fast != null) return fast
        }
        return queryContactsFallbackBySuffix(
            context = context,
            targetPhone = normalizedPhone.ifBlank { rawPhone },
            requireDisplayName = requireDisplayName
        )
    }

    private fun queryPhoneLookupUri(
        context: Context,
        phone: String,
        requireDisplayName: Boolean
    ): Pair<String?, String?>? {
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phone)
            )
            val projection = arrayOf(
                ContactsContract.PhoneLookup.DISPLAY_NAME,
                ContactsContract.PhoneLookup.PHOTO_URI
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    val photoIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.PHOTO_URI)
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim() else null
                    val photo = if (photoIdx >= 0) cursor.getString(photoIdx)?.trim() else null
                    if (!requireDisplayName || !name.isNullOrBlank()) {
                        return name to photo
                    }
                }
            }
            null
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun queryContactsFallbackBySuffix(
        context: Context,
        targetPhone: String,
        requireDisplayName: Boolean
    ): Pair<String?, String?>? {
        val targetKey = CustomerCallCache.phoneMatchKey(targetPhone)
        if (targetKey.length < 7) return null
        return try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.PHOTO_URI
            )
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                while (cursor.moveToNext()) {
                    val cNum = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                    if (CustomerCallCache.phonesMatch(cNum, targetPhone)) {
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim() else null
                        val photo = if (photoIdx >= 0) cursor.getString(photoIdx)?.trim() else null
                        if (!requireDisplayName || !name.isNullOrBlank()) {
                            return name to photo
                        }
                    }
                }
            }
            null
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }
}
