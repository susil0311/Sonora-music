package com.mochyy.mochymusic.db

import com.mochyy.mochymusic.db.daos.SpeedDialDao
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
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

    val dao = routeLibraryDao(active, DatabaseDao::class.java) { it.dao }
    val speedDial = routeLibraryDao(active, SpeedDialDao::class.java) { it.speedDialDao }
}

// Long-lived collectors (especially the playback service) must resubscribe
// even when the track ID stays the same. One-shot calls bind at invocation.
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Suppress("UNCHECKED_CAST")
internal fun <R : Any, T : Any> routeLibraryDao(
    active: MutableStateFlow<R>,
    type: Class<T>,
    select: (R) -> T,
): T {
    val proxy = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { self, method, args ->
        fun invoke(room: R): Any? = try {
            method.invoke(select(room), *(args ?: emptyArray<Any?>()))
        } catch (error: InvocationTargetException) {
            throw error.targetException
        }

        when {
            method.declaringClass == Any::class.java -> when (method.name) {
                "equals" -> self === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(self)
                else -> type.simpleName
            }
            method.returnType == Flow::class.java -> active.flatMapLatest { room ->
                invoke(room) as Flow<Any?>
            }.buffer(0)
            else -> invoke(active.value)
        }
    }
    return proxy as T
}
