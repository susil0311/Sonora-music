// Built-in LastWave plus providers published by installed modules and packs.

package com.mochyy.mochymusic.lyrics

import com.mochyy.mochymusic.constants.PreferredLyricsProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object LyricsProviderRegistry {

    @Volatile
    private var moduleProviders: Map<String, ModuleLyricsProvider> = emptyMap()

    @Volatile
    private var packProviders: LinkedHashMap<String, PackLyricsProvider> = linkedMapOf()

    private val _version = MutableStateFlow(0)
    /** Bumped every time pack/module lyrics providers are published so UI and App Manager always react immediately. */
    val version: StateFlow<Int> = _version.asStateFlow()

    fun setModuleProviders(providers: List<ModuleLyricsProvider>, packEntries: List<PackLyricsProvider> = emptyList()) {
        moduleProviders = providers.associateBy { it.name }
        val sortedPack = packEntries.sortedBy { it.descriptor.defaultOrder }
        val map = LinkedHashMap<String, PackLyricsProvider>(sortedPack.size)
        for (p in sortedPack) map[p.name] = p
        packProviders = map
        _version.update { it + 1 }
    }

    @Volatile
    internal var lastWaveEnabled = false
        private set

    internal fun enableLastWave(enabled: Boolean) {
        if (lastWaveEnabled == enabled) return
        lastWaveEnabled = enabled
        _version.update { it + 1 }
    }

    val hasOnlineProviders: Boolean get() = hasExternalProviders || lastWaveEnabled
    internal val hasExternalProviders: Boolean get() = moduleProviders.isNotEmpty() || packProviders.isNotEmpty()

    val providerNames: List<String> get() = getDefaultProviderOrder()

    fun getProviderByName(name: String): LyricsProvider? =
        moduleProviders[name] ?: packProviders[name] ?: LastWaveLyricsProvider.takeIf { lastWaveEnabled && name == it.name }

    fun isLastResort(name: String): Boolean = packProviders[name]?.descriptor?.isLastResort == true

    fun deserializeProviderOrder(orderString: String): List<String> {
        val all = providerNames
        if (all.isEmpty()) return emptyList()
        if (orderString.isBlank()) return getDefaultProviderOrder()
        val saved = orderString.split(",").map { it.trim() }.filter { it in all }.distinct()
        val newModules = moduleProviders.keys.filter { it !in saved }
        return newModules + saved + getDefaultProviderOrder().filter { it !in saved && it !in newModules }
    }

    fun effectiveProviderOrder(orderString: String, preferred: PreferredLyricsProvider): List<String> {
        val all = providerNames
        if (all.isEmpty()) return emptyList()
        if (orderString.isNotBlank()) return deserializeProviderOrder(orderString)
        val preferredName = getProviderNameForEnum(preferred)
        val defaultOrder = getDefaultProviderOrder()
        return if (preferredName in defaultOrder) {
            listOf(preferredName) + defaultOrder.filter { it != preferredName }
        } else {
            defaultOrder
        }
    }

    fun serializeProviderOrder(providers: List<String>): String =
        providers.filter { it in providerNames }.joinToString(",")

    fun getDefaultProviderOrder(): List<String> =
        (moduleProviders.keys.toList() + packProviders.keys.toList() +
            if (lastWaveEnabled) listOf(LastWaveLyricsProvider.name) else emptyList()).distinct()

    fun getProviderNameForEnum(enum: PreferredLyricsProvider): String = when (enum) {
        PreferredLyricsProvider.LRCLIB -> "LrcLib"
        PreferredLyricsProvider.KUGOU -> "Kugou"
        PreferredLyricsProvider.BETTER_LYRICS -> "BetterLyrics"
        PreferredLyricsProvider.SIMPMUSIC -> "SimpMusic"
        PreferredLyricsProvider.YOULYPLUS -> "YouLyPlus"
    }

    fun getDisplayName(name: String): String =
        packProviders[name]?.displayName
            ?: moduleProviders[name]?.displayName
            ?: name

    fun getProject(name: String): LyricsProject? {
        if (getProviderByName(name) === LastWaveLyricsProvider) {
            return LyricsProject("LastWave", "https://github.com/Clash-Projects/LastWaveLyricsAPI")
        }
        val desc = packProviders[name]?.descriptor ?: return null
        val projectName = desc.projectName ?: return null
        val projectUrl = desc.projectUrl ?: return null
        return LyricsProject(projectName, projectUrl)
    }

    fun getWebsite(name: String): String? = if (getProviderByName(name) === LastWaveLyricsProvider)
        "https://clashgram.org" else packProviders[name]?.descriptor?.websiteUrl
}

data class LyricsProject(val name: String, val repoUrl: String)
