package com.nexo.messenger

import android.Manifest
import android.content.ContentProviderOperation
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class NexoContact(
    val id: String,
    val name: String,
    val phone: String
)

object ContactsManager {

    private const val PREFS = "nexo_contacts"
    private const val KEY_CONTACTS = "saved_contacts"
    private val lock = Any()

    fun hasReadPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun hasWritePermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun getSavedContacts(context: Context): List<NexoContact> {
        return readSavedContactsStrict(context)
    }

    private fun readSavedContactsStrict(context: Context): List<NexoContact> {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = preferences.getString(KEY_CONTACTS, null) ?: return emptyList()
        val array = JSONArray(json)
        val contacts = mutableListOf<NexoContact>()
        val seenPhones = mutableSetOf<String>()

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i)
                ?: error("Los contactos guardados contienen un registro inválido.")

            val id = item.optString("id").trim()
            val name = item.optString("name").trim()
            val phone = item.optString("phone").trim()

            if (id.isBlank() || name.isBlank() || phone.isBlank()) {
                error("Los contactos guardados contienen datos incompletos.")
            }

            if (!seenPhones.add(normalizePhone(phone))) {
                error("Los contactos guardados contienen números duplicados. No se modificarán.")
            }

            contacts.add(NexoContact(id, name, phone))
        }

        return contacts
    }

    fun saveInNexo(context: Context, name: String, phone: String): NexoContact {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        require(cleanName.isNotBlank()) { "El nombre no puede estar vacío." }
        require(cleanPhone.isNotBlank()) { "El teléfono no puede estar vacío." }
        require(cleanPhone.any { it.isDigit() }) {
            "El teléfono debe contener al menos un dígito."
        }

        synchronized(lock) {
            val contacts = readSavedContactsStrict(context).toMutableList()
            val normalized = normalizePhone(cleanPhone)
            contacts.firstOrNull { normalizePhone(it.phone) == normalized }?.let {
                return it
            }

            val contact = NexoContact(UUID.randomUUID().toString(), cleanName, cleanPhone)
            contacts.add(contact)
            persist(context, contacts)
            return contact
        }
    }

    fun readPhoneContacts(context: Context): List<NexoContact> {
        if (!hasReadPermission(context)) {
            throw SecurityException("No hay permiso para consultar la agenda del teléfono.")
        }

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        ) ?: throw IllegalStateException(
            "Android no pudo consultar la agenda del teléfono."
        )

        return cursor.use {
            val result = mutableListOf<NexoContact>()

            val idColumn = it.getColumnIndexOrThrow(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID
            )
            val nameColumn = it.getColumnIndexOrThrow(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
            )
            val phoneColumn = it.getColumnIndexOrThrow(
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )

            while (it.moveToNext()) {
                val id = it.getString(idColumn) ?: continue
                val name = it.getString(nameColumn)?.trim()
                    ?.takeIf { value -> value.isNotBlank() } ?: "Sin nombre"
                val phone = it.getString(phoneColumn)?.trim()
                    ?.takeIf { value -> value.isNotBlank() } ?: continue

                result.add(NexoContact(id, name, phone))
            }

            result.distinctBy { contact -> normalizePhone(contact.phone) }
        }
    }

    fun saveInPhone(context: Context, name: String, phone: String): Boolean {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        if (cleanName.isBlank() || cleanPhone.isBlank()) return false
        if (cleanPhone.none { it.isDigit() }) return false
        if (!hasReadPermission(context) || !hasWritePermission(context)) return false

        return try {
            val normalized = normalizePhone(cleanPhone)
            val alreadyExists = readPhoneContacts(context).any {
                normalizePhone(it.phone) == normalized
            }
            if (alreadyExists) return true

            val operations = arrayListOf(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build(),
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                    )
                    .withValue(
                        ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                        cleanName
                    )
                    .build(),
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, cleanPhone)
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    )
                    .build()
            )

            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, operations)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun persist(context: Context, contacts: List<NexoContact>) {
        val array = JSONArray()
        contacts.forEach { contact ->
            array.put(
                JSONObject().apply {
                    put("id", contact.id)
                    put("name", contact.name)
                    put("phone", contact.phone)
                }
            )
        }

        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CONTACTS, array.toString())
            .commit()

        check(saved) { "No se pudieron guardar los contactos en NEXO." }
    }

    private fun normalizePhone(phone: String): String {
        val trimmed = phone.trim()
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return trimmed.lowercase()
        return if (trimmed.startsWith("+")) "+$digits" else digits
    }
}
