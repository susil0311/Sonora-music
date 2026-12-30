// SecretPreferences.kt

package moe.susil.sonora.utils

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import moe.susil.sonora.constants.AuthUserKey
import moe.susil.sonora.constants.DataSyncIdKey
import moe.susil.sonora.constants.PageIdKey
import moe.susil.sonora.constants.DeeplApiKey
import moe.susil.sonora.constants.DiscordAccessTokenKey
import moe.susil.sonora.constants.DiscordLoginStateKey
import moe.susil.sonora.constants.DiscordLoginVerifierKey
import moe.susil.sonora.constants.DiscordRefreshTokenKey
import moe.susil.sonora.constants.InnerTubeCookieKey
import moe.susil.sonora.constants.LastFMSessionKey
import moe.susil.sonora.constants.LibreFmSessionKey
import moe.susil.sonora.constants.ListenBrainzTokenKey
import moe.susil.sonora.constants.MonochromePlaybackApiTokenKey
import moe.susil.sonora.constants.MonochromeTurnstileJwtKey
import moe.susil.sonora.constants.OpenRouterApiKey
import moe.susil.sonora.constants.ProxyPasswordKey
import moe.susil.sonora.constants.TurnstileBypassTokenKey
import moe.susil.sonora.constants.VisitorDataKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// the settings store with its secrets sealed on disk and plain in memory, so every reader and writer in the app sees them as before
class SecretPreferences(private val raw: DataStore<Preferences>) : DataStore<Preferences> {
    // serialize decryption of the same stored snapshot so cold start collectors never decrypt in parallel
    private val unsealLock = Any()

    @Volatile
    private var cachedUnsealed: Pair<Preferences, Preferences>? = null

    private fun unsealMemoized(stored: Preferences): Preferences {
        val hit = cachedUnsealed
        if (hit != null && hit.first === stored) return hit.second
        return synchronized(unsealLock) {
            val secondHit = cachedUnsealed
            if (secondHit != null && secondHit.first === stored) return@synchronized secondHit.second
            val plain = unseal(stored)
            cachedUnsealed = stored to plain
            plain
        }
    }

    override val data: Flow<Preferences> = raw.data.map(::unsealMemoized)

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        var nextPlain: Preferences? = null
        var secretChanged = false
        val stored = raw.updateData { currentStored ->
            val plainBefore = unsealMemoized(currentStored)
            val plainAfter = transform(plainBefore)
            // skip disk writes and encryption when a callback left every key unchanged
            if (plainAfter == plainBefore) {
                nextPlain = plainBefore
                return@updateData currentStored
            }
            val (sealed, changedSecret) = sealDiff(plainAfter, plainBefore, currentStored)
            nextPlain = plainAfter
            secretChanged = changedSecret
            sealed
        }
        val plain = nextPlain ?: unsealMemoized(stored)
        // store the fresh sealed-to-plain pair so readers don't decrypt every secret again after a write
        cachedUnsealed = stored to plain
        if (secretChanged) registerGuard(plain)
        return plain
    }

    // upgrade plain or old enc1 secrets to the new random-key vault on boot
    suspend fun sealLeftovers() {
        val stored = raw.data.first()
        if (SecretKeys.none { key -> stored[key]?.let { SecretVault.needsUpgrade(it) } == true }) return
        raw.updateData { currentStored ->
            val plain = unsealMemoized(currentStored)
            sealDiff(plain, plain, currentStored).first
        }
    }

    companion object {
        // yt cookies, tokens, api keys - stuff nobody else should ever see
        val SecretKeys: List<Preferences.Key<String>> = listOf(
            InnerTubeCookieKey,
            VisitorDataKey,
            DataSyncIdKey,
            AuthUserKey,
            PageIdKey,
            DiscordAccessTokenKey,
            DiscordRefreshTokenKey,
            DiscordLoginStateKey,
            DiscordLoginVerifierKey,
            LastFMSessionKey,
            LibreFmSessionKey,
            ListenBrainzTokenKey,
            OpenRouterApiKey,
            DeeplApiKey,
            MonochromePlaybackApiTokenKey,
            MonochromeTurnstileJwtKey,
            TurnstileBypassTokenKey,
            ProxyPasswordKey,
        )

        private fun registerGuard(plain: Preferences) {
            val active = ArrayList<String>(SecretKeys.size)
            for (key in SecretKeys) {
                val value = plain[key] ?: continue
                if (key != VisitorDataKey && value.isNotBlank()) active += value
            }
            moe.susil.sonora.modules.security.SecretGuard.register("settings", *active.toTypedArray())
        }

        // open secrets for the app and keep SecretGuard updated so modules can't smuggle them out
        fun unseal(stored: Preferences): Preferences {
            val out = stored.toMutablePreferences()
            val active = ArrayList<String>(SecretKeys.size)
            for (key in SecretKeys) {
                val value = stored[key] ?: continue
                val plain = SecretVault.open(value, SecretVault.SettingsDomain)
                if (plain == null) {
                    out.remove(key)
                } else {
                    if (plain != value) out[key] = plain
                    if (key != VisitorDataKey && plain.isNotBlank()) active += plain
                }
            }
            moe.susil.sonora.modules.security.SecretGuard.register("settings", *active.toTypedArray())
            return out.toPreferences()
        }

        // only seal secret keys whose plain value changed or whose vault format needs an upgrade, reusing sealed bytes otherwise
        fun sealDiff(plain: Preferences, plainBefore: Preferences, stored: Preferences): Pair<Preferences, Boolean> {
            val out = plain.toMutablePreferences()
            var secretChanged = false
            for (key in SecretKeys) {
                val value = plain[key]
                val prevPlain = plainBefore[key]
                if (value == null) {
                    if (prevPlain != null) secretChanged = true
                    continue
                }
                val before = stored[key]
                if (value == prevPlain && before != null && !SecretVault.needsUpgrade(before)) {
                    out[key] = before
                } else {
                    out[key] = SecretVault.seal(value, SecretVault.SettingsDomain)
                    if (value != prevPlain) secretChanged = true
                }
            }
            return out.toPreferences() to secretChanged
        }

        fun seal(plain: Preferences, stored: Preferences): Preferences {
            val out = plain.toMutablePreferences()
            for (key in SecretKeys) {
                val value = plain[key] ?: continue
                val before = stored[key]
                out[key] = if (before != null && !SecretVault.needsUpgrade(before) && SecretVault.open(before, SecretVault.SettingsDomain) == value) {
                    before
                } else {
                    SecretVault.seal(value, SecretVault.SettingsDomain)
                }
            }
            return out
        }
    }
}
