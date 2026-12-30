// offline mode state shared across playback, lyrics, and any installed catalog backend

package moe.susil.sonora.utils

import moe.susil.sonora.backend.CatalogBackend

object OfflineMode {
    @Volatile
    var isOn: Boolean = false
        private set

    fun set(on: Boolean) {
        isOn = on
        CatalogBackend.offline = on
    }
}
