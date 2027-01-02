package com.mochyy.mochymusic.db

import androidx.sqlite.db.SupportSQLiteQuery
import com.mochyy.mochymusic.constants.AlbumSortType
import com.mochyy.mochymusic.constants.ArtistSongSortType
import com.mochyy.mochymusic.constants.ArtistSortType
import com.mochyy.mochymusic.constants.PlaylistSortType
import com.mochyy.mochymusic.constants.SongSortType
import com.mochyy.mochymusic.db.daos.SpeedDialDao
import com.mochyy.mochymusic.db.entities.AlbumArtistMap
import com.mochyy.mochymusic.db.entities.AlbumEntity
import com.mochyy.mochymusic.db.entities.ArtistEntity
import com.mochyy.mochymusic.db.entities.Event
import com.mochyy.mochymusic.db.entities.FormatEntity
import com.mochyy.mochymusic.db.entities.ImportSession
import com.mochyy.mochymusic.db.entities.ImportSessionSong
import com.mochyy.mochymusic.db.entities.ImportedPlaylist
import com.mochyy.mochymusic.db.entities.ImportedPlaylistTrack
import com.mochyy.mochymusic.db.entities.ImportedSong
import com.mochyy.mochymusic.db.entities.LyricsEntity
import com.mochyy.mochymusic.db.entities.PlayCountEntity
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.PlaylistEntity
import com.mochyy.mochymusic.db.entities.PlaylistEvent
import com.mochyy.mochymusic.db.entities.PlaylistSongMap
import com.mochyy.mochymusic.db.entities.PlaylistTransition
import com.mochyy.mochymusic.db.entities.RecognitionHistory
import com.mochyy.mochymusic.db.entities.RelatedSongMap
import com.mochyy.mochymusic.db.entities.SearchHistory
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.db.entities.SongAlbumMap
import com.mochyy.mochymusic.db.entities.SongArtistMap
import com.mochyy.mochymusic.db.entities.SongEdit
import com.mochyy.mochymusic.db.entities.SongEntity
import com.mochyy.mochymusic.db.entities.SpeedDialItem
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.module.catalog.AlbumPage
import com.mochyy.mochymusic.module.catalog.ArtistPage
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import java.time.LocalDateTime

// Direct calls keep Room's generated implementations and default transactions intact.
// Forward every new DAO operation here, including methods with default bodies.
// Observe a new room on a switch, but bind each one-shot operation to just one room.
internal class SwitchingDatabaseDao(private val route: LibraryRoute<InternalDatabase, DatabaseDao>) : DatabaseDao {
    override fun profileWeek(start: LocalDateTime, end: LocalDateTime) =
        route.observe { it.profileWeek(start, end) }
    override fun songsByRowIdAsc() =
        route.observe { it.songsByRowIdAsc() }
    override fun songsByCreateDateAsc() =
        route.observe { it.songsByCreateDateAsc() }
    override fun songsByNameAsc() =
        route.observe { it.songsByNameAsc() }
    override fun songsByPlayTimeAsc() =
        route.observe { it.songsByPlayTimeAsc() }
    override fun songs(sortType: SongSortType, descending: Boolean) =
        route.observe { it.songs(sortType, descending) }
    override fun localSongsByRowIdAsc() =
        route.observe { it.localSongsByRowIdAsc() }
    override fun localSongsByCreateDateAsc() =
        route.observe { it.localSongsByCreateDateAsc() }
    override fun localSongsByNameAsc() =
        route.observe { it.localSongsByNameAsc() }
    override fun localSongsByPlayTimeAsc() =
        route.observe { it.localSongsByPlayTimeAsc() }
    override fun localSongs(sortType: SongSortType, descending: Boolean) =
        route.observe { it.localSongs(sortType, descending) }
    override fun likedSongsByRowIdAsc() =
        route.observe { it.likedSongsByRowIdAsc() }
    override fun likedSongsByCreateDateAsc() =
        route.observe { it.likedSongsByCreateDateAsc() }
    override suspend fun recentLikedSongs(limit: Int) =
        route.current.recentLikedSongs(limit)
    override suspend fun randomLikedSongs(limit: Int) =
        route.current.randomLikedSongs(limit)
    override fun likedSongsByNameAsc() =
        route.observe { it.likedSongsByNameAsc() }
    override fun likedSongsByPlayTimeAsc() =
        route.observe { it.likedSongsByPlayTimeAsc() }
    override fun likedSongs(sortType: SongSortType, descending: Boolean) =
        route.observe { it.likedSongs(sortType, descending) }
    override fun likedSongsCount() =
        route.observe { it.likedSongsCount() }
    override fun albumSongs(albumId: String) =
        route.observe { it.albumSongs(albumId) }
    override fun playlistSongs(playlistId: String) =
        route.observe { it.playlistSongs(playlistId) }
    override fun playlistSongsBlocking(playlistId: String) =
        route.current.playlistSongsBlocking(playlistId)
    override suspend fun playlistIdsContainingSongs(songIds: List<String>) =
        route.current.playlistIdsContainingSongs(songIds)
    override fun artistSongsByCreateDateAsc(artistId: String) =
        route.observe { it.artistSongsByCreateDateAsc(artistId) }
    override fun artistSongsByNameAsc(artistId: String) =
        route.observe { it.artistSongsByNameAsc(artistId) }
    override fun artistSongsByPlayTimeAsc(artistId: String) =
        route.observe { it.artistSongsByPlayTimeAsc(artistId) }
    override fun artistSongs(artistId: String, sortType: ArtistSongSortType, descending: Boolean, fromTimeStamp: Long?, toTimeStamp: Long?, limit: Int) =
        route.observe { it.artistSongs(artistId, sortType, descending, fromTimeStamp, toTimeStamp, limit) }
    override fun totalListeningTimeMs() =
        route.observe { it.totalListeningTimeMs() }
    override suspend fun listeningTimeSinceMs(from: LocalDateTime) =
        route.current.listeningTimeSinceMs(from)
    override suspend fun listeningTimeBetweenMs(from: LocalDateTime, to: LocalDateTime) =
        route.current.listeningTimeBetweenMs(from, to)
    override fun mostPlayedSongsByArtist(artistId: String, fromTimeStamp: Long, toTimeStamp: Long) =
        route.observe { it.mostPlayedSongsByArtist(artistId, fromTimeStamp, toTimeStamp) }
    override fun artistSongsPreview(artistId: String, previewSize: Int) =
        route.observe { it.artistSongsPreview(artistId, previewSize) }
    override fun quickPicks(now: Long) =
        route.observe { it.quickPicks(now) }
    override fun getRecommendationAlbum(now: Long, limit: Int, offset: Int) =
        route.observe { it.getRecommendationAlbum(now, limit, offset) }
    override fun mostPlayedSongsStats(fromTimeStamp: Long, limit: Int, offset: Int, toTimeStamp: Long?) =
        route.observe { it.mostPlayedSongsStats(fromTimeStamp, limit, offset, toTimeStamp) }
    override fun mostPlayedSongs(fromTimeStamp: Long, limit: Int, offset: Int, toTimeStamp: Long?) =
        route.observe { it.mostPlayedSongs(fromTimeStamp, limit, offset, toTimeStamp) }
    override fun mostPlayedArtists(fromTimeStamp: Long, limit: Int, offset: Int, toTimeStamp: Long?) =
        route.observe { it.mostPlayedArtists(fromTimeStamp, limit, offset, toTimeStamp) }
    override fun mostPlayedAlbums(fromTimeStamp: Long, limit: Int, offset: Int, toTimeStamp: Long?) =
        route.observe { it.mostPlayedAlbums(fromTimeStamp, limit, offset, toTimeStamp) }
    override fun mostPlayedPlaylists(fromTimeStamp: Long, limit: Int, offset: Int, toTimeStamp: Long?) =
        route.observe { it.mostPlayedPlaylists(fromTimeStamp, limit, offset, toTimeStamp) }
    override fun recentlyPlayedSongs(limit: Int) =
        route.observe { it.recentlyPlayedSongs(limit) }
    override fun recentlyPlayedAlbums(limit: Int) =
        route.observe { it.recentlyPlayedAlbums(limit) }
    override fun recentlyPlayedPlaylists(limit: Int) =
        route.observe { it.recentlyPlayedPlaylists(limit) }
    override fun getTotalPlayTimeInRange(fromTimeStamp: Long, toTimeStamp: Long) =
        route.observe { it.getTotalPlayTimeInRange(fromTimeStamp, toTimeStamp) }
    override fun getUniqueSongCountInRange(fromTimeStamp: Long, toTimeStamp: Long) =
        route.observe { it.getUniqueSongCountInRange(fromTimeStamp, toTimeStamp) }
    override fun getUniqueArtistCountInRange(fromTimeStamp: Long, toTimeStamp: Long) =
        route.observe { it.getUniqueArtistCountInRange(fromTimeStamp, toTimeStamp) }
    override fun getUniqueAlbumCountInRange(fromTimeStamp: Long, toTimeStamp: Long) =
        route.observe { it.getUniqueAlbumCountInRange(fromTimeStamp, toTimeStamp) }
    override fun artistAlbumsPreview(artistId: String, previewSize: Int) =
        route.observe { it.artistAlbumsPreview(artistId, previewSize) }
    override fun getLifetimePlayCount(songId: String?) =
        route.observe { it.getLifetimePlayCount(songId) }
    override fun getPlayCountByYear(songId: String?, year: Int) =
        route.observe { it.getPlayCountByYear(songId, year) }
    override fun getPlayCountByMonth(songId: String?, year: Int, month: Int) =
        route.observe { it.getPlayCountByMonth(songId, year, month) }
    override fun forgottenFavorites(now: Long) =
        route.observe { it.forgottenFavorites(now) }
    override fun recommendedAlbum(now: Long, limit: Int, offset: Int) =
        route.observe { it.recommendedAlbum(now, limit, offset) }
    override fun song(songId: String?) =
        route.observe { it.song(songId) }
    override suspend fun getSongById(songId: String) =
        route.current.getSongById(songId)
    override fun getSongByIdBlocking(songId: String) =
        route.current.getSongByIdBlocking(songId)
    override suspend fun getSongsByIds(songIds: List<String>) =
        route.current.getSongsByIds(songIds)
    override fun unlikedSongEntities(songIds: List<String>) =
        route.current.unlikedSongEntities(songIds)
    override fun songsByIds(songIds: List<String>) =
        route.observe { it.songsByIds(songIds) }
    override fun songArtistMap(songId: String) =
        route.current.songArtistMap(songId)
    override fun allSongs() =
        route.observe { it.allSongs() }
    override fun allArtistsByPlayTime() =
        route.observe { it.allArtistsByPlayTime() }
    override suspend fun getSetVideoId(videoId: String) =
        route.current.getSetVideoId(videoId)
    override fun format(id: String?) =
        route.observe { it.format(id) }
    override fun formatBlocking(id: String?) =
        route.current.formatBlocking(id)
    override fun lyrics(id: String?) =
        route.observe { it.lyrics(id) }
    override fun artistsByCreateDateAsc() =
        route.observe { it.artistsByCreateDateAsc() }
    override fun artistsByNameAsc() =
        route.observe { it.artistsByNameAsc() }
    override fun artistsBySongCountAsc() =
        route.observe { it.artistsBySongCountAsc() }
    override fun artistsByPlayTimeAsc() =
        route.observe { it.artistsByPlayTimeAsc() }
    override fun artistsBookmarkedByCreateDateAsc() =
        route.observe { it.artistsBookmarkedByCreateDateAsc() }
    override fun artistsBookmarkedByNameAsc() =
        route.observe { it.artistsBookmarkedByNameAsc() }
    override fun artistsBookmarkedBySongCountAsc() =
        route.observe { it.artistsBookmarkedBySongCountAsc() }
    override fun artistsBookmarkedByPlayTimeAsc() =
        route.observe { it.artistsBookmarkedByPlayTimeAsc() }
    override fun artists(sortType: ArtistSortType, descending: Boolean) =
        route.observe { it.artists(sortType, descending) }
    override fun artistsBookmarked(sortType: ArtistSortType, descending: Boolean) =
        route.observe { it.artistsBookmarked(sortType, descending) }
    override fun artist(id: String) =
        route.observe { it.artist(id) }
    override fun albumsByCreateDateAsc() =
        route.observe { it.albumsByCreateDateAsc() }
    override fun albumsByNameAsc() =
        route.observe { it.albumsByNameAsc() }
    override fun albumsByYearAsc() =
        route.observe { it.albumsByYearAsc() }
    override fun albumsBySongCountAsc() =
        route.observe { it.albumsBySongCountAsc() }
    override fun albumsByLengthAsc() =
        route.observe { it.albumsByLengthAsc() }
    override fun albumsByPlayTimeAsc() =
        route.observe { it.albumsByPlayTimeAsc() }
    override fun albumsLikedByCreateDateAsc() =
        route.observe { it.albumsLikedByCreateDateAsc() }
    override fun albumsLikedByNameAsc() =
        route.observe { it.albumsLikedByNameAsc() }
    override fun albumsLikedByYearAsc() =
        route.observe { it.albumsLikedByYearAsc() }
    override fun albumsLikedBySongCountAsc() =
        route.observe { it.albumsLikedBySongCountAsc() }
    override fun albumsLikedByLengthAsc() =
        route.observe { it.albumsLikedByLengthAsc() }
    override fun albumsLikedByPlayTimeAsc() =
        route.observe { it.albumsLikedByPlayTimeAsc() }
    override fun albumsUploadedByCreateDateAsc() =
        route.observe { it.albumsUploadedByCreateDateAsc() }
    override fun albumsUploadedByNameAsc() =
        route.observe { it.albumsUploadedByNameAsc() }
    override fun albumsUploadedByYearAsc() =
        route.observe { it.albumsUploadedByYearAsc() }
    override fun albumsUploadedBySongCountAsc() =
        route.observe { it.albumsUploadedBySongCountAsc() }
    override fun albumsUploadedByLengthAsc() =
        route.observe { it.albumsUploadedByLengthAsc() }
    override fun albumsUploadedByPlayTimeAsc() =
        route.observe { it.albumsUploadedByPlayTimeAsc() }
    override fun albums(sortType: AlbumSortType, descending: Boolean) =
        route.observe { it.albums(sortType, descending) }
    override fun albumsLiked(sortType: AlbumSortType, descending: Boolean) =
        route.observe { it.albumsLiked(sortType, descending) }
    override fun albumsUploaded(sortType: AlbumSortType, descending: Boolean) =
        route.observe { it.albumsUploaded(sortType, descending) }
    override fun album(id: String) =
        route.observe { it.album(id) }
    override fun albumSongRows(albumId: String) =
        route.observe { it.albumSongRows(albumId) }
    override fun albumWithSongs(albumId: String) =
        route.observe { it.albumWithSongs(albumId) }
    override fun albumArtistMaps(albumId: String) =
        route.current.albumArtistMaps(albumId)
    override fun albumsFromLibrarySongs(withLiked: Boolean) =
        route.observe { it.albumsFromLibrarySongs(withLiked) }
    override fun librarySongCount() =
        route.observe { it.librarySongCount() }
    override fun allSongCount() =
        route.observe { it.allSongCount() }
    override fun playlistCount() =
        route.observe { it.playlistCount() }
    override fun addMissingAlbumRows(now: LocalDateTime) =
        route.current.addMissingAlbumRows(now)
    override fun addMissingAlbumArtists() =
        route.current.addMissingAlbumArtists()
    override fun addMissingLibraryAlbums() =
        route.current.addMissingLibraryAlbums()
    override fun setSongAlbum(songId: String, albumId: String) =
        route.current.setSongAlbum(songId, albumId)
    override fun refreshLocalAlbum(albumId: String, thumbnailUrl: String?, year: Int?) =
        route.current.refreshLocalAlbum(albumId, thumbnailUrl, year)
    override suspend fun localSongsWithoutAlbum() =
        route.current.localSongsWithoutAlbum()
    override suspend fun localSongsWithoutGenre() =
        route.current.localSongsWithoutGenre()
    override fun setSongGenre(songId: String, genre: String) =
        route.current.setSongGenre(songId, genre)
    override suspend fun localSongsWithoutFolder() =
        route.current.localSongsWithoutFolder()
    override fun setLocalFolder(songId: String, folder: String) =
        route.current.setLocalFolder(songId, folder)
    override suspend fun songAlbumMaps(songIds: List<String>) =
        route.current.songAlbumMaps(songIds)
    override fun songsForGenres() =
        route.observe { it.songsForGenres() }
    override fun playlistsByCreateDateAsc() =
        route.observe { it.playlistsByCreateDateAsc() }
    override fun playlistsByUpdatedDateAsc() =
        route.observe { it.playlistsByUpdatedDateAsc() }
    override fun playlistsByNameAsc() =
        route.observe { it.playlistsByNameAsc() }
    override fun editablePlaylistsByNameAsc() =
        route.observe { it.editablePlaylistsByNameAsc() }
    override fun playlistsBySongCountAsc() =
        route.observe { it.playlistsBySongCountAsc() }
    override fun playlists(sortType: PlaylistSortType, descending: Boolean) =
        route.observe { it.playlists(sortType, descending) }
    override fun playlist(playlistId: String) =
        route.observe { it.playlist(playlistId) }
    override fun playlistEntity(playlistId: String) =
        route.current.playlistEntity(playlistId)
    override fun lastPlaylistEntryId(playlistId: String) =
        route.current.lastPlaylistEntryId(playlistId)
    override fun playlistSongIdsAfter(playlistId: String, afterEntryId: Long) =
        route.observe { it.playlistSongIdsAfter(playlistId, afterEntryId) }
    override fun likedSongIdsSince(since: Long) =
        route.observe { it.likedSongIdsSince(since) }
    override fun replacePlaylistCover(playlistId: String, expected: String?, thumbnailUrl: String) =
        route.current.replacePlaylistCover(playlistId, expected, thumbnailUrl)
    override fun editablePlaylistsByCreateDateAsc() =
        route.observe { it.editablePlaylistsByCreateDateAsc() }
    override fun playlistByBrowseId(browseId: String) =
        route.observe { it.playlistByBrowseId(browseId) }
    override fun checkInPlaylist(playlistId: String, songId: String) =
        route.current.checkInPlaylist(playlistId, songId)
    override fun playlistSongIds(playlistId: String) =
        route.observe { it.playlistSongIds(playlistId) }
    override fun playlistDuplicates(playlistId: String, songIds: List<String>) =
        route.current.playlistDuplicates(playlistId, songIds)
    override fun removeAddedSongs(playlistId: String, songIds: List<String>, fromPosition: Int) =
        route.current.removeAddedSongs(playlistId, songIds, fromPosition)
    override fun shiftPlaylistPositions(playlistId: String, by: Int) =
        route.current.shiftPlaylistPositions(playlistId, by)
    override fun addSongsToPlaylistTop(playlist: Playlist, songIds: List<String>) =
        route.current.addSongsToPlaylistTop(playlist, songIds)
    override fun addSongToPlaylist(playlist: Playlist, songIds: List<String>) =
        route.current.addSongToPlaylist(playlist, songIds)
    override fun downloadedSongs(sortType: SongSortType, descending: Boolean) =
        route.observe { it.downloadedSongs(sortType, descending) }
    override fun downloadedSongsByCreateDateAsc() =
        route.observe { it.downloadedSongsByCreateDateAsc() }
    override fun downloadedSongsByNameAsc() =
        route.observe { it.downloadedSongsByNameAsc() }
    override fun downloadedSongsByPlayTimeAsc() =
        route.observe { it.downloadedSongsByPlayTimeAsc() }
    override fun updateDownloadedInfo(songId: String, downloaded: Boolean, date: LocalDateTime?) =
        route.current.updateDownloadedInfo(songId, downloaded, date)
    override fun markDownloaded(songId: String, date: LocalDateTime) =
        route.current.markDownloaded(songId, date)
    override fun uploadedSongsByCreateDateAsc() =
        route.observe { it.uploadedSongsByCreateDateAsc() }
    override fun uploadedSongsByNameAsc() =
        route.observe { it.uploadedSongsByNameAsc() }
    override fun uploadedSongsByPlayTimeAsc() =
        route.observe { it.uploadedSongsByPlayTimeAsc() }
    override fun uploadedSongsByRowIdAsc() =
        route.observe { it.uploadedSongsByRowIdAsc() }
    override fun uploadedSongs(sortType: SongSortType, descending: Boolean) =
        route.observe { it.uploadedSongs(sortType, descending) }
    override fun searchSongs(query: String, previewSize: Int) =
        route.observe { it.searchSongs(query, previewSize) }
    override fun searchArtists(query: String, previewSize: Int) =
        route.observe { it.searchArtists(query, previewSize) }
    override fun searchAlbums(query: String, previewSize: Int) =
        route.observe { it.searchAlbums(query, previewSize) }
    override fun searchPlaylists(query: String, previewSize: Int) =
        route.observe { it.searchPlaylists(query, previewSize) }
    override fun events() =
        route.observe { it.events() }
    override suspend fun eventsSince(fromTimeStamp: Long) =
        route.current.eventsSince(fromTimeStamp)
    override fun recentEvents(limit: Int) =
        route.observe { it.recentEvents(limit) }
    override fun firstEvent() =
        route.observe { it.firstEvent() }
    override fun eventCount() =
        route.observe { it.eventCount() }
    override suspend fun allPlayedSongIds() =
        route.current.allPlayedSongIds()
    override suspend fun recapEvents(fromTimeStamp: Long, toTimeStamp: Long) =
        route.current.recapEvents(fromTimeStamp, toTimeStamp)
    override suspend fun songsPlayedBefore(songIds: List<String>, beforeTimeStamp: Long) =
        route.current.songsPlayedBefore(songIds, beforeTimeStamp)
    override suspend fun listeningTotal(fromTimeStamp: Long, toTimeStamp: Long) =
        route.current.listeningTotal(fromTimeStamp, toTimeStamp)
    override suspend fun firstEventTimestamp() =
        route.current.firstEventTimestamp()
    override suspend fun firstEventTimestampForArtist(normalizedArtistName: String) =
        route.current.firstEventTimestampForArtist(normalizedArtistName)
    override fun clearListenHistory() =
        route.current.clearListenHistory()
    override fun searchHistory(query: String) =
        route.observe { it.searchHistory(query) }
    override fun clearSearchHistory() =
        route.current.clearSearchHistory()
    override fun recognitionHistory() =
        route.observe { it.recognitionHistory() }
    override fun recognitionHistoryById(id: Long) =
        route.observe { it.recognitionHistoryById(id) }
    override fun searchRecognitionHistory(query: String) =
        route.observe { it.searchRecognitionHistory(query) }
    override fun clearRecognitionHistory() =
        route.current.clearRecognitionHistory()
    override fun deleteRecognitionHistoryById(id: Long) =
        route.current.deleteRecognitionHistoryById(id)
    override fun updateRecognitionHistoryLiked(id: Long, liked: Boolean) =
        route.current.updateRecognitionHistoryLiked(id, liked)
    override fun insert(recognitionHistory: RecognitionHistory) =
        route.current.insert(recognitionHistory)
    override fun delete(recognitionHistory: RecognitionHistory) =
        route.current.delete(recognitionHistory)
    override fun incrementTotalPlayTime(songId: String, playTime: Long) =
        route.current.incrementTotalPlayTime(songId, playTime)
    override fun incrementPlayCount(songId: String, year: Int, month: Int) =
        route.current.incrementPlayCount(songId, year, month)
    override fun incrementPlayCount(songId: String) =
        route.current.incrementPlayCount(songId)
    override fun inLibrary(songId: String, inLibrary: LocalDateTime?) =
        route.current.inLibrary(songId, inLibrary)
    override fun addLibraryTokens(songId: String, libraryAddToken: String?, libraryRemoveToken: String?) =
        route.current.addLibraryTokens(songId, libraryAddToken, libraryRemoveToken)
    override fun hasRelatedSongs(songId: String) =
        route.current.hasRelatedSongs(songId)
    override fun getRelatedSongs(songId: String) =
        route.observe { it.getRelatedSongs(songId) }
    override fun relatedSongs(songId: String) =
        route.current.relatedSongs(songId)
    override fun move(playlistId: String, fromPosition: Int, toPosition: Int) =
        route.current.move(playlistId, fromPosition, toPosition)
    override fun clearPlaylist(playlistId: String) =
        route.current.clearPlaylist(playlistId)
    override fun sharedPlaylists() =
        route.observe { it.sharedPlaylists() }
    override fun playlistByRemoteId(remoteId: String) =
        route.current.playlistByRemoteId(remoteId)
    override fun songMapsFlow(playlistId: String) =
        route.observe { it.songMapsFlow(playlistId) }
    override fun setRemoteEntry(rowId: Int, entryId: String, pos: String?, addedBy: String?) =
        route.current.setRemoteEntry(rowId, entryId, pos, addedBy)
    override fun shiftPositionsFrom(playlistId: String, from: Int) =
        route.current.shiftPositionsFrom(playlistId, from)
    override fun closePositionGap(playlistId: String, after: Int) =
        route.current.closePositionGap(playlistId, after)
    override fun artistByName(name: String) =
        route.current.artistByName(name)
    override fun getArtistById(id: String) =
        route.current.getArtistById(id)
    override fun insert(song: SongEntity) =
        route.current.insert(song)
    override fun insert(artist: ArtistEntity) =
        route.current.insert(artist)
    override fun insert(album: AlbumEntity) =
        route.current.insert(album)
    override fun insert(playlist: PlaylistEntity) =
        route.current.insert(playlist)
    override fun insert(map: SongArtistMap) =
        route.current.insert(map)
    override fun insert(map: SongAlbumMap) =
        route.current.insert(map)
    override fun insert(map: AlbumArtistMap) =
        route.current.insert(map)
    override fun insert(map: PlaylistSongMap) =
        route.current.insert(map)
    override fun insert(searchHistory: SearchHistory) =
        route.current.insert(searchHistory)
    override fun insert(event: Event) =
        route.current.insert(event)
    override fun insert(event: PlaylistEvent) =
        route.current.insert(event)
    override fun insert(map: RelatedSongMap) =
        route.current.insert(map)
    override fun insert(playCountEntity: PlayCountEntity) =
        route.current.insert(playCountEntity)
    override fun unlinkTimestampArtists() =
        route.current.unlinkTimestampArtists()
    override fun deleteTimestampArtists() =
        route.current.deleteTimestampArtists()
    override fun purgeTimestampArtists() =
        route.current.purgeTimestampArtists()
    override fun clearFetchedLyrics(keepProviders: List<String>) =
        route.current.clearFetchedLyrics(keepProviders)
    override fun clearLyricsMisses(notFound: String) =
        route.current.clearLyricsMisses(notFound)
    override fun insert(mediaMetadata: MediaMetadata, block: (SongEntity) -> SongEntity) =
        route.current.insert(mediaMetadata, block)
    override fun insert(albumPage: AlbumPage) =
        route.current.insert(albumPage)
    override fun update(song: Song, fetched: MediaMetadata) =
        route.current.update(song, fetched)
    override fun update(song: SongEntity) =
        route.current.update(song)
    override fun updateLyricsOffset(songId: String, offsetMs: Int) =
        route.current.updateLyricsOffset(songId, offsetMs)
    override fun songEdit(songId: String?) =
        route.observe { it.songEdit(songId) }
    override fun songEditBlocking(songId: String) =
        route.current.songEditBlocking(songId)
    override fun songEdits() =
        route.observe { it.songEdits() }
    override fun upsert(edit: SongEdit) =
        route.current.upsert(edit)
    override fun playlistTransitions(playlistId: String) =
        route.observe { it.playlistTransitions(playlistId) }
    override fun playlistTransitionBlocking(playlistId: String, fromSongId: String, toSongId: String) =
        route.current.playlistTransitionBlocking(playlistId, fromSongId, toSongId)
    override fun playlistEntityBlocking(playlistId: String) =
        route.current.playlistEntityBlocking(playlistId)
    override fun upsert(transition: PlaylistTransition) =
        route.current.upsert(transition)
    override fun deletePlaylistTransition(playlistId: String, fromSongId: String, toSongId: String) =
        route.current.deletePlaylistTransition(playlistId, fromSongId, toSongId)
    override fun clearPlaylistTransitions(playlistId: String) =
        route.current.clearPlaylistTransitions(playlistId)
    override fun setPlaylistMixItEnabled(playlistId: String, enabled: Boolean) =
        route.current.setPlaylistMixItEnabled(playlistId, enabled)
    override fun setPlaylistMixItFallback(playlistId: String, fallback: String?) =
        route.current.setPlaylistMixItFallback(playlistId, fallback)
    override fun insert(imported: ImportedSong) =
        route.current.insert(imported)
    override fun importedSourceCounts() =
        route.observe { it.importedSourceCounts() }
    override fun importedCovers(source: String) =
        route.observe { it.importedCovers(source) }
    override fun importedSongsByNameAsc(source: String) =
        route.observe { it.importedSongsByNameAsc(source) }
    override fun importedAlbumRows() =
        route.observe { it.importedAlbumRows() }
    override fun importedAlbums(source: String) =
        route.observe { it.importedAlbums(source) }
    override fun importedSongIds() =
        route.current.importedSongIds()
    override fun importedSongIdsExcept(source: String) =
        route.current.importedSongIdsExcept(source)
    override fun importSourcesOf(songId: String) =
        route.current.importSourcesOf(songId)
    override fun deleteImportedSong(songId: String, source: String) =
        route.current.deleteImportedSong(songId, source)
    override fun insert(session: ImportSession) =
        route.current.insert(session)
    override fun insert(row: ImportSessionSong) =
        route.current.insert(row)
    override fun markLikedByImport(sessionId: Long, songId: String) =
        route.current.markLikedByImport(sessionId, songId)
    override fun likesFromImports() =
        route.current.likesFromImports()
    override fun importSessions(source: String) =
        route.current.importSessions(source)
    override fun importSessionsExcept(excluded: String) =
        route.current.importSessionsExcept(excluded)
    override fun importSessionSongs(sessionId: Long) =
        route.current.importSessionSongs(sessionId)
    override fun importSessionSongIds() =
        route.current.importSessionSongIds()
    override fun otherSessionsWithSong(songId: String, sessionId: Long) =
        route.current.otherSessionsWithSong(songId, sessionId)
    override fun otherSessionsFromSource(songId: String, source: String, sessionId: Long) =
        route.current.otherSessionsFromSource(songId, source, sessionId)
    override fun deleteImportSessionSongs(sessionId: Long) =
        route.current.deleteImportSessionSongs(sessionId)
    override fun deleteImportSessionSong(songId: String) =
        route.current.deleteImportSessionSong(songId)
    override fun deleteImportSessionSong(songId: String, source: String) =
        route.current.deleteImportSessionSong(songId, source)
    override fun deleteImportSession(sessionId: Long) =
        route.current.deleteImportSession(sessionId)
    override fun importSessionExists(sessionId: Long) =
        route.current.importSessionExists(sessionId)
    override fun deleteImportSessionIfEmpty(sessionId: Long) =
        route.current.deleteImportSessionIfEmpty(sessionId)
    override fun insert(playlist: ImportedPlaylist) =
        route.current.insert(playlist)
    override fun importedPlaylists() =
        route.observe { it.importedPlaylists() }
    override fun importedPlaylist(playlistId: String) =
        route.observe { it.importedPlaylist(playlistId) }
    override fun getImportedPlaylist(playlistId: String) =
        route.current.getImportedPlaylist(playlistId)
    override fun importedPlaylistByRemoteId(source: String, remoteId: String) =
        route.current.importedPlaylistByRemoteId(source, remoteId)
    override fun updateImportedPlaylistOrigin(playlistId: String, remoteId: String?, remoteUrl: String?, syncedAt: LocalDateTime, authorName: String?, authorAvatarUrl: String?, authorUrl: String?) =
        route.current.updateImportedPlaylistOrigin(playlistId, remoteId, remoteUrl, syncedAt, authorName, authorAvatarUrl, authorUrl)
    override fun importedPlaylistTrackKeys(playlistId: String) =
        route.current.importedPlaylistTrackKeys(playlistId)
    override fun importedPlaylistTrackCount(playlistId: String) =
        route.current.importedPlaylistTrackCount(playlistId)
    override fun insertImportedPlaylistTracks(tracks: List<ImportedPlaylistTrack>) =
        route.current.insertImportedPlaylistTracks(tracks)
    override fun importSessionPlaylistIds(sessionId: Long) =
        route.current.importSessionPlaylistIds(sessionId)
    override fun deleteImportedPlaylistRow(playlistId: String) =
        route.current.deleteImportedPlaylistRow(playlistId)
    override fun deleteImportedPlaylistTracks(playlistId: String) =
        route.current.deleteImportedPlaylistTracks(playlistId)
    override fun deleteImportedPlaylist(playlistId: String) =
        route.current.deleteImportedPlaylist(playlistId)
    override fun localUris() =
        route.current.localUris()
    override fun thumbnailUsers(url: String) =
        route.current.thumbnailUsers(url)
    override fun forgetSongCovers(prefix: String) =
        route.current.forgetSongCovers(prefix)
    override fun forgetAlbumCovers(prefix: String) =
        route.current.forgetAlbumCovers(prefix)
    override fun forgetPlaylistCovers(prefix: String) =
        route.current.forgetPlaylistCovers(prefix)
    override fun forgetArtistCovers(prefix: String) =
        route.current.forgetArtistCovers(prefix)
    override fun artistUses(artistId: String) =
        route.current.artistUses(artistId)
    override fun deleteFormat(songId: String) =
        route.current.deleteFormat(songId)
    override fun deleteLyrics(songId: String) =
        route.current.deleteLyrics(songId)
    override fun likedImportSources() =
        route.observe { it.likedImportSources() }
    override fun likedCovers() =
        route.observe { it.likedCovers() }
    override fun update(artist: ArtistEntity) =
        route.current.update(artist)
    override fun update(album: AlbumEntity) =
        route.current.update(album)
    override fun update(playlist: PlaylistEntity) =
        route.current.update(playlist)
    override fun update(map: PlaylistSongMap) =
        route.current.update(map)
    override fun update(artist: ArtistEntity, artistPage: ArtistPage, preferredThumbnailUrl: String?) =
        route.current.update(artist, artistPage, preferredThumbnailUrl)
    override fun update(album: AlbumEntity, albumPage: AlbumPage, artists: List<ArtistEntity>?) =
        route.current.update(album, albumPage, artists)
    override fun update(playlistEntity: PlaylistEntity, playlistItem: PlaylistItem) =
        route.current.update(playlistEntity, playlistItem)
    override fun upsert(map: SongAlbumMap) =
        route.current.upsert(map)
    override fun upsert(lyrics: LyricsEntity) =
        route.current.upsert(lyrics)
    override fun upsert(format: FormatEntity) =
        route.current.upsert(format)
    override fun upsert(song: SongEntity) =
        route.current.upsert(song)
    override fun delete(song: SongEntity) =
        route.current.delete(song)
    override fun delete(songArtistMap: SongArtistMap) =
        route.current.delete(songArtistMap)
    override fun delete(artist: ArtistEntity) =
        route.current.delete(artist)
    override fun delete(album: AlbumEntity) =
        route.current.delete(album)
    override fun delete(albumArtistMap: AlbumArtistMap) =
        route.current.delete(albumArtistMap)
    override fun delete(playlist: PlaylistEntity) =
        route.current.delete(playlist)
    override fun delete(playlistSongMap: PlaylistSongMap) =
        route.current.delete(playlistSongMap)
    override fun deletePlaylistById(browseId: String) =
        route.current.deletePlaylistById(browseId)
    override fun delete(lyrics: LyricsEntity) =
        route.current.delete(lyrics)
    override fun delete(searchHistory: SearchHistory) =
        route.current.delete(searchHistory)
    override fun delete(event: Event) =
        route.current.delete(event)
    override fun playlistSongMaps(songId: String) =
        route.current.playlistSongMaps(songId)
    override fun playlistSongMaps(playlistId: String, from: Int) =
        route.current.playlistSongMaps(playlistId, from)
    override suspend fun likedSongSnapshots() =
        route.current.likedSongSnapshots()
    override suspend fun librarySongSnapshots() =
        route.current.librarySongSnapshots()
    override suspend fun syncedPlaylistIds() =
        route.current.syncedPlaylistIds()
    override suspend fun syncedPlaylistEntries() =
        route.current.syncedPlaylistEntries()
    override fun raw(supportSQLiteQuery: SupportSQLiteQuery) =
        route.current.raw(supportSQLiteQuery)
    override fun checkpoint() =
        route.current.checkpoint()
}

internal class SwitchingSpeedDialDao(private val route: LibraryRoute<InternalDatabase, SpeedDialDao>) : SpeedDialDao {
    override fun getAll() =
        route.observe { it.getAll() }
    override suspend fun oldest() =
        route.current.oldest()
    override suspend fun count() =
        route.current.count()
    override suspend fun insert(item: SpeedDialItem) =
        route.current.insert(item)
    override suspend fun delete(id: String) =
        route.current.delete(id)
    override fun isPinned(id: String) =
        route.observe { it.isPinned(id) }
}
