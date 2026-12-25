package moe.susil.sonora.data.preview

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

/** Coordinates resetting Preview's learned taste and cached profile on sign-out or user request. */
object PreviewReset {
    private val _signOuts = MutableStateFlow(0)
    val signOuts: StateFlow<Int> = _signOuts.asStateFlow()

    @Volatile
    var profileFile: File? = null

    fun trigger() {
        profileFile?.let { runCatching { it.delete() } }
        PreviewClips.clear()
        _signOuts.update { it + 1 }
    }
}
