package com.mosich.player.feature.playback

import android.os.Bundle
import androidx.media3.common.MediaItem

/** Identifies the app section that started the current playback queue. */
sealed interface PlaybackOrigin {
    data object Search : PlaybackOrigin
    data object Tracks : PlaybackOrigin
    data object Home : PlaybackOrigin

    data class Artist(
        val artistId: String,
        val artistName: String
    ) : PlaybackOrigin

    data class Album(
        val albumId: String,
        val albumName: String
    ) : PlaybackOrigin

    data class Playlist(
        val playlistId: String,
        val playlistName: String
    ) : PlaybackOrigin

    data object Unknown : PlaybackOrigin
}

internal fun PlaybackOrigin.writeTo(bundle: Bundle) {
    when (this) {
        PlaybackOrigin.Search -> bundle.putString(KEY_TYPE, TYPE_SEARCH)
        PlaybackOrigin.Tracks -> bundle.putString(KEY_TYPE, TYPE_TRACKS)
        PlaybackOrigin.Home -> bundle.putString(KEY_TYPE, TYPE_HOME)
        is PlaybackOrigin.Artist -> bundle.apply {
            putString(KEY_TYPE, TYPE_ARTIST)
            putString(KEY_ARTIST_ID, artistId)
            putString(KEY_ARTIST_NAME, artistName)
        }
        is PlaybackOrigin.Album -> bundle.apply {
            putString(KEY_TYPE, TYPE_ALBUM)
            putString(KEY_ALBUM_ID, albumId)
            putString(KEY_ALBUM_NAME, albumName)
        }
        is PlaybackOrigin.Playlist -> bundle.apply {
            putString(KEY_TYPE, TYPE_PLAYLIST)
            putString(KEY_PLAYLIST_ID, playlistId)
            putString(KEY_PLAYLIST_NAME, playlistName)
        }
        PlaybackOrigin.Unknown -> bundle.putString(KEY_TYPE, TYPE_UNKNOWN)
    }
}

internal fun MediaItem.playbackOrigin(): PlaybackOrigin {
    val extras = mediaMetadata.extras ?: return PlaybackOrigin.Unknown
    return when (extras.getString(KEY_TYPE)) {
        TYPE_SEARCH -> PlaybackOrigin.Search
        TYPE_TRACKS -> PlaybackOrigin.Tracks
        TYPE_HOME -> PlaybackOrigin.Home
        TYPE_ARTIST -> PlaybackOrigin.Artist(
            artistId = extras.getString(KEY_ARTIST_ID).orEmpty(),
            artistName = extras.getString(KEY_ARTIST_NAME).orEmpty()
        )
        TYPE_ALBUM -> PlaybackOrigin.Album(
            albumId = extras.getString(KEY_ALBUM_ID).orEmpty(),
            albumName = extras.getString(KEY_ALBUM_NAME).orEmpty()
        )
        TYPE_PLAYLIST -> PlaybackOrigin.Playlist(
            playlistId = extras.getString(KEY_PLAYLIST_ID).orEmpty(),
            playlistName = extras.getString(KEY_PLAYLIST_NAME).orEmpty()
        )
        else -> PlaybackOrigin.Unknown
    }
}

internal const val KEY_PLAYBACK_ORIGIN_TYPE = "mosich_playback_origin_type"
internal const val KEY_PLAYBACK_ORIGIN_ARTIST_ID = "mosich_playback_origin_artist_id"
internal const val KEY_PLAYBACK_ORIGIN_ARTIST_NAME = "mosich_playback_origin_artist_name"
internal const val KEY_PLAYBACK_ORIGIN_ALBUM_ID = "mosich_playback_origin_album_id"
internal const val KEY_PLAYBACK_ORIGIN_ALBUM_NAME = "mosich_playback_origin_album_name"
internal const val KEY_PLAYBACK_ORIGIN_PLAYLIST_ID = "mosich_playback_origin_playlist_id"
internal const val KEY_PLAYBACK_ORIGIN_PLAYLIST_NAME = "mosich_playback_origin_playlist_name"

private const val KEY_TYPE = KEY_PLAYBACK_ORIGIN_TYPE
private const val KEY_ARTIST_ID = KEY_PLAYBACK_ORIGIN_ARTIST_ID
private const val KEY_ARTIST_NAME = KEY_PLAYBACK_ORIGIN_ARTIST_NAME
private const val KEY_ALBUM_ID = KEY_PLAYBACK_ORIGIN_ALBUM_ID
private const val KEY_ALBUM_NAME = KEY_PLAYBACK_ORIGIN_ALBUM_NAME
private const val KEY_PLAYLIST_ID = KEY_PLAYBACK_ORIGIN_PLAYLIST_ID
private const val KEY_PLAYLIST_NAME = KEY_PLAYBACK_ORIGIN_PLAYLIST_NAME

private const val TYPE_SEARCH = "search"
private const val TYPE_TRACKS = "tracks"
private const val TYPE_HOME = "home"
private const val TYPE_ARTIST = "artist"
private const val TYPE_ALBUM = "album"
private const val TYPE_PLAYLIST = "playlist"
private const val TYPE_UNKNOWN = "unknown"
