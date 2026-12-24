package moe.susil.sonora.auth;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Process-local credential store for a device where Android Keystore is unavailable.
 * Nothing is written to disk. An explicit commit reports that durable storage failed;
 * apply still updates the process-local session for the remainder of this launch.
 */
final class VolatileCredentialPreferences implements SharedPreferences {
    private final Map<String, Object> values = new HashMap<>();
    private final Set<OnSharedPreferenceChangeListener> listeners =
        Collections.newSetFromMap(new WeakHashMap<>());
    private static final Object REMOVE = new Object();

    @Override public synchronized Map<String, ?> getAll() {
        Map<String, Object> snapshot = new HashMap<>();
        values.forEach((key, value) -> snapshot.put(key, copy(value)));
        return snapshot;
    }

    private static Object copy(Object value) {
        return value instanceof Set<?> ? new HashSet<>((Set<?>) value) : value;
    }

    private synchronized Object get(String key, Object fallback) {
        return values.containsKey(key) ? values.get(key) : fallback;
    }

    @Override public String getString(String key, String defValue) {
        return (String) get(key, defValue);
    }
    @Override @SuppressWarnings("unchecked") public Set<String> getStringSet(String key, Set<String> defValue) {
        Set<String> value = (Set<String>) get(key, defValue);
        return value == null ? null : new HashSet<>(value);
    }
    @Override public int getInt(String key, int defValue) { return (Integer) get(key, defValue); }
    @Override public long getLong(String key, long defValue) { return (Long) get(key, defValue); }
    @Override public float getFloat(String key, float defValue) { return (Float) get(key, defValue); }
    @Override public boolean getBoolean(String key, boolean defValue) { return (Boolean) get(key, defValue); }
    @Override public synchronized boolean contains(String key) { return values.containsKey(key); }
    @Override public Editor edit() { return new MemoryEditor(); }

    @Override public synchronized void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        listeners.add(listener);
    }
    @Override public synchronized void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        listeners.remove(listener);
    }

    private final class MemoryEditor implements Editor {
        private final Map<String, Object> updates = new HashMap<>();
        private boolean clear;

        private synchronized Editor put(String key, Object value) {
            updates.put(key, value == null ? REMOVE : copy(value));
            return this;
        }

        @Override public Editor putString(String key, String value) { return put(key, value); }
        @Override public Editor putStringSet(String key, Set<String> value) { return put(key, value); }
        @Override public Editor putInt(String key, int value) { return put(key, value); }
        @Override public Editor putLong(String key, long value) { return put(key, value); }
        @Override public Editor putFloat(String key, float value) { return put(key, value); }
        @Override public Editor putBoolean(String key, boolean value) { return put(key, value); }
        @Override public Editor remove(String key) { return put(key, null); }
        @Override public synchronized Editor clear() { clear = true; return this; }

        @Override public boolean commit() {
            apply();
            return false; // No durable storage exists.
        }

        @Override public void apply() {
            Set<String> changed = new HashSet<>();
            ArrayList<OnSharedPreferenceChangeListener> observers;
            synchronized (VolatileCredentialPreferences.this) {
                synchronized (this) {
                    if (clear) {
                        changed.addAll(values.keySet());
                        values.clear();
                        clear = false;
                    }
                    updates.forEach((key, value) -> {
                        if (value == REMOVE) {
                            if (values.containsKey(key)) {
                                values.remove(key);
                                changed.add(key);
                            }
                        } else if (!java.util.Objects.equals(values.get(key), value)) {
                            values.put(key, value);
                            changed.add(key);
                        }
                    });
                    updates.clear();
                }
                observers = new ArrayList<>(listeners);
            }
            // Credential consumers do not depend on listener dispatch. Notify any
            // registered observers outside the lock, on the editor's thread.
            for (OnSharedPreferenceChangeListener listener : observers) {
                if (listener != null) {
                    for (String key : changed) {
                        listener.onSharedPreferenceChanged(VolatileCredentialPreferences.this, key);
                    }
                }
            }
        }
    }
}
