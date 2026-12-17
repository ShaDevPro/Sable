package com.dualphone.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import com.dualphone.app.core.callerid.AndroidCallerIdResolver
import com.dualphone.app.core.callerid.CallerIdResolver
import com.dualphone.app.core.callerid.OnlineCallerIdClient
import com.dualphone.app.core.contacts.AndroidContactsRepository
import com.dualphone.app.core.contacts.ContactDirectory
import com.dualphone.app.core.contacts.PhoneIndexSource
import com.dualphone.app.core.database.AppDatabase
import com.dualphone.app.core.database.BlockDirectory
import com.dualphone.app.core.database.BlockedCallStore
import com.dualphone.app.core.database.CallNoteStore
import com.dualphone.app.core.database.CallerDirectoryStore
import com.dualphone.app.core.database.ContactSimStore
import com.dualphone.app.core.database.FavoriteOrderStore
import com.dualphone.app.core.database.LocalDao
import com.dualphone.app.core.database.SpeedDialStore
import com.dualphone.app.core.prefs.AndroidAppearance
import com.dualphone.app.core.prefs.LocaleApplier
import com.dualphone.app.core.prefs.NightModeApplier
import com.dualphone.app.core.prefs.PreferencesRepository
import com.dualphone.app.core.telecom.AndroidCallLogSource
import com.dualphone.app.core.telecom.AndroidTelecomGateway
import com.dualphone.app.core.telecom.CallLogSource
import com.dualphone.app.core.telecom.InCallHub
import com.dualphone.app.core.telecom.InCallSession
import com.dualphone.app.core.telecom.TelecomGateway
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { context.preferencesDataStoreFile("dualphone_settings") },
        )

    @Provides @Singleton
    fun preferences(store: DataStore<Preferences>) = PreferencesRepository(store)

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "dualphone.db")
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
            .build()

    @Provides fun dao(db: AppDatabase): LocalDao = db.localDao()
    @Provides @Singleton fun speed(dao: LocalDao) = SpeedDialStore(dao)
    @Provides @Singleton fun favorites(dao: LocalDao) = FavoriteOrderStore(dao)
    @Provides @Singleton
    fun contactSims(dao: LocalDao, @ApplicationContext context: Context) = ContactSimStore(dao, context)
    @Provides @Singleton
    fun blocks(dao: LocalDao, @ApplicationContext context: Context) = BlockDirectory(dao, context)
    @Provides @Singleton fun blockedCalls(dao: LocalDao) = BlockedCallStore(dao)
    @Provides @Singleton fun callerDirectory(dao: LocalDao) = CallerDirectoryStore(dao)
    @Provides @Singleton fun callNotes(dao: LocalDao) = CallNoteStore(dao)

    @Provides @Singleton fun directory(repo: AndroidContactsRepository): ContactDirectory = repo
    @Provides @Singleton fun index(repo: AndroidContactsRepository): PhoneIndexSource = repo
    @Provides @Singleton fun callerId(impl: AndroidCallerIdResolver): CallerIdResolver = impl
    @Provides @Singleton fun onlineCallerIdClient() = OnlineCallerIdClient()
    @Provides @Singleton fun telecom(impl: AndroidTelecomGateway): TelecomGateway = impl
    @Provides @Singleton fun callLog(impl: AndroidCallLogSource): CallLogSource = impl
    @Provides @Singleton fun session(impl: InCallHub): InCallSession = impl
    @Provides @Singleton fun night(impl: AndroidAppearance): NightModeApplier = impl
    @Provides @Singleton fun locales(impl: AndroidAppearance): LocaleApplier = impl

    // ----- Assistant vocal (mémoire + voix + cerveau + outils téléphone) -----

    @Provides @Singleton
    fun agentDatabase(@ApplicationContext context: Context) = com.dualphone.app.agent.AgentDatabase.create(context)

    @Provides @Singleton
    fun agentPrefs(@ApplicationContext context: Context) = com.dualphone.app.agent.AgentPrefsStore(context)

    @Provides @Singleton
    fun agentClient() = com.dualphone.app.agent.AgentClient()

    @Provides @Singleton
    fun agentScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides @Singleton
    fun agentTools(
        @ApplicationContext context: Context,
        gateway: TelecomGateway,
        callLog: CallLogSource,
        directory: ContactDirectory,
        blocks: BlockDirectory,
        carriers: com.dualphone.app.core.prefs.CarrierServiceStore,
        agentDb: com.dualphone.app.agent.AgentDatabase,
    ) = com.dualphone.app.agent.AgentTools(
        context = context,
        gateway = gateway,
        callLog = callLog,
        contacts = directory,
        blocks = blocks,
        carriers = carriers,
        agentDb = agentDb,
    )

    @Provides @Singleton
    fun agentSession(
        @ApplicationContext context: Context,
        agentDb: com.dualphone.app.agent.AgentDatabase,
        prefs: com.dualphone.app.agent.AgentPrefsStore,
        tools: com.dualphone.app.agent.AgentTools,
        client: com.dualphone.app.agent.AgentClient,
        scope: CoroutineScope,
    ) = com.dualphone.app.agent.AgentSession(
        context = context,
        agentDb = agentDb,
        prefs = prefs,
        tools = tools,
        client = client,
        scope = scope,
    )
}
