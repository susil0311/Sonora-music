package moe.susil.sonora.data.recognition

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.susil.sonora.auth.EncryptedPrefs
import java.security.MessageDigest
import java.util.UUID

private val storageLock = Any()
internal const val PENDING_MAX_AGE_MS = 24L * 60 * 60 * 1000
private const val PENDING_LIMIT = 5

@Serializable
internal data class PendingRecognition(
    val id: String,
    val fingerprint: RecognitionFingerprint,
    val createdAt: Long,
)

internal fun pendingIsFresh(createdAt: Long, now: Long): Boolean =
    createdAt <= now && now - createdAt < PENDING_MAX_AGE_MS

internal fun recognitionScope(profileKey: String): String =
    MessageDigest.getInstance("SHA-256").digest(profileKey.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

/** Match history and optional retry fingerprints; explicitly excluded from Android backups. */
internal class RecognitionHistory private constructor(
    context: Context,
    val scope: String,
    legacyKey: String?,
) {
    constructor(context: Context, profileKey: String) : this(context, recognitionScope(profileKey), profileKey)

    private val prefs = context.applicationContext.getSharedPreferences("sonora_recognition_history", Context.MODE_PRIVATE)
    private val key = "matches_" + scope
    private val pendingKey = "pending_" + scope

    init {
        if (legacyKey != null) synchronized(storageLock) {
            val old = "matches_" + Uri.encode(legacyKey)
            if (old != key && prefs.contains(old) && !prefs.contains(key)) {
                prefs.edit().putString(key, prefs.getString(old, "[]")).remove(old).commit()
            }
        }
    }

    internal fun read(): List<RecognitionMatch> = synchronized(storageLock) {
        runCatching {
            Json.decodeFromString<List<RecognitionMatch>>(prefs.getString(key, "[]") ?: "[]")
                .filter { it.title.isNotBlank() }.take(RECOGNITION_HISTORY_LIMIT)
        }.getOrDefault(emptyList())
    }

    fun observe(onChange: () -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
            if (changed == key || changed == pendingKey) onChange()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun save(match: RecognitionMatch): List<RecognitionMatch> = synchronized(storageLock) {
        recordRecognition(read(), match).also { writeHistory(it) }
    }

    private fun writeHistory(history: List<RecognitionMatch>) {
        prefs.edit().putString(key, Json.encodeToString(history)).apply()
    }

    fun remove(identity: String): List<RecognitionMatch> = synchronized(storageLock) {
        read().filterNot { it.identity == identity }.also { writeHistory(it) }
    }

    fun clear() = synchronized(storageLock) { prefs.edit().remove(key).apply() }

    fun pending(now: Long = System.currentTimeMillis()): List<PendingRecognition> = synchronized(storageLock) {
        val all = runCatching {
            Json.decodeFromString<List<PendingRecognition>>(prefs.getString(pendingKey, "[]") ?: "[]")
        }.getOrDefault(emptyList())
        val valid = all.filter { pendingIsFresh(it.createdAt, now) }.take(PENDING_LIMIT)
        if (all != valid) writePending(valid)
        valid
    }

    fun enqueue(fingerprint: RecognitionFingerprint): PendingRecognition? = synchronized(storageLock) {
        val existing = pending()
        existing.firstOrNull { it.fingerprint == fingerprint }?.let { return@synchronized it }
        if (existing.size >= PENDING_LIMIT) return@synchronized null
        val item = PendingRecognition(UUID.randomUUID().toString(), fingerprint, System.currentTimeMillis())
        if (writePending(existing + item)) item else null
    }

    private fun writePending(items: List<PendingRecognition>): Boolean =
        prefs.edit().putString(pendingKey, Json.encodeToString(items)).commit()

    fun clearPending() = synchronized(storageLock) { prefs.edit().remove(pendingKey).commit() }

    fun finishPending(id: String, match: RecognitionMatch?) = synchronized(storageLock) {
        val items = pending()
        val item = items.firstOrNull { it.id == id } ?: return@synchronized
        if (match != null) {
            // Timestamp refers to when the user heard it, not when the network returned.
            writeHistory(recordRecognition(read(), match.copy(detectedAt = item.createdAt)))
        }
        writePending(items.filterNot { it.id == id })
    }

    companion object {
        fun forWorker(context: Context, scope: String): RecognitionHistory =
            RecognitionHistory(context, scope, null)
    }
}

/** Opt-in AudD token; encrypted-only, never a plaintext fallback. */
internal class RecognitionProviderSettings(context: Context, scope: String) {
    private val prefs = EncryptedPrefs.openSecure(context.applicationContext, "sonora_recognition_provider")
    private val key = "audd_" + scope

    fun token(): String? = runCatching { prefs?.getString(key, null) }.getOrNull()
        ?.takeIf { it.isNotBlank() }

    fun save(token: String): Boolean {
        val value = token.trim()
        if (value.isBlank() || value.length > 512) return false
        return runCatching { prefs?.edit()?.putString(key, value)?.commit() == true }.getOrDefault(false)
    }

    fun clear(): Boolean = runCatching { prefs?.edit()?.remove(key)?.commit() == true }.getOrDefault(false)
}
