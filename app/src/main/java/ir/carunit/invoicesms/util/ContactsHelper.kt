package ir.carunit.invoicesms.util

import android.content.Context
import android.provider.ContactsContract

data class PhoneContact(val name: String, val phone: String)

object ContactsHelper {
    fun loadContacts(context: Context): List<PhoneContact> {
        val result = linkedMapOf<String, PhoneContact>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        context.contentResolver.query(
            uri, projection, null, null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIdx)?.trim().orEmpty()
                val rawNum = cursor.getString(numIdx)?.trim().orEmpty()
                val normalized = PersianDateUtils.normalizeIranPhone(rawNum)
                if (name.isNotBlank() && normalized.length >= 10 && !result.containsKey(normalized)) {
                    result[normalized] = PhoneContact(name, normalized)
                }
            }
        }
        return result.values.toList()
    }
}
