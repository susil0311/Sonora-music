package com.mochyy.mochymusic.db

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class AccountLibrariesTest {
    interface Library {
        fun observe(): Flow<String>
        suspend fun read(): String
        fun update(name: String)
        fun fail()
    }

    private class Fake(name: String) : Library {
        val rows = MutableStateFlow(name)
        val error = IllegalStateException()
        override fun observe(): Flow<String> = rows
        override suspend fun read() = rows.value
        override fun update(name: String) { rows.value = name }
        override fun fail(): Unit = throw error
    }

    @Test fun creatingRoutesDoesNotOpenEitherDao() {
        val a = Fake("personal")
        val b = Fake("brand")
        val current = MutableStateFlow(a)
        var selections = 0
        val route = LibraryRoute(current) { room ->
            selections++
            room
        }
        val rows = route.observe { it.observe() }
        assertEquals(0, selections)
        val pinned = route.current
        current.value = b
        pinned.update("personal only")
        assertEquals("personal only", a.rows.value)
        assertEquals("brand", route.current.rows.value)
        runBlocking { assertEquals("brand", withTimeout(5000L) { rows.first() }) }
    }

    @Test fun subscriptionFollowsAtoBtoAWhileWritesStaySeparate() = runBlocking {
        val a = Fake("personal")
        val b = Fake("brand")
        val current = MutableStateFlow(a)
        val route = LibraryRoute<Fake, Library>(current) { it }
        val events = Channel<String>(Channel.UNLIMITED)
        val observer = launch { route.observe { it.observe() }.collect { events.send(it) } }
        try {
            withTimeout(5000L) {
                assertEquals("personal", events.receive())
                current.value = b
                assertEquals("brand", events.receive())
                a.update("personal only")
                route.current.update("brand only")
                assertEquals("brand only", events.receive())
                assertEquals("brand only", route.current.read())
                current.value = a
                assertEquals("personal only", events.receive())
                assertEquals("personal only", route.current.read())
                assertSame(a.error, runCatching { route.current.fail() }.exceptionOrNull())
            }
        } finally {
            observer.cancel()
        }
    }
}
