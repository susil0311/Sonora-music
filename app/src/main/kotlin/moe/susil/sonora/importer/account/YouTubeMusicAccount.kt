// YouTubeMusicAccount.kt

package moe.susil.sonora.importer.account

import moe.susil.sonora.App
import moe.susil.sonora.R
import moe.susil.sonora.importer.ImportedTrack
import moe.susil.sonora.importer.toImportedTrack
import moe.susil.sonora.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import moe.susil.sonora.backend.completed

private const val LIKED_ID = "LM"

/** Uses the app's own YouTube sign-in; songs keep their exact ids, so nothing is searched. */
class YouTubeMusicLibrary(
    override val accountName: String?,
    override val accountPhotoUrl: String? = null,
) : AccountLibrary {

    override suspend fun playlists(): List<RemotePlaylist> {
        val page = CatalogBackend.library("FEmusic_liked_playlists").completed().getOrElse {
            throw AccountImportException(App.string(R.string.s3_account_ytm_playlists_failed))
        }
        val result = mutableListOf(
            RemotePlaylist(LIKED_ID, App.string(R.string.s3_account_liked_music), null, isLiked = true),
        )
        page.items.filterIsInstance<PlaylistItem>()
            // LM is listed above; SE is the "Episodes for later" podcast list
            .filterNot { it.id == LIKED_ID || it.id == "SE" }
            .forEach { playlist ->
                result += RemotePlaylist(
                    id = playlist.id,
                    name = playlist.title,
                    trackCount = playlist.songCountText?.let { Regex("""\d[\d,.]*""").find(it)?.value?.filter(Char::isDigit)?.toIntOrNull() },
                    subtitle = playlist.author?.name,
                    coverUrl = playlist.thumbnail,
                )
            }
        return result
    }

    override suspend fun tracks(playlist: RemotePlaylist): List<ImportedTrack> {
        val page = CatalogBackend.playlist(playlist.id).completed().getOrElse {
            throw AccountImportException(App.string(R.string.s3_account_ytm_playlist_open_failed, playlist.name))
        }
        return page.songs.map { it.toImportedTrack() }
    }
}
