package com.example.simple_app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.graphics.createBitmap

class MusicListenerService : NotificationListenerService() {

    private val TAG = "MusicFetcherService"

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras ?: return

        // 1. Tier 1: Try to get the MediaSession Token (Spotify, YT Music, modern local players)
        // Uses type-safe retrieval for Android 13+ (API 33) to avoid deprecation warnings
        val token = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable("android.mediaSession", MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable<MediaSession.Token>("android.mediaSession")
        }

        if (token != null) {
            Log.d(TAG, "MediaSession detected for: ${sbn.packageName}")
            val controller = MediaController(this, token)

            // Sync initial metadata immediately
            updateMetadataFromSession(controller.metadata)

            // Register callback to update UI when the song changes in the other app
            controller.registerCallback(object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    updateMetadataFromSession(metadata)
                }
            })
        } else {
            // 2. Tier 2: Fallback for Local Players without a MediaSession (Scrape notification text)
            Log.d(TAG, "No MediaSession. Falling back to text scraping for: ${sbn.packageName}")
            scrapeNotificationText(extras, sbn)
        }
    }

    private fun updateMetadataFromSession(metadata: MediaMetadata?) {
        metadata?.let {
            GlobalMusicState.title.value = it.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Unknown Title"
            GlobalMusicState.artist.value = it.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "Unknown Artist"
            GlobalMusicState.album.value = it.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""

            // Try different keys for album art as some apps use different constants
            GlobalMusicState.albumArt.value = it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: it.getBitmap(MediaMetadata.METADATA_KEY_ART)
        }
    }

    private fun scrapeNotificationText(extras: Bundle, sbn: StatusBarNotification) {
        // Standard notification keys used by older or simpler local players
        val title = extras.getCharSequence("android.title")?.toString()
        val text = extras.getCharSequence("android.text")?.toString()
        val subText = extras.getCharSequence("android.subText")?.toString()

        if (title != null) {
            GlobalMusicState.title.value = title
            GlobalMusicState.artist.value = text ?: "Unknown Artist"
            GlobalMusicState.album.value = subText ?: ""

            // Tier 3: Extract the LargeIcon as a fallback for Album Art
            val largeIcon = sbn.notification.getLargeIcon()
            largeIcon?.loadDrawable(this)?.let { drawable ->
                GlobalMusicState.albumArt.value = drawableToBitmap(drawable)
            }
        }
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable) return drawable.bitmap

        val bitmap = createBitmap(
            drawable.intrinsicWidth.coerceAtLeast(1),
            drawable.intrinsicHeight.coerceAtLeast(1)
        )
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}