package moe.susil.sonora.ui.navigation

/** Avoid expensive decorative motion on smaller heaps and entry-level phones. */
internal fun useLightweightMotion(
    lowRam: Boolean,
    memoryClassMb: Int,
    totalMemoryBytes: Long,
    highPerformance: Boolean,
): Boolean {
    if (highPerformance) return false
    val smallHeap = memoryClassMb in 1..128
    val smallDevice = totalMemoryBytes in 1L..(3L * 1024 * 1024 * 1024)
    return lowRam || smallHeap || smallDevice
}
