/*
 * Copyright 2026 Slingshot contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package app.lawnchair.slingshot.integrations.messages

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

data class ContactInfo(val name: String, val photo: Bitmap?)

/**
 * Optional contact lookup. It runs only when the user allowed contacts, and only for a sender
 * that looks like a phone number. Nothing is saved to disk.
 */
object ContactLookup {

    fun permissionGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    /** True for a sender title that is a phone number rather than a saved name. */
    fun looksLikePhoneNumber(raw: String): Boolean {
        val text = raw.trim()
        if (text.length < 3) return false
        var digits = 0
        for (ch in text) {
            when {
                ch.isDigit() -> digits++
                ch == '+' || ch == ' ' || ch == '-' || ch == '(' || ch == ')' -> Unit
                else -> return false
            }
        }
        return digits >= 3
    }

    fun resolve(context: Context, rawTitle: String): ContactInfo? {
        if (!looksLikePhoneNumber(rawTitle)) return null
        if (!permissionGranted(context)) return null
        return runCatching {
            val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI.buildUpon()
                .appendPath(Uri.encode(rawTitle.trim()))
                .build()
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.PhoneLookup.DISPLAY_NAME,
                    ContactsContract.PhoneLookup.PHOTO_URI,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val name = cursor.getString(0)?.trim().orEmpty()
                val photoUri = cursor.getString(1)
                val photo = photoUri?.let { loadPhoto(context, it) }
                if (name.isBlank() && photo == null) null else ContactInfo(name.ifBlank { rawTitle }, photo)
            }
        }.getOrNull()
    }

    private fun loadPhoto(context: Context, uri: String): Bitmap? = runCatching {
        context.contentResolver.openInputStream(Uri.parse(uri))?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    }.getOrNull()
}
