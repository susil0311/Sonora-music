package moe.susil.sonora.auth;

import org.junit.Test;
import java.util.HashSet;
import java.util.Set;
import static org.junit.Assert.*;

public class VolatileCredentialPreferencesTest {
    @Test public void credentialsStayInThisInstance() {
        VolatileCredentialPreferences store = new VolatileCredentialPreferences();
        store.edit().putString("session", "test-only").apply();
        assertEquals("test-only", store.getString("session", null));
        assertNull(new VolatileCredentialPreferences().getString("session", null));
    }

    @Test public void commitNeverReportsDurableSuccess() {
        VolatileCredentialPreferences store = new VolatileCredentialPreferences();
        assertFalse(store.edit().putString("secret", "test-only").commit());
        assertEquals("test-only", store.getString("secret", null));
    }

    @Test public void editsAndSignOutUseNormalPreferenceSemantics() {
        VolatileCredentialPreferences store = new VolatileCredentialPreferences();
        store.edit().putString("session", "test-only").putLong("time", 7L).apply();
        store.edit().clear().putBoolean("enabled", true).apply();
        assertNull(store.getString("session", null));
        assertEquals(0L, store.getLong("time", 0L));
        assertTrue(store.getBoolean("enabled", false));
        store.edit().remove("enabled").apply();
        assertFalse(store.contains("enabled"));
    }

    @Test public void setsAndSnapshotsDoNotMutateStoredValues() {
        VolatileCredentialPreferences store = new VolatileCredentialPreferences();
        Set<String> values = new HashSet<>();
        values.add("one");
        store.edit().putStringSet("set", values).apply();
        values.add("two");
        store.getStringSet("set", null).clear();
        store.getAll().clear();
        assertEquals(Set.of("one"), store.getStringSet("set", null));
    }
}
