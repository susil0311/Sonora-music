package moe.susil.sonora.playback

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.selects.select

/**
 * Select a preferred substitute if it is already ready; otherwise let
 * a usable YouTube answer start immediately. Register the addon first so
 * an already-ready JioSaavn or lossless result wins an exact tie.
 * A failed YouTube resolve is not a win: let the addon finish its own budget.
 * The caller owns both deferreds so a late addon can be used for an upgrade.
 */
internal suspend fun <T> chooseFastStartSubstitute(
    youtube: Deferred<Result<String>>,
    addon: Deferred<T?>,
): T? = select {
    addon.onAwait { it }
    youtube.onAwait { result -> if (result.isSuccess) null else addon.await() }
}

/**
 * Startup lookups intentionally outlive the individual Media3 open on a
 * successful fallback, because QualityUpgrade takes ownership of a late addon.
 * On a failed or cancelled open, however, neither deferred has an owner.
 * Cancel both so rapid skips cannot accumulate obsolete provider searches.
 */
internal inline fun <T> withStartupRaceCleanup(
    youtube: Deferred<*>,
    addon: Deferred<*>,
    onFailure: () -> Unit = {},
    block: () -> T,
): T = try {
    block()
} catch (failure: Throwable) {
    youtube.cancel()
    addon.cancel()
    onFailure()
    throw failure
}
