package com.hakkanshah.wingman.data

import kotlinx.coroutines.flow.onEach
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hakkanshah.wingman.core.ai.HealthTracker
import com.hakkanshah.wingman.core.ai.ProviderConfig
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.core.ai.Keys
import com.hakkanshah.wingman.core.ai.SavedKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import com.hakkanshah.wingman.data.security.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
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
        /** Which default models were known when this was written. */
        val era: Int = 0,
    )

    private val key = stringPreferencesKey("list")
    private val keyList = ListSerializer(SavedKey.serializer())
    /** Keys are not in the settings file, so a change to them alone has to be announced. */
    private val revision = MutableStateFlow(0)
    private val json = Json { ignoreUnknownKeys = true }

    val providers: Flow<List<ProviderConfig>> = context.providerData.data.combine(revision) { p, _ -> decode(p[key]) }.onEach { latest = it }.flowOn(Dispatchers.IO)

    /** What was read last, so that a screen can open with the right values. */
    @Volatile var latest: List<ProviderConfig>? = null
        private set

    suspend fun current(): List<ProviderConfig> = providers.first()

    suspend fun save(config: ProviderConfig) = withContext(Dispatchers.IO) {
        val before = secrets.getString(secret(config.id)).orEmpty()
        val now = config.apiKey.trim()
        keep(config.id, Keys.settle(keys(config.id, before), now, before))
        if (now.isEmpty()) secrets.remove(secret(config.id)) else secrets.putString(secret(config.id), now)
        health.reset(config.id)
        edit { list -> list.map { if (it.id == config.id) config else it } }
        revision.update { it + 1 }
    }

    /** Kept for later. The key in use stays the same. @return false if it is empty or already there. */
    suspend fun addKey(id: ProviderId, name: String, key: String): Boolean = withContext(Dispatchers.IO) {
        keep(id, Keys.add(keys(id, secrets.getString(secret(id)).orEmpty()), name, key) ?: return@withContext false)
        revision.update { it + 1 }
        true
    }

    /** Only ever because the user picked it. Wingman does not change keys to get past a limit. */
    suspend fun useKey(id: ProviderId, key: String) { current().firstOrNull { it.id == id && it.apiKey != key && it.keys.any { k -> k.key == key } }?.let { save(it.copy(apiKey = key)) } }

    /** Not for the key in use. */
    suspend fun removeKey(id: ProviderId, key: String) = withContext(Dispatchers.IO) {
        val active = secrets.getString(secret(id)).orEmpty()
        if (key != active) { keep(id, keys(id, active).filter { it.key != key }); revision.update { it + 1 } }
    }

    private fun keys(id: ProviderId, active: String): List<SavedKey> {
        val all = secrets.getString(others(id))?.let { runCatching { json.decodeFromString(keyList, it) }.getOrNull() }.orEmpty()
        return Keys.settle(all, active, "")
    }

    private fun keep(id: ProviderId, all: List<SavedKey>) = if (all.isEmpty()) secrets.remove(others(id)) else secrets.putString(others(id), json.encodeToString(keyList, all))

    suspend fun remove(id: ProviderId) = withContext(Dispatchers.IO) {
        secrets.remove(secret(id))
        secrets.remove(others(id))
        health.reset(id)
        edit { list -> list.map { if (it.id == id) ProviderConfig(id) else it } }
        revision.update { it + 1 }
    }

    suspend fun move(id: ProviderId, up: Boolean) = edit { list ->
        val i = list.indexOfFirst { it.id == id }
        // Past any that are not set up, which are not part of the order the user sees.
        val j = (if (up) (i - 1 downTo 0) else (i + 1..list.lastIndex)).firstOrNull { list[it].usable }
        if (i < 0 || j == null) list else list.toMutableList().apply { add(j, removeAt(i)) }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        ProviderId.entries.forEach { secrets.remove(secret(it)); secrets.remove(others(it)) }
        context.providerData.edit { it.clear() }
        revision.update { it + 1 }
    }

    private suspend fun edit(change: (List<ProviderConfig>) -> List<ProviderConfig>) {
        context.providerData.edit { p ->
            val saved = change(decode(p[key])).map { Saved(it.id.id, it.enabled, it.model, it.accountId, it.baseUrl, it.temperature, it.consented, it.dailyLimit, ProviderId.ERA) }
            p[key] = json.encodeToString(ListSerializer(Saved.serializer()), saved)
        }
    }

    private fun decode(raw: String?): List<ProviderConfig> {
        val saved = raw?.let { runCatching { json.decodeFromString(ListSerializer(Saved.serializer()), it) }.getOrNull() }.orEmpty()
        val known = saved.mapNotNull { s ->
            val id = ProviderId.fromId(s.id) ?: return@mapNotNull null
            val active = secrets.getString(secret(id)).orEmpty()
            ProviderConfig(id, s.enabled, active, id.settled(s.model, s.era), s.accountId, s.baseUrl, s.temperature, s.consented, s.dailyLimit, keys(id, active))
        }
        return known + ProviderId.entries.filter { id -> known.none { it.id == id } }.map { ProviderConfig(it) }
    }

    private fun secret(id: ProviderId) = "provider_${id.id}"
    private fun others(id: ProviderId) = "provider_${id.id}_keys"
}
