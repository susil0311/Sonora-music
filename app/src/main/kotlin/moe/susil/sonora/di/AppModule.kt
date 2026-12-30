package moe.susil.sonora.di

import android.content.Context
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.room.Room
import moe.susil.sonora.constants.MaxSongCacheSizeKey
import moe.susil.sonora.db.InternalDatabase
import moe.susil.sonora.db.MusicDatabase

import moe.susil.sonora.utils.dataStore
import moe.susil.sonora.utils.get
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope {
        return CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @Singleton
    @Provides
    fun provideDao(
        database: InternalDatabase,
    ) = database.dao

    @Singleton
    @Provides
    fun provideInternalDatabase(
        @ApplicationContext context: Context,
    ): InternalDatabase = Room
        // on a tv each profile has its own library; everywhere else this is the one database
        .databaseBuilder(context, InternalDatabase::class.java, moe.susil.sonora.link.tv.TvProfiles.databaseName(context))
        // the one list in the music database file, this copy used to be its own and stopped at 35 to 36 so every later version reached the phone as no migration path and all tables were dropped
        .addMigrations(*moe.susil.sonora.db.AllMigrations)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .setJournalMode(androidx.room.RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
        // four query threads match wal readers so home, player, and lyrics queries never queue behind each other
        .setTransactionExecutor(java.util.concurrent.Executors.newFixedThreadPool(2))
        .setQueryExecutor(java.util.concurrent.Executors.newFixedThreadPool(4))
        .addCallback(object : androidx.room.RoomDatabase.Callback() {
            override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                super.onOpen(db)
                try {
                    db.query("PRAGMA busy_timeout = 60000").close()
                    db.query("PRAGMA cache_size = -8000").close()
                    db.query("PRAGMA wal_autocheckpoint = 1000").close()
                    db.query("PRAGMA synchronous = NORMAL").close()
                } catch (e: Exception) {
                    timber.log.Timber.tag("MusicDatabase").e(e, "Failed to set PRAGMA settings")
                }
            }
        })
        .build()

    @Singleton
    @Provides
    fun provideDatabase(
        internalDatabase: InternalDatabase,
    ): MusicDatabase = MusicDatabase(internalDatabase)

    @Singleton
    @Provides
    fun provideDatabaseProvider(
        @ApplicationContext context: Context,
    ): DatabaseProvider = StandaloneDatabaseProvider(context)

    @Singleton
    @Provides
    @PlayerCache
    fun providePlayerCacheLimit(@ApplicationContext context: Context): Int =
        context.dataStore[MaxSongCacheSizeKey] ?: 1024

    @Singleton
    @Provides
    @PlayerCache
    fun providePlayerCache(
        @ApplicationContext context: Context,
        databaseProvider: DatabaseProvider,
        @PlayerCache cacheSize: Int,
    ): SimpleCache {
        return SimpleCache(
            moe.susil.sonora.playback.StoragePlaces.dir(context, moe.susil.sonora.playback.StoredKind.SongCache),
            when (cacheSize) {
                -1 -> NoOpCacheEvictor()
                else -> LeastRecentlyUsedCacheEvictor(cacheSize * 1024 * 1024L)
            },
            databaseProvider,
        )
    }

    @Singleton
    @Provides
    @DownloadCache
    fun provideDownloadCache(
        @ApplicationContext context: Context,
        databaseProvider: DatabaseProvider,
    ): SimpleCache {
        return SimpleCache(
            moe.susil.sonora.playback.StoragePlaces.dir(context, moe.susil.sonora.playback.StoredKind.Downloads),
            NoOpCacheEvictor(),
            databaseProvider
        )
    }

}
