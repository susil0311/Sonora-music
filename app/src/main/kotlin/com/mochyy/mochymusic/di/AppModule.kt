package com.mochyy.mochymusic.di

import android.content.Context
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.room.Room
import com.mochyy.mochymusic.constants.MaxSongCacheSizeKey
import com.mochyy.mochymusic.db.InternalDatabase
import com.mochyy.mochymusic.db.MusicDatabase

import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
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
    fun provideDao(database: MusicDatabase): com.mochyy.mochymusic.db.DatabaseDao = database

    @Provides
    fun provideInternalDatabase(database: MusicDatabase): InternalDatabase = database.currentRoom()

    private val transactions by lazy { java.util.concurrent.Executors.newFixedThreadPool(2) }
    private val queries by lazy { java.util.concurrent.Executors.newFixedThreadPool(4) }

    @OptIn(androidx.room.ExperimentalRoomApi::class)
    private fun openLibrary(context: Context, name: String): InternalDatabase = Room
        .databaseBuilder(context, InternalDatabase::class.java, name)
        .setAutoCloseTimeout(5L, java.util.concurrent.TimeUnit.MINUTES)
        // the one list in the music database file, this copy used to be its own and stopped at 35 to 36 so every later version reached the phone as no migration path and all tables were dropped
        .addMigrations(*com.mochyy.mochymusic.db.AllMigrations)
        // Never erase a library when an upgrade path is unavailable.
        .setJournalMode(androidx.room.RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
        // four query threads match wal readers so home, player, and lyrics queries never queue behind each other
        .setTransactionExecutor(transactions)
        .setQueryExecutor(queries)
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
    fun provideDatabase(@ApplicationContext context: Context): MusicDatabase {
        val name = com.mochyy.mochymusic.link.tv.TvProfiles.databaseName(context)
        return MusicDatabase(com.mochyy.mochymusic.db.AccountLibraries(name) { openLibrary(context, it) })
    }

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
            com.mochyy.mochymusic.playback.StoragePlaces.dir(context, com.mochyy.mochymusic.playback.StoredKind.SongCache),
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
            com.mochyy.mochymusic.playback.StoragePlaces.dir(context, com.mochyy.mochymusic.playback.StoredKind.Downloads),
            NoOpCacheEvictor(),
            databaseProvider
        )
    }

}
