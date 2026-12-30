package moe.susil.sonora.modules

import moe.susil.sonora.constants.ProviderWaitDefaultSeconds

// Audio Quality's provider wait: how long a provider gets to answer, and a lossless copy to load, before mochy moves on
object ProviderWait {
    @Volatile
    var ms: Long = ProviderWaitDefaultSeconds * 1000L
}
