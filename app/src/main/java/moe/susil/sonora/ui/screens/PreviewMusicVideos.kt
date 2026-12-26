package moe.susil.sonora.ui.screens

import android.content.Context
import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import moe.susil.sonora.data.YtMusicRepository
import moe.susil.sonora.data.model.Song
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
private val catalogueVideoId = Regex("[A-Za-z0-9_-]{11}")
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

/** Only an exact catalogue video ID in a selected document's name is accepted. */
private fun PreviewMusicVideoFile.catalogueId(): String? {
    if (!uri.startsWith("content://") ||
        name.substringAfterLast('.', "").lowercase(Locale.ROOT) !in videoExtensions
    ) return null
    return name.substringBeforeLast('.').takeIf(catalogueVideoId::matches)
}

internal fun matchPreviewMusicVideoId(
    files: List<PreviewMusicVideoFile>,
    videoId: String,
): PreviewMusicVideoFile? =
    files.filter { it.catalogueId() == videoId }.distinctBy { it.uri }.singleOrNull()

/** Catalogue metadata is not a source of media bytes. Only selected documents can play. */
internal fun previewVideoMetadataMatches(song: Song, candidate: Song): Boolean {
    if (!candidate.isVideo || candidate.isPodcast || !catalogueVideoId.matches(candidate.videoId)) return false
    val title = videoIdentity(song.title.replace(videoLabel, ""))
    val artist = videoIdentity(song.artist)
    return title.isNotEmpty() && artist.isNotEmpty() &&
        title == videoIdentity(candidate.title.replace(videoLabel, "")) &&
        artist == videoIdentity(candidate.artist)
}

internal fun directPreviewMusicVideo(files: List<PreviewMusicVideoFile>, song: Song): PreviewMusicVideoFile? =
    (if (song.isVideo) matchPreviewMusicVideoId(files, song.videoId) else null)
        ?: matchPreviewMusicVideo(files, song.title, song.artist)

/**
 * If the song itself is an already accessible local video, use its existing
 * document URI. Do not assume a downloaded audio rendition is video.
 */
internal suspend fun existingPreviewVideoDocument(context: Context, song: Song): PreviewMusicVideoFile? =
    withContext(Dispatchers.IO) {
        if (!song.isVideo) return@withContext null
        val raw = song.localUri ?: return@withContext null
        try {
            val uri = Uri.parse(raw)
            if (uri.scheme != ContentResolver.SCHEME_CONTENT) return@withContext null
            val resolver = context.contentResolver
            if (resolver.getType(uri)?.startsWith("video/") != true) return@withContext null
            // Check that the existing local media permission is still usable.
            // No reads, copies, or remote stream resolution.
            resolver.openFileDescriptor(uri, "r")?.use { PreviewMusicVideoFile(raw, song.title) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

/**
 * Reuse Sonora's existing Song/Video catalogue matching (and its metadata
 * cache) to find the video ID for a track. A catalogue ID does not give a
 * stream URL: we only return a matching document in the granted library.
 * No catalogue query is needed when there is a direct file match or no
 * ID-named video files in the library.
 */
internal suspend fun resolvePreviewMusicVideo(
    files: List<PreviewMusicVideoFile>,
    song: Song,
    lookup: suspend (Song) -> Song? = {
        YtMusicRepository.cachedVideoVersion(it.videoId) ?: YtMusicRepository.resolveVideo(it)
    },
): PreviewMusicVideoFile? {
    directPreviewMusicVideo(files, song)?.let { return it }
    if (song.isVideo || song.videoId.isBlank() || song.title.isBlank() || song.artist.isBlank() ||
        files.none { it.catalogueId() != null }
    ) return null
    val candidate = try {
        withTimeoutOrNull(4_500L) { lookup(song) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } ?: return null
    if (!previewVideoMetadataMatches(song, candidate)) return null
    return matchPreviewMusicVideoId(files, candidate.videoId)
}

/**
 * Index file names only within the user-selected folder. No broad media
 * permission, copying or extracting media is needed. The document provider
 * handles access to every selected file.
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
