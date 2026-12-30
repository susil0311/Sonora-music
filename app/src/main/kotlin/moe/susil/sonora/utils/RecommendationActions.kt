// RecommendationActions.kt

package moe.susil.sonora.utils

import android.content.Context
import moe.susil.sonora.R
import moe.susil.sonora.models.MediaMetadata
import moe.susil.sonora.ui.component.TopToaster

// the two ways to keep something out of your recommendations, each with an undo in its toast, shared by every menu and the player
object RecommendationActions {
    fun dontRecommend(context: Context, songId: String, thumbnail: String?) {
        NotRecommended.add(songId)
        TopToaster.show(
            text = context.getString(R.string.not_recommended_done),
            thumbnail = thumbnail,
            iconRes = R.drawable.thumb_down,
            actionLabel = context.getString(R.string.undo),
            onAction = { NotRecommended.remove(songId) },
        )
    }

    fun blockArtist(context: Context, artist: MediaMetadata.Artist, thumbnail: String?) {
        val added = BlockedArtists.block(listOf(artist))
        TopToaster.show(
            text = context.getString(R.string.block_artist_done, artist.name),
            thumbnail = thumbnail,
            iconRes = R.drawable.block,
            actionLabel = context.getString(R.string.undo),
            onAction = { BlockedArtists.unblock(added) },
        )
    }
}
