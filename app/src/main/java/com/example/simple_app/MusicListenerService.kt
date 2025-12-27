package com.example.simple_app

import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.google.gson.Gson
import kotlinx.coroutines.*
import okhttp3.*
import java.io.IOException
import java.net.URLEncoder

object LyricsRepository {
    private val client = OkHttpClient()
    private val gson = Gson()
    private val scope = CoroutineScope(Dispatchers.IO)

    fun fetchLyrics(title: String, artist: String, album: String) {
        GlobalMusicState.isLoadingLyrics.value = true

        val encodedTitle = URLEncoder.encode(title, "UTF-8")
        val encodedArtist = URLEncoder.encode(artist, "UTF-8")
        val encodedAlbum = URLEncoder.encode(album, "UTF-8")

        scope.launch {
            val deferred1 = async {
                makeRequest("https://lrclib.net/api/get?track_name=$encodedTitle&artist_name=$encodedArtist&album_name=$encodedAlbum")
            }
            val deferred2 = async {
                makeRequest("https://lrclib.net/api/get?track_name=$encodedTitle&artist_name=$encodedArtist&album_name=null")
            }

            val result1 = deferred1.await()
            withContext(Dispatchers.Main) {
                if (result1 != null) {
                    GlobalMusicState.syncedLyrics.value = result1
                } else {
                    GlobalMusicState.syncedLyrics.value = deferred2.await()
                }
                GlobalMusicState.isLoadingLyrics.value = false
            }
        }
    }

    private suspend fun makeRequest(url: String): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        try {
            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                val body = response.body?.string()
                val data = if (body != null) gson.fromJson(body, Map::class.java) as? Map<*, *> else null
                return@withContext data?.get("syncedLyrics") as? String
            }
        } catch (e: IOException) {
            // network error
        }
        return@withContext null
    }
}

class MusicListenerService : NotificationListenerService() {
    private val activeControllers = mutableMapOf<MediaSession.Token, MediaController.Callback>()
    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    private var positionTracker: Job? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            getActiveNotifications().forEach { onNotificationPosted(it) }
        } catch (e: SecurityException) {
            // We might not have permission to get active notifications.
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras ?: return
        val token = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable("android.mediaSession", MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable("android.mediaSession")
        }

        if (token != null && !activeControllers.containsKey(token)) {
            GlobalMusicState.mediaToken.value = token
            val controller = MediaController(this, token)

            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    handleMetadata(metadata)
                }

                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    GlobalMusicState.isBuffering.value = state?.state == PlaybackState.STATE_BUFFERING
                    if (state?.state == PlaybackState.STATE_PLAYING) {
                        positionTracker?.cancel()
                        positionTracker = serviceScope.launch {
                            while (isActive) {
                                try {
                                    GlobalMusicState.currentPosition.value = controller.playbackState?.position ?: 0L
                                } catch (e: Exception) {
                                    positionTracker?.cancel()
                                }
                                delay(200)
                            }
                        }
                    } else {
                        positionTracker?.cancel()
                    }
                    handleMetadata(controller.metadata)
                }

                override fun onSessionDestroyed() {
                    controller.unregisterCallback(this)
                    activeControllers.remove(token)
                    positionTracker?.cancel()
                }
            }

            controller.registerCallback(callback)
            activeControllers[token] = callback
            handleMetadata(controller.metadata)
            callback.onPlaybackStateChanged(controller.playbackState)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras ?: return
        val token = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable("android.mediaSession", MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable("android.mediaSession")
        }

        if (token != null && activeControllers.containsKey(token)) {
            val controller = MediaController(this, token)
            activeControllers.remove(token)?.let { callback ->
                controller.unregisterCallback(callback)
            }
            positionTracker?.cancel()
        }
    }

    private fun handleMetadata(metadata: MediaMetadata?) {
        metadata?.let {
            val newTitle = it.getString(MediaMetadata.METADATA_KEY_TITLE) ?: return
            val newArtist = it.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
            val newAlbum = it.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
            GlobalMusicState.mediaUri.value = it.getString(MediaMetadata.METADATA_KEY_MEDIA_URI)
            val newAlbumArt = it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)

            if (newTitle != GlobalMusicState.title.value || newArtist != GlobalMusicState.artist.value || newAlbumArt != GlobalMusicState.albumArt.value) {
                GlobalMusicState.albumArt.value = null
                GlobalMusicState.syncedLyrics.value = null
                GlobalMusicState.currentPosition.value = 0L
                GlobalMusicState.title.value = newTitle
                GlobalMusicState.artist.value = newArtist
                GlobalMusicState.album.value = newAlbum
                GlobalMusicState.albumArt.value = newAlbumArt

                LyricsRepository.fetchLyrics(newTitle, newArtist, newAlbum)
            }
        }
    }
}
