package com.hakkanshah.wingman.di

import android.content.Context
import androidx.room.Room
import com.hakkanshah.wingman.core.ai.GeminiProvider
import com.hakkanshah.wingman.core.ai.HealthTracker
import com.hakkanshah.wingman.core.ai.HttpClients
import com.hakkanshah.wingman.core.ai.LlmProvider
import com.hakkanshah.wingman.core.ai.OpenAiCompatibleProvider
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.core.ai.ProviderRouter
import com.hakkanshah.wingman.core.capture.AdapterRegistry
import com.hakkanshah.wingman.data.ConversationRepository
import com.hakkanshah.wingman.data.ProviderStore
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.db.WingmanDatabase
import com.hakkanshah.wingman.data.security.AndroidKeystoreSource
import com.hakkanshah.wingman.data.security.DatabaseKey
import com.hakkanshah.wingman.data.security.SecretStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/** Resolves the client for a provider. An interface so tests can swap the network out. */
fun interface ProviderClients { fun of(id: ProviderId): LlmProvider }

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Provides @Singleton fun secrets(@ApplicationContext c: Context) = SecretStore(c, AndroidKeystoreSource())
    @Provides @Singleton fun settings(@ApplicationContext c: Context) = SettingsStore(c)
    @Provides @Singleton fun health() = HealthTracker()
    @Provides @Singleton fun adapters() = AdapterRegistry.default()
    @Provides @Singleton fun providerStore(@ApplicationContext c: Context, s: SecretStore, h: HealthTracker) = ProviderStore(c, s, h)

    @Provides @Singleton
    fun database(@ApplicationContext c: Context, secrets: SecretStore): WingmanDatabase {
        System.loadLibrary("sqlcipher")
        val key = DatabaseKey(secrets)
        val file = c.getDatabasePath(DB)
        // Without its key the file is unreadable noise, so start clean instead of crashing forever.
        if (file.exists() && !key.exists()) c.deleteDatabase(DB)
        return Room.databaseBuilder(c, WingmanDatabase::class.java, DB)
            .openHelperFactory(SupportOpenHelperFactory(key.raw())).build()
    }

    @Provides @Singleton fun repository(db: WingmanDatabase) = ConversationRepository(db)

    @Provides @Singleton
    fun clients(): ProviderClients {
        val http = HttpClients.create()
        val openAi = OpenAiCompatibleProvider(http)
        val gemini = GeminiProvider(http)
        return ProviderClients { if (it == ProviderId.GEMINI) gemini else openAi }
    }

    @Provides @Singleton
    fun router(clients: ProviderClients, health: HealthTracker, repo: ConversationRepository) = ProviderRouter(clients::of, health, repo)

    private const val DB = "wingman.db"
}
