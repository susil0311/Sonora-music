package moe.susil.sonora.auth

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyCredentialMigrationTest {
    /** Simulate the commit result without a real Android Keystore. */
    private class TestStore(
        private val backing: SharedPreferences = VolatileCredentialPreferences(),
        private val durable: Boolean = true,
    ) : SharedPreferences by backing {
        override fun edit(): SharedPreferences.Editor {
            val editor = backing.edit()
            return object : SharedPreferences.Editor by editor {
                override fun commit(): Boolean {
                    editor.apply()
                    return durable
                }
            }
        }
    }

    @Test fun firstMigrationCopiesAndVerifiesExistingValues() {
        val store = TestStore()
        assertTrue(migrateLegacyCredentialEntries(mapOf("session" to "legacy", "flag" to true), store))
        assertEquals("legacy", store.getString("session", null))
        assertTrue(store.getBoolean("flag", false))
    }

    @Test fun failedDurableWriteNeverAuthorizesLegacyDeletion() {
        val store = TestStore(durable = false)
        assertFalse(migrateLegacyCredentialEntries(mapOf("session" to "legacy"), store))
    }

    @Test fun memoryOnlyStorageNeverAuthorizesLegacyDeletion() {
        assertFalse(migrateLegacyCredentialEntries(mapOf("session" to "legacy"), VolatileCredentialPreferences()))
    }

    @Test fun failedDeletionCannotResurrectAnOldSession() {
        val store = TestStore()
        assertTrue(migrateLegacyCredentialEntries(mapOf("session" to "legacy"), store))
        store.edit().remove("session").apply()
        assertTrue(migrateLegacyCredentialEntries(mapOf("session" to "legacy"), store))
        assertEquals(null, store.getString("session", null))
    }
}
