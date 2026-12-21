package com.akinachan.ecard.data

import android.content.Context
import com.akinachan.ecard.model.CardProfile
import java.util.concurrent.ConcurrentHashMap

/** Loads and caches external JSON card profiles from assets/card_profiles/. */
object CardProfileRepository {
    const val DEFAULT_PROFILE_ID = "default"
    private const val ASSETS_DIR = "card_profiles"

    private val cache = ConcurrentHashMap<String, CardProfile>()

    fun defaultProfile(context: Context): CardProfile =
        getProfile(context, DEFAULT_PROFILE_ID)

    internal fun assetPaths(profileId: String): List<String> {
        val safeId = profileId.trim().ifEmpty { DEFAULT_PROFILE_ID }
        return listOf("$ASSETS_DIR/${safeId}_profile.json", "$ASSETS_DIR/$safeId.json").distinct()
    }

    fun getProfile(context: Context, profileId: String): CardProfile {
        val safeId = profileId.trim().ifEmpty { DEFAULT_PROFILE_ID }
        cache[safeId]?.let { return it }
        val app = context.applicationContext
        var lastError: Throwable? = null
        for (assetPath in assetPaths(safeId)) {
            val loaded = runCatching {
                app.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { reader ->
                    CardProfile.parseJson(reader.readText())
                }
            }.getOrElse { error ->
                lastError = error
                null
            }
            if (loaded != null) {
                cache[safeId] = loaded
                return loaded
            }
        }
        if (safeId != DEFAULT_PROFILE_ID) {
            return defaultProfile(app)
        }
        throw IllegalStateException("Failed to load default card profile '$safeId'", lastError)
    }
}
