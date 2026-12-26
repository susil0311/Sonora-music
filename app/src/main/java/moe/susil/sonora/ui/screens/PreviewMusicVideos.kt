package moe.susil.sonora.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale

/**
 * Preserve Canvas priority until its lookup settles, or keep a fallback that
 * already rendered rather than changing the picture midway through a reel.
 */
internal fun <T> previewVisualChoice(
    canvas: T?,
    musicVideo: T?,
    canvasLookupComplete: Boolean,
    holdMusicVideo: Boolean,
): T? = if (holdMusicVideo && musicVideo != null) musicVideo
    else canvas ?: musicVideo?.takeIf { canvasLookupComplete }

/** A video in a library the listener explicitly granted Sonora access to. */
internal data class PreviewMusicVideoFile(val uri: String, val name: String)

private val videoExtensions = setOf("mp4", "m4v", "webm", "mkv", "mov", "3gp")
private val videoLabel = Regex(
    """\s*(?:\((?:official music video|official video|music video)\)|\[(?:official music video|official video|music video)\])$""",
    RegexOption.IGNORE_CASE,
)
private val creditSeparator = Regex("""\s+[-–—]\s+""")
private val nonIdentityCharacters = Regex("""[^\p{L}\p{M}\p{N}]+""")

private fun videoIdentity(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT)
        .replace(nonIdentityCharacters, " ")
        .trim()

/**
 * Match exact title and full credited artist against Artist - Title.ext or
 * Title - Artist.ext. Keep Unicode scripts and version labels; never accept
 * title-only, karaoke, instrumental, live or otherwise different variants.
 * If multiple documents match, leave the still cover rather than guess.
 */
internal fun matchPreviewMusicVideo(
    files: List<PreviewMusicVideoFile>,
    title: String,
    artist: String,
): PreviewMusicVideoFile? {
    val wantedTitle = videoIdentity(title)
    val wantedArtist = videoIdentity(artist)
    if (wantedTitle.isEmpty() || wantedArtist.isEmpty()) return null
    return files.asSequence().filter { file ->
        if (!file.uri.startsWith("content://")) return@filter false
        if (file.name.substringAfterLast('.', "").lowercase(Locale.ROOT) !in videoExtensions) return@filter false
        val base = file.name.substringBeforeLast('.').replace(videoLabel, "").trim()
        val credits = creditSeparator.split(base, limit = 2).map(::videoIdentity)
        credits.size == 2 && (
            (credits[0] == wantedArtist && credits[1] == wantedTitle) ||
                (credits[0] == wantedTitle && credits[1] == wantedArtist)
            )
    }.distinctBy { it.uri }.toList().singleOrNull()
}

/**
 * Index file names only within the user-selected folder. No broad media
 * permission, remote search, copying or extracting media is needed.
 * The document provider handles access to every selected file.
 */
internal suspend fun loadPreviewMusicVideos(context: Context, folderUri: String): List<PreviewMusicVideoFile> =
    withContext(Dispatchers.IO) {
        if (folderUri.isBlank()) return@withContext emptyList()
        try {
            val tree = Uri.parse(folderUri)
            val resolver = context.contentResolver
            if (tree.scheme != "content" || !DocumentsContract.isTreeUri(tree) ||
                resolver.persistedUriPermissions.none { it.uri == tree && it.isReadPermission }
            ) return@withContext emptyList()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree),
            )
            val columns = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            val files = ArrayList<PreviewMusicVideoFile>()
            resolver.query(children, columns, null, null, null)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(columns[0])
                val nameColumn = cursor.getColumnIndexOrThrow(columns[1])
                val mimeColumn = cursor.getColumnIndexOrThrow(columns[2])
                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val name = cursor.getString(nameColumn) ?: continue
                    val mime = cursor.getString(mimeColumn).orEmpty()
                    val id = cursor.getString(idColumn) ?: continue
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    if (name.substringAfterLast('.', "").lowercase(Locale.ROOT) !in videoExtensions) continue
                    if (!mime.startsWith("video/") && mime.isNotEmpty() && mime != "application/octet-stream") continue
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    files += PreviewMusicVideoFile(uri.toString(), name)
                }
            }
            files
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Removed/revoked folder or provider offline: the still artwork
            // and independent audio preview remain fully usable.
            emptyList()
        }
    }
