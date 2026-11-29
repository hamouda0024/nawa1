package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nq_agent_prefs")

enum class ModelProfile(
    val id: String,
    val displayName: String,
    val approxSizeMb: Int,
    val ramBudgetMb: Int,
    val minRecommendedDeviceRamGb: Float
) {
    GEMMA_3_270M(
        id = "gemma_3_270m",
        displayName = "Gemma 3 270M (Q4_K_M)",
        approxSizeMb = 200,
        ramBudgetMb = 260,
        minRecommendedDeviceRamGb = 0f
    ),
    QWEN_25_05B(
        id = "qwen_2_5_05b",
        displayName = "Qwen2.5-0.5B-Instruct (Q4_K_M)",
        approxSizeMb = 400,
        ramBudgetMb = 450,
        minRecommendedDeviceRamGb = 3.0f
    ),
    QWEN_25_15B(
        id = "qwen_2_5_15b",
        displayName = "Qwen2.5-1.5B-Instruct (Q4_K_M)",
        approxSizeMb = 1020,
        ramBudgetMb = 1150,
        minRecommendedDeviceRamGb = 7.5f
    );

    companion object {
        fun fromId(id: String?): ModelProfile =
            entries.firstOrNull { it.id == id } ?: QWEN_25_05B
    }
}

data class AgentPreferences(
    val webAccessEnabled: Boolean = false, // Always OFF by default per Section 2.1
    val selectedModelId: String = "AUTO",
    val kvCacheQuant: String = "q8_0", // "q8_0" | "f16"
    val idleUnloadMinutes: Int = 4, // 3-5 minutes configurable
    val uiLanguage: String = "ar", // "ar" | "en"
    val darkMode: String = "dark", // "dark" | "light" | "system"
    val encryptionEnabled: Boolean = false,
    val passphraseHash: String = "",
    val customGgufName: String = "",
    val customGgufInfo: String = ""
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val WEB_ACCESS = booleanPreferencesKey("web_access_enabled")
        val MODEL_ID = stringPreferencesKey("selected_model_id")
        val KV_CACHE_QUANT = stringPreferencesKey("kv_cache_quant")
        val IDLE_UNLOAD_MIN = intPreferencesKey("idle_unload_minutes")
        val UI_LANGUAGE = stringPreferencesKey("ui_language")
        val DARK_MODE = stringPreferencesKey("dark_mode")
        val ENCRYPTION_ENABLED = booleanPreferencesKey("encryption_enabled")
        val PASSPHRASE_HASH = stringPreferencesKey("passphrase_hash")
        val CUSTOM_GGUF_NAME = stringPreferencesKey("custom_gguf_name")
        val CUSTOM_GGUF_INFO = stringPreferencesKey("custom_gguf_info")
    }

    val preferencesFlow: Flow<AgentPreferences> = context.dataStore.data.map { prefs ->
        AgentPreferences(
            webAccessEnabled = prefs[Keys.WEB_ACCESS] ?: false,
            selectedModelId = prefs[Keys.MODEL_ID] ?: "AUTO",
            kvCacheQuant = prefs[Keys.KV_CACHE_QUANT] ?: "q8_0",
            idleUnloadMinutes = prefs[Keys.IDLE_UNLOAD_MIN] ?: 4,
            uiLanguage = prefs[Keys.UI_LANGUAGE] ?: "ar",
            darkMode = prefs[Keys.DARK_MODE] ?: "dark",
            encryptionEnabled = prefs[Keys.ENCRYPTION_ENABLED] ?: false,
            passphraseHash = prefs[Keys.PASSPHRASE_HASH] ?: "",
            customGgufName = prefs[Keys.CUSTOM_GGUF_NAME] ?: "",
            customGgufInfo = prefs[Keys.CUSTOM_GGUF_INFO] ?: ""
        )
    }

    suspend fun getSnapshot(): AgentPreferences = preferencesFlow.first()

    suspend fun setWebAccess(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WEB_ACCESS] = enabled }
    }

    suspend fun setModelProfile(modelId: String) {
        context.dataStore.edit { it[Keys.MODEL_ID] = modelId }
    }

    suspend fun setKvCacheQuant(quant: String) {
        context.dataStore.edit { it[Keys.KV_CACHE_QUANT] = quant }
    }

    suspend fun setIdleUnloadMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.IDLE_UNLOAD_MIN] = minutes.coerceIn(1, 15) }
    }

    suspend fun setUiLanguage(lang: String) {
        context.dataStore.edit { it[Keys.UI_LANGUAGE] = lang }
    }

    suspend fun setDarkMode(mode: String) {
        context.dataStore.edit { it[Keys.DARK_MODE] = mode }
    }

    suspend fun setEncryption(enabled: Boolean, passphraseHash: String) {
        context.dataStore.edit {
            it[Keys.ENCRYPTION_ENABLED] = enabled
            it[Keys.PASSPHRASE_HASH] = passphraseHash
        }
    }

    suspend fun setCustomGguf(name: String, info: String) {
        context.dataStore.edit {
            it[Keys.CUSTOM_GGUF_NAME] = name
            it[Keys.CUSTOM_GGUF_INFO] = info
        }
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }
}
