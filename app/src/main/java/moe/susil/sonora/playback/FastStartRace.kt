package moe.susil.sonora.playback

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.selects.select

/**
 * Select a substitute only when it is ready before a usable YouTube answer.
 * Select favours the first registered clause if both are already ready.
 * A failed YouTube resolve is not a win: let the addon finish its own budget.
 * The caller owns both deferreds so a late addon can be used for an upgrade.
 */
internal suspend fun <T> chooseFastStartSubstitute(
    youtube: Deferred<Result<String>>,
    addon: Deferred<T?>,
): T? = select {
    youtube.onAwait { result -> if (result.isSuccess) null else addon.await() }
    addon.onAwait { it }
}
