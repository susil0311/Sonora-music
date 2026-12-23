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
