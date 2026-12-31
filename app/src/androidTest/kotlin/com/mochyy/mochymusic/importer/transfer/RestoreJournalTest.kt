package com.mochyy.mochymusic.importer.transfer

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RestoreJournalTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun interruptionRestoresDatabaseSidecarsAndRemovesNewFiles() {
        val staging = temp.newFolder("staged")
        val live = temp.newFile("library.db").apply { writeText("old") }
        val wal = temp.newFile("library.db-wal").apply { writeText("writes") }
        val extra = File(temp.root, "extra")
        val journal = RestoreJournal(staging)
        journal.database(live, File(staging, "library").apply { writeText("new") })
        journal.replace(extra, File(staging, "extra").apply { writeText("extra") })
        assertEquals("new", live.readText())
        assertFalse(wal.exists())
        RestoreJournal(staging).recover()
        RestoreJournal(staging).recover()
        assertEquals("old", live.readText())
        assertEquals("writes", wal.readText())
        assertFalse(extra.exists())
    }

    @Test fun failedReplacementKeepsOriginalAndCommitKeepsNewData() {
        val staging = temp.newFolder("staged")
        val live = temp.newFile("live").apply { writeText("old") }
        val journal = RestoreJournal(staging)
        assertTrue(runCatching { journal.replace(live, File(staging, "missing")) }.isFailure)
        journal.recover()
        assertEquals("old", live.readText())
        journal.replace(live, File(staging, "incoming").apply { writeText("new") })
        journal.commit()
        RestoreJournal(staging).recover()
        assertEquals("new", live.readText())
    }
}
