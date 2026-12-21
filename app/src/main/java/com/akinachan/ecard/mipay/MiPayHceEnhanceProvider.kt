package com.akinachan.ecard.mipay

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.Log
import com.akinachan.ecard.data.AppPreferences
import com.akinachan.ecard.data.CardStore
import com.akinachan.ecard.hce.HceCardUnlockRequiredService
import com.akinachan.ecard.hce.HceTapState
import com.akinachan.ecard.model.CardSummary
import java.io.FileNotFoundException

/**
 * Reference implementation of MiPayHCE Enhancement Protocol v1.
 * Exposes card metadata, selection callbacks, and encrypted artwork streams directly from memory.
 */
class MiPayHceEnhanceProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val serviceName = extras?.getString(KEY_SERVICE_NAME)
        return when (method) {
            METHOD_GET_PROTOCOL_VERSION -> Bundle().apply {
                putInt(KEY_PROTOCOL_VERSION, PROTOCOL_VERSION)
            }

            METHOD_GET_CARDS -> Bundle().apply {
                val cards = ArrayList<Bundle>()
                val ctx = context?.applicationContext
                if (ctx != null) {
                    val authority = "${ctx.packageName}.mipayhce.enhance"
                    val allowLockedTap = AppPreferences.isAllowLockedTap(ctx)
                    val authRequirement = resolveAuthRequirement(serviceName, allowLockedTap)
                    val summaries = runCatching { CardStore.get(ctx).loadCardSummaries() }
                        .getOrElse {
                            Log.w(TAG, "Failed to load cards for get_cards", it)
                            emptyList()
                        }

                    summaries.forEach { summary ->
                        val cardBundle = Bundle().apply {
                            putString(KEY_CARD_ID, summary.id)
                            putString(KEY_CARD_NAME, formatCardName(summary))
                            normalizeUid(summary.uid)?.let { putString(KEY_CARD_UID, it) }
                            if (summary.hasArtwork) {
                                putString(
                                    KEY_COVER_URI,
                                    buildCoverUriString(authority, summary.id, summary.artworkHash)
                                )
                            }
                            putInt(KEY_AUTH_REQUIREMENT, authRequirement)
                            putInt(KEY_ACCENT_COLOR, accentColorFor(summary.colorIndex))
                        }
                        cards.add(cardBundle)
                    }
                    Log.d(TAG, "get_cards(service=$serviceName) -> ${cards.size} card(s)")
                }
                putParcelableArrayList(KEY_CARDS, cards)
            }

            METHOD_ON_CARD_SELECTED -> {
                val cardId = arg?.takeIf { it.isNotBlank() }
                    ?: extras?.getString(KEY_CARD_ID)?.takeIf { it.isNotBlank() }
                val timestamp = extras?.getLong(KEY_TIMESTAMP) ?: System.currentTimeMillis()
                HceTapState.selectEnhanceCard(cardId)
                Log.i(TAG, "on_card_selected(service=$serviceName, cardId=$cardId, ts=$timestamp)")
                Bundle.EMPTY
            }

            METHOD_ON_CARD_DESELECTED -> {
                val cardId = arg?.takeIf { it.isNotBlank() }
                    ?: extras?.getString(KEY_CARD_ID)?.takeIf { it.isNotBlank() }
                HceTapState.deselectEnhanceCard(cardId)
                Log.i(TAG, "on_card_deselected(service=$serviceName, cardId=$cardId)")
                Bundle.EMPTY
            }

            else -> super.call(method, arg, extras)
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (!mode.startsWith("r")) {
            throw SecurityException("Read-only access only")
        }
        val cardId = extractCoverCardId(uri.pathSegments)
            ?: throw FileNotFoundException("Unsupported URI: $uri")
        val ctx = context?.applicationContext
            ?: throw FileNotFoundException("Context unavailable")
        val artwork = runCatching { CardStore.get(ctx).loadArtwork(cardId) }.getOrNull()
            ?: throw FileNotFoundException("Cover not found: $cardId")

        return openPipeHelper(uri, "image/jpeg", null, artwork) { output, _, _, _, bytes ->
            runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(output).use { stream ->
                    if (bytes != null) {
                        stream.write(bytes)
                    }
                }
            }
        }
    }

    override fun getType(uri: Uri): String? =
        if (extractCoverCardId(uri.pathSegments) != null) "image/jpeg" else null

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        private const val TAG = "MiPayHceEnhanceProvider"
        const val PROTOCOL_VERSION = 1

        const val METHOD_GET_PROTOCOL_VERSION = "get_protocol_version"
        const val METHOD_GET_CARDS = "get_cards"
        const val METHOD_ON_CARD_SELECTED = "on_card_selected"
        const val METHOD_ON_CARD_DESELECTED = "on_card_deselected"

        const val KEY_PROTOCOL_VERSION = "protocol_version"
        const val KEY_CARDS = "cards"
        const val KEY_SERVICE_NAME = "service_name"
        const val KEY_TIMESTAMP = "timestamp"

        const val KEY_CARD_ID = "card_id"
        const val KEY_CARD_NAME = "card_name"
        const val KEY_CARD_UID = "card_uid"
        const val KEY_COVER_URI = "cover_uri"
        const val KEY_AUTH_REQUIREMENT = "auth_requirement"
        const val KEY_ACCENT_COLOR = "accent_color"

        const val AUTH_NONE = 0
        const val AUTH_BIOMETRIC = 1

        private val ACCENT_COLORS = intArrayOf(
            0xFF184B61.toInt(),
            0xFF2C3E50.toInt(),
            0xFF3B2F63.toInt(),
            0xFF1E4D2B.toInt()
        )

        internal fun formatCardName(summary: CardSummary): String =
            summary.displayName.trim().ifEmpty { summary.id }

        internal fun normalizeUid(uid: String): String? {
            val cleaned = uid.filterNot { it.isWhitespace() || it == ':' || it == '-' }
            if (cleaned.length != 8 && cleaned.length != 14 && cleaned.length != 20) return null
            if (!cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
            return cleaned.uppercase()
        }

        internal fun accentColorFor(colorIndex: Int): Int =
            ACCENT_COLORS[colorIndex.mod(ACCENT_COLORS.size)]

        internal fun resolveAuthRequirement(serviceName: String?, allowLockedTap: Boolean): Int =
            if (serviceName == HceCardUnlockRequiredService::class.java.name || !allowLockedTap) {
                AUTH_BIOMETRIC
            } else {
                AUTH_NONE
            }

        internal fun buildCoverUriString(authority: String, cardId: String, artworkHash: Int): String =
            "content://$authority/covers/$cardId?v=${artworkHash.toUInt().toString(16)}"

        internal fun extractCoverCardId(pathSegments: List<String>?): String? {
            if (pathSegments == null || pathSegments.size != 2) return null
            if (pathSegments[0] != "covers") return null
            return pathSegments[1].takeIf { it.isNotBlank() }
        }
    }
}
