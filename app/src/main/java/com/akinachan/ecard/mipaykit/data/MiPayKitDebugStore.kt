package com.akinachan.ecard.mipaykit.data

import android.content.Context
import android.content.SharedPreferences
import com.akinachan.ecard.mipaykit.model.MiPayKitCardConfig
import com.akinachan.ecard.mipaykit.model.MiPayKitEventRecord
import com.akinachan.ecard.mipaykit.model.MiPayKitLaunchConfig
import com.akinachan.ecard.mipaykit.ui.MiPayKitLaunchTestActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** Persists MiPayHCEKit debug configurations and capped event history locally. */
object MiPayKitDebugStore {
    private const val PREFS_NAME = "mipay_kit_debug_prefs"
    private const val KEY_CARD_CONFIGS = "card_configs_json"
    private const val KEY_OBSERVED_CARD_IDS = "observed_card_ids_json"
    private const val KEY_LAUNCH_CONFIG = "launch_config_json"
    private const val EVENTS_FILE_NAME = "mipay-kit-events.json"
    private const val LEGACY_LAUNCH_TEST_ACTIVITY = "com.akinachan.ecard.ui.MiPayKitLaunchTestActivity"
    const val MAX_EVENTS = 500

    private val eventFileLock = Any()
    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MiPayKitDebugStore-IO").apply { isDaemon = true }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun eventsFile(context: Context): File =
        File(context.applicationContext.noBackupFilesDir, EVENTS_FILE_NAME)

    fun loadCardConfigs(context: Context): Map<String, MiPayKitCardConfig> {
        val raw = prefs(context).getString(KEY_CARD_CONFIGS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, MiPayKitCardConfig>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                result[key] = MiPayKitCardConfig.fromJson(obj.optJSONObject(key))
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun saveCardConfigs(context: Context, configs: Map<String, MiPayKitCardConfig>) {
        val obj = JSONObject()
        configs.forEach { (key, value) -> obj.put(key, value.toJson()) }
        prefs(context).edit().putString(KEY_CARD_CONFIGS, obj.toString()).apply()
    }

    fun loadObservedCardIds(context: Context): Map<String, String> {
        val raw = prefs(context).getString(KEY_OBSERVED_CARD_IDS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optString(key, "")
                if (value.isNotBlank()) result[key] = value
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun saveObservedCardIds(context: Context, observed: Map<String, String>) {
        val obj = JSONObject()
        observed.forEach { (key, value) -> obj.put(key, value) }
        prefs(context).edit().putString(KEY_OBSERVED_CARD_IDS, obj.toString()).apply()
    }

    fun loadLaunchConfig(context: Context): MiPayKitLaunchConfig {
        val raw = prefs(context).getString(KEY_LAUNCH_CONFIG, null)
            ?: return MiPayKitLaunchConfig()
        return runCatching {
            val loaded = MiPayKitLaunchConfig.fromJson(JSONObject(raw))
            if (loaded.targetClass == LEGACY_LAUNCH_TEST_ACTIVITY) {
                loaded.copy(targetClass = MiPayKitLaunchTestActivity::class.java.name).also {
                    saveLaunchConfig(context, it)
                }
            } else {
                loaded
            }
        }.getOrDefault(MiPayKitLaunchConfig())
    }

    fun saveLaunchConfig(context: Context, config: MiPayKitLaunchConfig) {
        prefs(context).edit().putString(KEY_LAUNCH_CONFIG, config.toJson().toString()).apply()
    }

    fun loadEvents(context: Context): List<MiPayKitEventRecord> {
        val file = eventsFile(context)
        return synchronized(eventFileLock) {
            if (!file.exists()) return emptyList()
            runCatching {
                val arr = JSONArray(file.readText(Charsets.UTF_8))
                val list = ArrayList<MiPayKitEventRecord>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    MiPayKitEventRecord.fromJson(obj)?.let(list::add)
                }
                if (list.size > MAX_EVENTS) list.takeLast(MAX_EVENTS) else list
            }.getOrDefault(emptyList())
        }
    }

    fun saveEventsAsync(context: Context, events: List<MiPayKitEventRecord>) {
        val app = context.applicationContext
        val snapshot = if (events.size > MAX_EVENTS) events.takeLast(MAX_EVENTS) else events.toList()
        ioExecutor.execute {
            val file = eventsFile(app)
            val arr = JSONArray()
            snapshot.forEach { arr.put(it.toJson()) }
            synchronized(eventFileLock) {
                runCatching {
                    file.parentFile?.mkdirs()
                    file.writeText(arr.toString(), Charsets.UTF_8)
                }
            }
        }
    }
}
