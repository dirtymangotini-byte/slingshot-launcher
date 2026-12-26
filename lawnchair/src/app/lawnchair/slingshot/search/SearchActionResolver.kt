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
package app.lawnchair.slingshot.search

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import app.lawnchair.search.algorithms.engine.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Turns a parsed action query into a ready or disabled result row.
 *
 * It only reads device contacts when READ_CONTACTS is already held. It never asks for a
 * permission. Call uses ACTION_CALL only when CALL_PHONE is already held, and otherwise uses
 * ACTION_DIAL, which needs no permission. No SMS permission is used: ACTION_SENDTO opens the
 * default message app's composer.
 */
object SearchActionResolver {

    suspend fun resolve(context: Context, rawQuery: String): List<SearchResult.Action.ActionCommand> {
        val parsed = SearchActionQueryParser.parse(rawQuery) ?: return emptyList()
        val provider = when (parsed) {
            is ParsedActionQuery.Message -> SearchActionProvider.MESSAGES
            is ParsedActionQuery.Play -> SearchActionProvider.MUSIC
            is ParsedActionQuery.Call -> SearchActionProvider.CALL
        }
        if (!SlingshotSearchSettings.actionEnabled(context, provider)) return emptyList()

        return withContext(Dispatchers.IO) {
            when (parsed) {
                is ParsedActionQuery.Play -> {
                    val spec = SearchActionIntents.play(parsed.query)
                    listOf(
                        SearchActionRules.play(
                            query = parsed.query,
                            musicHandlerAvailable = hasHandler(context, spec),
                        ),
                    )
                }

                is ParsedActionQuery.Message -> {
                    val contactsPermission = hasPermission(context, Manifest.permission.READ_CONTACTS)
                    val contact = if (contactsPermission) findPhoneContact(context, parsed.contactQuery) else null
                    val smsAvailable = contact != null && hasHandler(context, SearchActionIntents.sms(contact.number))
                    listOf(
                        SearchActionRules.message(
                            query = parsed.contactQuery,
                            contact = contact,
                            contactsPermission = contactsPermission,
                            smsHandlerAvailable = smsAvailable,
                        ),
                    )
                }

                is ParsedActionQuery.Call -> {
                    val contactsPermission = hasPermission(context, Manifest.permission.READ_CONTACTS)
                    val callPermission = hasPermission(context, Manifest.permission.CALL_PHONE)
                    val contact = if (contactsPermission) findPhoneContact(context, parsed.contactQuery) else null
                    val dialerAvailable = contact != null &&
                        hasHandler(context, SearchActionIntents.call(contact.number, callPermission))
                    listOf(
                        SearchActionRules.call(
                            query = parsed.contactQuery,
                            contact = contact,
                            contactsPermission = contactsPermission,
                            hasCallPermission = callPermission,
                            dialerAvailable = dialerAvailable,
                        ),
                    )
                }
            }
        }
    }

    private fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun hasHandler(context: Context, spec: ActionIntentSpec): Boolean =
        runCatching {
            spec.toIntent().resolveActivity(context.packageManager) != null
        }.getOrDefault(false)

    /**
     * Finds one contact with a phone number whose display name contains [query]. Device contacts
     * only. Exact and prefix matches win over a match in the middle of the name.
     */
    private fun findPhoneContact(context: Context, query: String): MatchedContact? {
        val wanted = query.trim()
        if (wanted.isEmpty()) return null
        val escaped = wanted
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        val displayName = ContactsContract.Contacts.DISPLAY_NAME
        val projection = arrayOf(
            displayName,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        return try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                "$displayName LIKE ? ESCAPE '\\'",
                arrayOf("%$escaped%"),
                "$displayName COLLATE LOCALIZED ASC",
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(displayName)
                val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (nameIndex < 0 || numberIndex < 0) return null
                val lower = wanted.lowercase()
                var best: MatchedContact? = null
                var bestRank = Int.MAX_VALUE
                var seen = 0
                while (cursor.moveToNext() && seen < 50) {
                    seen++
                    val name = cursor.getString(nameIndex)?.trim().orEmpty()
                    val number = cursor.getString(numberIndex)?.trim().orEmpty()
                    if (name.isEmpty() || number.isEmpty()) continue
                    val lowerName = name.lowercase()
                    val rank = when {
                        lowerName == lower -> 0
                        lowerName.startsWith(lower) -> 1
                        else -> 2
                    }
                    if (rank < bestRank) {
                        bestRank = rank
                        best = MatchedContact(name, number)
                        if (rank == 0) break
                    }
                }
                best
            }
        } catch (_: Exception) {
            null
        }
    }
}

/** Builds the real Android intent from a pure, testable spec. */
fun ActionIntentSpec.toIntent(): Intent = Intent(action).apply {
    if (dataScheme != null) {
        data = Uri.fromParts(dataScheme, dataPart.orEmpty(), null)
    }
    this@toIntent.extras.forEach { (key, value) -> putExtra(key, value) }
}
