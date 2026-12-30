package com.hakkanshah.wingman.data

import kotlinx.coroutines.flow.onEach
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hakkanshah.wingman.core.ai.HealthTracker
import com.hakkanshah.wingman.core.ai.ProviderConfig
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.data.security.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.providerData by preferencesDataStore("providers")

/** Provider settings in priority order. API keys are kept apart, in [SecretStore]. */
class ProviderStore(private val context: Context, private val secrets: SecretStore, private val health: HealthTracker) {
    @Serializable
    private data class Saved(
        val id: String, val enabled: Boolean, val model: String, val accountId: String = "",
        val baseUrl: String = "", val temperature: Double? = null, val consented: Boolean = false, val dailyLimit: Int = 0,
    )

    private val key = stringPreferencesKey("list")
    private val json = Json { ignoreUnknownKeys = true }

    val providers: Flow<List<ProviderConfig>> = context.providerData.data.map { p -> decode(p[key]) }.onEach { latest = it }.flowOn(Dispatchers.IO)

    /** What was read last, so that a screen can open with the right values. */
    @Volatile var latest: List<ProviderConfig>? = null
        private set

    suspend fun current(): List<ProviderConfig> = providers.first()

    suspend fun save(config: ProviderConfig) = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) secrets.remove(secret(config.id)) else secrets.putString(secret(config.id), config.apiKey.trim())
        health.reset(config.id)
        edit { list -> list.map { if (it.id == config.id) config else it } }
    }

    suspend fun remove(id: ProviderId) = withContext(Dispatchers.IO) {
        secrets.remove(secret(id))
        health.reset(id)
        edit { list -> list.map { if (it.id == id) ProviderConfig(id) else it } }
    }

    suspend fun move(id: ProviderId, up: Boolean) = edit { list ->
        val i = list.indexOfFirst { it.id == id }
        // Past any that are not set up, which are not part of the order the user sees.
        val j = (if (up) (i - 1 downTo 0) else (i + 1..list.lastIndex)).firstOrNull { list[it].usable }
        if (i < 0 || j == null) list else list.toMutableList().apply { add(j, removeAt(i)) }
    }

    suspend fun clear() { context.providerData.edit { it.clear() } }

    private suspend fun edit(change: (List<ProviderConfig>) -> List<ProviderConfig>) {
        context.providerData.edit { p ->
            val saved = change(decode(p[key])).map { Saved(it.id.id, it.enabled, it.model, it.accountId, it.baseUrl, it.temperature, it.consented, it.dailyLimit) }
            p[key] = json.encodeToString(ListSerializer(Saved.serializer()), saved)
        }
    }

    private fun decode(raw: String?): List<ProviderConfig> {
        val saved = raw?.let { runCatching { json.decodeFromString(ListSerializer(Saved.serializer()), it) }.getOrNull() }.orEmpty()
        val known = saved.mapNotNull { s ->
            val id = ProviderId.fromId(s.id) ?: return@mapNotNull null
            ProviderConfig(id, s.enabled, secrets.getString(secret(id)).orEmpty(), s.model, s.accountId, s.baseUrl, s.temperature, s.consented, s.dailyLimit)
        }
        return known + ProviderId.entries.filter { id -> known.none { it.id == id } }.map { ProviderConfig(it) }
    }

    private fun secret(id: ProviderId) = "provider_${id.id}"
}
