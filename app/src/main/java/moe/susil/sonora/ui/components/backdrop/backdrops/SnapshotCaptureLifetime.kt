package moe.susil.sonora.ui.components.backdrop.backdrops

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

internal fun snapshotCaptureIsCurrent(
    request: Int,
    generation: Int,
    latestRequest: Int,
    handledRequest: Int,
    latestGeneration: Int,
): Boolean =
    request == latestRequest && request == handledRequest && generation == latestGeneration

/**
 * A layer is allocated before this coroutine is launched. Enter its finally
 * block even if the composition's scope was already cancelled, then yield
 * before the readback so the draw callback need not do the GPU read itself.
 */
internal fun CoroutineScope.launchSnapshotReadback(
    release: () -> Unit,
    read: suspend () -> Unit,
): Job = launch(start = CoroutineStart.UNDISPATCHED) {
    try {
        yield()
        read()
    } finally {
        release()
    }
}
