package com.mochyy.mochymusic.db

import com.mochyy.mochymusic.db.daos.SpeedDialDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flatMapLatest

/** One Room instance per file. The builder shares executors and auto-closes idle connections. */
internal class AccountLibraries(initial: String, private val open: (String) -> InternalDatabase) {
    private val rooms = mutableMapOf(initial to open(initial))
    private val active = MutableStateFlow(rooms.getValue(initial))
    val current get() = active.value

    // Only called by the serialized account switch, on IO. A bad migration must
    // fail before the saved login changes, even when no UI has queried Room yet.
    fun prepare(name: String): InternalDatabase {
        val room = rooms.getOrPut(name) { open(name) }
        room.openHelper.writableDatabase
        return room
    }

    fun activate(room: InternalDatabase) {
        active.value = room
    }

    val dao: DatabaseDao = SwitchingDatabaseDao(LibraryRoute(active) { it.dao })
    val speedDial: SpeedDialDao = SwitchingSpeedDialDao(LibraryRoute(active) { it.speedDialDao })
}

// Keep routing typed. Constructing a java.lang.reflect.Proxy for the entire Room
// interface on the main thread made even signed-out launches pay for switching.
internal class LibraryRoute<R : Any, D : Any>(
    private val active: MutableStateFlow<R>,
    private val select: (R) -> D,
) {
    val current: D get() = select(active.value)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun <T> observe(query: (D) -> Flow<T>): Flow<T> =
        active.flatMapLatest { room -> query(select(room)) }.buffer(0)
}
