package moe.susil.sonora.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import moe.susil.sonora.data.DebugLog as Log

/**
 * Encrypted preferences that repair themselves when their keyset stops
 * matching the device's Keystore.
 *
 * An [EncryptedSharedPreferences] file carries its Tink keyset wrapped by a
 * Keystore key, and the Keystore key never leaves the device. Anything that
 * restores the file without the key (auto-backup, a device transfer) leaves a
 * keyset nothing can unwrap: every open fails with keymint's
 * `VERIFICATION_FAILED`, measured on-device on every launch, and the old
 * fallback then kept credentials in plain prefs forever. The file's contents
 * are unreadable either way, so it is deleted and recreated, and whatever the
 * plain fallback collected meanwhile is moved back in.
 *
 * If Keystore is unavailable, new credentials are process-local only. Legacy
 * plaintext files are migrated only after encrypted storage becomes available.
 */
internal object EncryptedPrefs {

    private const val TAG = "Sonora"

    /** Tink's own entry inside the prefs file; its presence is what makes a failed open a stale keyset. */
    private const val KEYSET_ENTRY = "__androidx_security_crypto_encrypted_prefs_key_keyset__"

    /** One store per file per process; every failed open was a Keystore round trip. */
    private val opened = HashMap<String, SharedPreferences>()
    private var warningShown = false

    @Synchronized
    fun takeTemporaryStorageWarning(): Boolean {
        if (warningShown || opened.values.none { it is VolatileCredentialPreferences }) return false
        warningShown = true
        return true
    }

    @Synchronized
    fun open(context: Context, name: String, plainName: String): SharedPreferences =
        opened.getOrPut(name) { resolve(context.applicationContext, name, plainName) }

    /**
     * Encrypted-only store for secrets that must never have a plaintext
     * fallback. Returns null when the Keystore/keyset cannot initialize or
     * read; callers must fail closed rather than write a plaintext copy.
     */
    fun openSecure(context: Context, name: String): SharedPreferences? =
        runCatching { create(context.applicationContext, name) }.getOrNull()

    private fun resolve(context: Context, name: String, plainName: String): SharedPreferences {
        val encrypted = try {
            create(context, name)
        } catch (e: Throwable) {
            val staleKeyset = isUnverifiable(e) &&
                runCatching { context.getSharedPreferences(name, Context.MODE_PRIVATE).contains(KEYSET_ENTRY) }.getOrDefault(false)
            if (!staleKeyset) {
                Log.w(TAG, "Encrypted preferences unavailable for $name; using temporary storage")
                return VolatileCredentialPreferences()
            }
            Log.w(TAG, "$name's keyset no longer matches this device's Keystore; recreating it")
            try {
                context.deleteSharedPreferences(name)
                create(context, name)
            } catch (retry: Throwable) {
                Log.w(TAG, "$name could not be recreated; using temporary storage")
                return VolatileCredentialPreferences()
            }
        }
        // Preserve the existing stores if migration cannot be verified.
        val migrated = runCatching { moveIn(context, plainName, encrypted, name) }.getOrDefault(false)
        if (!migrated) {
            Log.w(TAG, "$name credential migration not verified; using temporary storage")
            return VolatileCredentialPreferences()
        }
        return encrypted
    }

    private fun create(context: Context, name: String): SharedPreferences =
        EncryptedSharedPreferences.create(
            context,
            name,
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )

    /** Never remove the legacy file until the encrypted contents and marker are durable. */
    private fun moveIn(context: Context, plainName: String, encrypted: SharedPreferences, name: String): Boolean {
        val entries = context.getSharedPreferences(plainName, Context.MODE_PRIVATE).all
        if (entries.isEmpty()) return true
        if (!migrateLegacyCredentialEntries(entries, encrypted)) return false
        if (context.deleteSharedPreferences(plainName)) {
            Log.d(TAG, "Removed legacy credential file after verified migration into $name")
        } else {
            // The marker prevents stale plaintext replacing newer encrypted accounts.
            Log.w(TAG, "Could not remove legacy credential file for $name")
        }
        return true
    }

    /**
     * Whether [e] says the stored keyset failed verification, which no retry
     * can change, as opposed to a Keystore that is merely unavailable.
     */
    private fun isUnverifiable(e: Throwable): Boolean = causes(e).any {
        it is javax.crypto.AEADBadTagException ||
            it.javaClass.name.endsWith("InvalidProtocolBufferException") ||
            // android.security.KeyStoreException is API 33+; matched by name so older devices never load it.
            (it.javaClass.name == "android.security.KeyStoreException" &&
                it.message.orEmpty().contains("VERIFICATION_FAILED", ignoreCase = true))
    }

    private fun causes(e: Throwable): List<Throwable> =
        generateSequence(e) { it.cause?.takeIf { cause -> cause !== it } }.take(8).toList()
}

private const val LEGACY_MIGRATION_DONE = "__sonora_legacy_credentials_migrated_v1"

/** A durable marker prevents a failed legacy-file deletion from restoring stale credentials. */
internal fun migrateLegacyCredentialEntries(
    entries: Map<String, *>,
    encrypted: SharedPreferences,
): Boolean {
    if (encrypted.getBoolean(LEGACY_MIGRATION_DONE, false)) return true
    val edit = encrypted.edit()
    for ((key, value) in entries) {
        when (value) {
            is String -> edit.putString(key, value)
            is Boolean -> edit.putBoolean(key, value)
            is Int -> edit.putInt(key, value)
            is Long -> edit.putLong(key, value)
            is Float -> edit.putFloat(key, value)
            is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
            else -> return false
        }
    }
    if (!edit.commit()) return false
    val stored = encrypted.all
    if (entries.any { (key, value) -> stored[key] != value }) return false
    val markerEdit = encrypted.edit()
    markerEdit.putBoolean(LEGACY_MIGRATION_DONE, true)
    return markerEdit.commit() && encrypted.getBoolean(LEGACY_MIGRATION_DONE, false)
}
