// the app manager's state and every change it makes: stacks, pauses, wires, nodes, templates, shared by the node editor and the slot sheets

package moe.susil.sonora.viewmodels

import moe.susil.sonora.modules.graph.AudioStage
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import moe.susil.sonora.R
import moe.susil.sonora.backend.CanvasBackend
import moe.susil.sonora.backend.CatalogBackend
import moe.susil.sonora.backend.ServiceIntegrationBackend
import moe.susil.sonora.constants.AudioQuality
import moe.susil.sonora.constants.AudioQualityKey
import moe.susil.sonora.constants.CanvasSourcesKey
import moe.susil.sonora.constants.DownloadQuality
import moe.susil.sonora.constants.DownloadQualityKey
import moe.susil.sonora.constants.LyricsOrderOverrideKey
import moe.susil.sonora.constants.LyricsProviderOrderKey
import moe.susil.sonora.constants.OfflineModeKey
import moe.susil.sonora.constants.PreferredLyricsProvider
import moe.susil.sonora.constants.PreferredLyricsProviderKey
import moe.susil.sonora.constants.YtmSyncKey
import moe.susil.sonora.lyrics.LyricsProviderRegistry
import moe.susil.sonora.modules.FlairKind
import moe.susil.sonora.modules.ModuleFlair
import moe.susil.sonora.modules.ModuleFlairs
import moe.susil.sonora.modules.ModuleRegistry
import moe.susil.sonora.modules.SourceModules
import moe.susil.sonora.modules.graph.AppGraph
import moe.susil.sonora.modules.graph.AppGraphStore
import moe.susil.sonora.modules.graph.AppRoutes
import moe.susil.sonora.modules.graph.GraphNode
import moe.susil.sonora.modules.graph.GraphRules
import moe.susil.sonora.modules.graph.GraphTemplate
import moe.susil.sonora.modules.graph.GraphTemplates
import moe.susil.sonora.modules.graph.GraphWire
import moe.susil.sonora.modules.graph.NodeKind
import moe.susil.sonora.modules.graph.ProviderStats
import moe.susil.sonora.modules.graph.SignalNodes
import moe.susil.sonora.modules.graph.QualityPick
import moe.susil.sonora.modules.graph.Slot
import moe.susil.sonora.modules.graph.SlotCandidates
import moe.susil.sonora.modules.graph.SlotInputs
import moe.susil.sonora.modules.graph.SlotItems
import moe.susil.sonora.modules.graph.SlotRows
import moe.susil.sonora.modules.graph.SlotView
import moe.susil.sonora.modules.graph.SplitNodes
import moe.susil.sonora.modules.graph.Spot
import moe.susil.sonora.modules.graph.StackRow
import moe.susil.sonora.utils.dataStore
import moe.susil.sonora.extensions.toEnum
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppManagerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val graphStore: AppGraphStore,
    private val registry: ModuleRegistry,
    private val modules: SourceModules,
) : ViewModel() {

    val graph: StateFlow<AppGraph?> = graphStore.graph
    val layout = graphStore.layout
    val canUndo = graphStore.canUndo
    val savedTemplates = graphStore.templates
    val packs = registry.installedPacks
    val entries = registry.entries

    val offline: StateFlow<Boolean> = context.dataStore.data.map { it[OfflineModeKey] ?: false }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private class Prefs(
        val lyricsOrder: String,
        val preferred: PreferredLyricsProvider,
        val orderDecides: Boolean,
        val canvas: String?,
        val streamQuality: AudioQuality,
        val downloadQuality: DownloadQuality,
    )

    private val prefs = context.dataStore.data.map {
        Prefs(
            lyricsOrder = it[LyricsProviderOrderKey].orEmpty(),
            preferred = it[PreferredLyricsProviderKey].toEnum(PreferredLyricsProvider.YOULYPLUS),
            orderDecides = it[LyricsOrderOverrideKey] ?: false,
            canvas = it[CanvasSourcesKey],
            // the tiers monochrome used to serve from here belong to its module now, so they read as high like the quality page shows
            streamQuality = it[AudioQualityKey].toEnum(AudioQuality.AUTO).let { q -> if (q.usesMonochrome) AudioQuality.HIGH else q },
            downloadQuality = it[DownloadQualityKey].toEnum(DownloadQuality.HIGH),
        )
    }

    // the catalog's own tiers as its quality node lists them
    private val catalogStream = listOf(
        QualityPick(AudioQuality.AUTO.name, context.getString(R.string.aq_quality_auto), context.getString(R.string.aq_desc_auto)),
        QualityPick(AudioQuality.HIGH.name, context.getString(R.string.aq_quality_high), context.getString(R.string.aq_desc_high)),
        QualityPick(AudioQuality.MEDIUM.name, context.getString(R.string.aq_quality_medium), context.getString(R.string.aq_desc_medium)),
        QualityPick(AudioQuality.LOW.name, context.getString(R.string.aq_quality_low), context.getString(R.string.aq_desc_low)),
    )
    private val catalogDownload = listOf(
        QualityPick(DownloadQuality.HIGH.name, context.getString(R.string.aq_quality_high), context.getString(R.string.aq_dl_desc_high)),
        QualityPick(DownloadQuality.MEDIUM.name, context.getString(R.string.aq_quality_medium), context.getString(R.string.aq_dl_desc_medium)),
        QualityPick(DownloadQuality.LOW.name, context.getString(R.string.aq_quality_low), context.getString(R.string.aq_dl_desc_low)),
    )

    /** every slot as the sheets and nodes show it, built off the main thread whenever anything behind it changes */
    val slots: StateFlow<Map<Slot, SlotView>> = combine(
        graphStore.graph,
        registry.entries,
        combine(modules.order, modules.downloadOrder) { a, b -> a to b },
        prefs,
        combine(ServiceIntegrationBackend.stateVersion, CatalogBackend.isAvailable, AppRoutes.plan, LyricsProviderRegistry.version) { _, _, _, _ -> Unit },
    ) { graph, entries, orders, prefs, _ ->
        if (graph == null) return@combine emptyMap()
        SlotRows.build(
            SlotInputs(
                graph = graph,
                entries = entries,
                streamOrder = orders.first,
                downloadOrder = orders.second,
                lyricsOrder = LyricsProviderRegistry.effectiveProviderOrder(prefs.lyricsOrder, prefs.preferred).filterNot(LyricsProviderRegistry::isLastResort),
                lyricsOrderDecides = prefs.orderDecides,
                canvasOrder = canvasOrderOf(prefs.canvas),
                catalogName = CatalogBackend.activeProviderName.value ?: context.getString(R.string.module_youtube_name),
                localName = context.getString(R.string.slot_item_local),
                canvasNames = mapOf(
                    SlotItems.CanvasApple to context.getString(R.string.canvas_source_apple),
                    SlotItems.CanvasTidal to context.getString(R.string.canvas_source_tidal),
                    SlotItems.CanvasSpotify to context.getString(R.string.canvas_source_spotify),
                ),
                lyricsName = LyricsProviderRegistry::getDisplayName,
                usable = AppRoutes::usable,
                usableForStream = modules::isUsable,
                usableForDownload = modules::isUsableForDownload,
                hasCanvas = CanvasBackend.providers.isNotEmpty(),
                catalogStream = catalogStream,
                catalogStreamPicked = prefs.streamQuality.name,
                catalogDownload = catalogDownload,
                catalogDownloadPicked = prefs.downloadQuality.name,
            ),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private fun canvasOrderOf(saved: String?): List<String> =
        (saved?.split(',')?.map { it.trim() }?.filter { it in SlotItems.CanvasSources }.orEmpty() + SlotItems.CanvasSources).distinct()

    // ---- stacks ----

    /** a stack dragged into a new order; each slot saves it where its order has always lived */
    fun reorder(slot: Slot, ids: List<String>) {
        when (slot) {
            Slot.Stream -> modules.setVisibleOrder(ids)
            Slot.Download -> modules.setVisibleDownloadOrder(ids)
            Slot.Lyrics -> viewModelScope.launch {
                context.dataStore.edit {
                    it[LyricsProviderOrderKey] = LyricsProviderRegistry.serializeProviderOrder(ids)
                    it[LyricsOrderOverrideKey] = true
                }
            }
            Slot.Canvas -> viewModelScope.launch { context.dataStore.edit { it[CanvasSourcesKey] = ids.joinToString(",") } }
            Slot.Looks -> {
                val all = registry.entries.value.map { it.id }
                registry.setOrder(ids + all.filter { it !in ids })
            }
            else -> graphStore.edit { it.withStack(slot, ids + it.stack(slot).filter { id -> id !in ids }) }
        }
    }

    fun setPaused(slot: Slot, id: String, paused: Boolean) = graphStore.edit { graph ->
        val now = graph.paused(slot)
        graph.withPaused(slot, if (paused) now + id else now - id)
    }

    /** puts a module in a stack the graph owns, at the bottom */
    fun add(slot: Slot, id: String) {
        graphStore.edit { it.withStack(slot, it.stack(slot) + id).withSeen(slot, it.seen(slot) + id) }
        if (slot == Slot.Sync && id == SlotItems.Catalog) setYouTubeSync(true)
    }

    fun remove(slot: Slot, id: String) {
        graphStore.edit { it.withStack(slot, it.stack(slot) - id) }
        if (slot == Slot.Sync && id == SlotItems.Catalog) setYouTubeSync(false)
    }

    // youtube music's own sync switch follows its row in sync to
    private fun setYouTubeSync(on: Boolean) {
        viewModelScope.launch { context.dataStore.edit { it[YtmSyncKey] = on } }
    }

    fun setLyricsOrderDecides(on: Boolean) {
        viewModelScope.launch { context.dataStore.edit { it[LyricsOrderOverrideKey] = on } }
    }

    /** the stack ordered by how often each row actually answered here; streams that play lossless go first among equals */
    fun smartSort(slot: Slot) {
        val view = slots.value[slot] ?: return
        val lossless = losslessIds()
        val sorted = view.rows.sortedWith(
            compareByDescending<StackRow> { ProviderStats.rate(slot, it.id) ?: -1f }
                .thenByDescending { (slot == Slot.Stream || slot == Slot.Download) && it.id in lossless },
        ).map { it.id }
        if (sorted != view.rows.map { it.id }) reorder(slot, sorted)
    }

    // ---- wires and nodes ----

    fun setPlugged(slot: Slot, on: Boolean) = graphStore.edit { graph ->
        val withNode = if (graph.has(slot)) graph else graph.copy(nodes = graph.nodes + GraphNode(slot.nodeId, NodeKind.Slot, split = slot.splittable))
        val wire = GraphRules.plugOf(slot)
        if (on) withNode.copy(wires = withNode.wires + wire) else withNode.copy(wires = withNode.wires - wire)
    }

    /** a cable dropped on a port; a split slot's source and quality nodes aren't saved, so plugging them in undoes their pause */
    fun connect(from: String, socket: String, to: String) {
        if (to == SignalNodes.LabId) return routeFrom(from, true)
        if (SplitNodes.parse(to) != null) {
            if (GraphRules.targetOf(from, socket) == to) setSubPlugged(to, true)
            return
        }
        graphStore.edit { graph ->
            if (!GraphRules.canConnect(graph, from, socket, to)) graph
            else graph.copy(wires = graph.wires.filterNot { it.to == to } + GraphWire(from, socket, to))
        }
    }

    fun disconnect(wire: GraphWire) {
        if (GraphRules.isLocked(wire)) return
        if (wire.to == SignalNodes.LabId) return routeFrom(wire.from, false)
        if (SplitNodes.parse(wire.to) != null) return setSubPlugged(wire.to, false)
        graphStore.edit { it.copy(wires = it.wires - wire) }
    }

    // a source's cable is its pause in the slot, a quality's cable is whether the source uses the quality picked on it
    private fun setSubPlugged(nodeId: String, on: Boolean) {
        val (slot, id) = SplitNodes.parse(nodeId) ?: return
        if (SplitNodes.isSource(nodeId)) return setPaused(slot, id, !on)
        graphStore.edit(keepTemplate = true) { graph ->
            val now = graph.qualityOff(slot)
            graph.withQualityOff(slot, if (on) now - id else now + id)
        }
    }

    // the cable into audio lab, from one source or its quality, or from the whole stream card while it's folded
    private fun routeFrom(nodeId: String, on: Boolean) {
        val ids = SplitNodes.parse(nodeId)?.let { listOf(it.second) } ?: slots.value[Slot.Stream]?.rows?.map { it.id }.orEmpty()
        graphStore.edit(keepTemplate = true) { graph -> ids.fold(graph) { g, id -> g.withAudioStage(id, AudioStage.Chain, on) } }
    }

    fun routeStage(id: String, stage: AudioStage, routed: Boolean) {
        graphStore.edit(keepTemplate = true) { it.withAudioStage(id, stage, routed) }
    }

    /** folds a slot out into a node per source, or back into one card */
    fun setSplit(slot: Slot, on: Boolean) {
        if (!slot.splittable) return
        graphStore.edit(keepTemplate = true) { it.withSplit(slot, on) }
    }

    /** the same for every slot at once */
    fun setAllSplit(on: Boolean) = graphStore.edit(keepTemplate = true) { graph ->
        Slot.entries.filter { it.splittable }.fold(graph) { g, slot -> g.withSplit(slot, on) }
    }

    /** a quality picked on a split slot's quality node, saved where that quality has always lived */
    fun pickQuality(slot: Slot, sourceId: String, optionId: String) {
        val catalog = sourceId == SourceModules.YouTubeId
        when {
            slot == Slot.Stream && catalog -> AudioQuality.entries.firstOrNull { it.name == optionId }?.let { quality ->
                viewModelScope.launch { context.dataStore.edit { it[AudioQualityKey] = quality.name } }
            }
            slot == Slot.Stream -> modules.setPick(sourceId, SourceModules.QualityChoice, optionId)
            slot == Slot.Download && catalog -> DownloadQuality.entries.firstOrNull { it.name == optionId }?.let { quality ->
                viewModelScope.launch { context.dataStore.edit { it[DownloadQualityKey] = quality.name } }
            }
            slot == Slot.Download -> graphStore.edit { it.copy(downloadPicks = it.downloadPicks + (sourceId to optionId)) }
        }
    }

    /** a slot node on the canvas, plugged into whatever feeds it, at [spot] when it came from a drop */
    fun addNode(slot: Slot, spot: Spot?, wide: Boolean) {
        setPlugged(slot, true)
        spot?.let { graphStore.moveNode(slot.nodeId, it, wide) }
    }

    fun removeNode(slot: Slot) = graphStore.edit { graph ->
        val gone = setOf(slot.nodeId) + slot.children.map { it.nodeId }
        graph.copy(nodes = graph.nodes.filterNot { it.id in gone }, wires = graph.wires.filterNot { it.to in gone || it.from in gone })
    }

    fun moveNode(id: String, spot: Spot, wide: Boolean) = graphStore.moveNode(id, spot, wide)

    fun resetLayout() = graphStore.resetLayout()

    fun undo() = graphStore.undo()

    fun setOffline(on: Boolean) {
        viewModelScope.launch { context.dataStore.edit { it[OfflineModeKey] = on } }
    }

    // ---- templates ----

    /** the built-in templates for what's installed now, then the saved ones */
    fun templates(): List<GraphTemplate> {
        val graph = graphStore.graph.value ?: return savedTemplates.value
        val entries = registry.entries.value
        val lossless = losslessIds()
        val packs = registry.installedPacks.value.map { pack -> GraphTemplates.Pack(pack.packId, pack.name, pack.providerIds.toSet()) }
        val inputs = GraphTemplates.Inputs(SlotCandidates.installed(entries), currentOrders(), lossless, packs)
        return GraphTemplates.builtIn(graph, inputs) + savedTemplates.value
    }

    // the song sources whose own quality choice offers lossless
    private fun losslessIds(): Set<String> = registry.entries.value
        .filter { entry -> ModuleFlairs.of(entry).any { (it as? ModuleFlair.Known)?.kind == FlairKind.Lossless } }
        .map { it.id }.toSet()

    private fun currentOrders(): Map<Slot, List<String>> = mapOf(
        Slot.Stream to modules.order.value,
        Slot.Download to modules.downloadOrder.value,
        Slot.Lyrics to slots.value[Slot.Lyrics]?.rows?.map { it.id }.orEmpty(),
        Slot.Canvas to slots.value[Slot.Canvas]?.rows?.map { it.id }.orEmpty(),
        Slot.Looks to slots.value[Slot.Looks]?.rows?.map { it.id }.orEmpty(),
    )

    /** puts a template's wiring and stacks in place, and the orders that live in their own settings */
    fun applyTemplate(template: GraphTemplate) {
        graphStore.apply(template)
        template.orders.forEach { (wire, ids) -> Slot.fromWire(wire)?.let { if (ids.isNotEmpty()) reorder(it, ids) } }
    }

    fun saveTemplate(name: String) = graphStore.saveTemplate(name, currentOrders())

    fun renameTemplate(id: String, name: String) = graphStore.renameTemplate(id, name)

    fun deleteTemplate(id: String) = graphStore.deleteTemplate(id)
}
