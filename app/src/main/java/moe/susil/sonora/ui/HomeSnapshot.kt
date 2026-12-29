package moe.susil.sonora.ui

import android.util.AtomicFile
import java.io.File
import java.io.DataInputStream
import java.io.DataOutputStream
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.data.model.ShelfLayout

/** One bounded first page in private cache. Never persist cookies or continuation tokens. */
internal class HomeSnapshot(directory: File) {
    private val file = AtomicFile(File(directory, "sonora-home-v1"))
    private val lock = Any()

    fun read(owner: String): List<HomeShelf> = synchronized(lock) {
        runCatching {
            DataInputStream(file.openRead().buffered()).use { input ->
                require(input.readUTF() == owner)
                require(System.currentTimeMillis() - input.readLong() in 0L..604800000L)
                fun optional() = input.readUTF().ifEmpty { null }
                List(input.readInt().also { require(it in 1..20) }) {
                    val title = input.readUTF()
                    val subtitle = input.readUTF()
                    val more = optional()
                    val params = optional()
                    val layout = ShelfLayout.valueOf(input.readUTF())
                    val items = List(input.readInt().also { require(it in 0..24) }) {
                        ShelfItem(input.readUTF(), input.readUTF(), optional(), optional(), optional(), input.readBoolean())
                    }
                    HomeShelf(title, items, subtitle, more, params, layout)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun write(owner: String, shelves: List<HomeShelf>) = synchronized(lock) {
        if (shelves.isEmpty()) return@synchronized
        val stream = runCatching { file.startWrite() }.getOrNull() ?: return@synchronized
        try {
            val output = DataOutputStream(stream.buffered())
            output.writeUTF(owner)
            output.writeLong(System.currentTimeMillis())
            val first = shelves.take(20)
            output.writeInt(first.size)
            for (shelf in first) {
                with(output) {
                    writeUTF(shelf.title)
                    writeUTF(shelf.subtitle)
                    writeUTF(shelf.moreBrowseId.orEmpty())
                    writeUTF(shelf.moreParams.orEmpty())
                    writeUTF(shelf.layout.name)
                    val cards = shelf.items.take(24)
                    writeInt(cards.size)
                    for (card in cards) {
                        writeUTF(card.title)
                        writeUTF(card.subtitle)
                        writeUTF(card.thumbnailUrl.orEmpty())
                        writeUTF(card.videoId.orEmpty())
                        writeUTF(card.browseId.orEmpty())
                        writeBoolean(card.isVideo)
                    }
                }
            }
            output.flush()
            file.finishWrite(stream)
        } catch (_: Exception) {
            file.failWrite(stream)
        }
    }
}
