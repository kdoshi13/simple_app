package com.example.simple_app

import android.graphics.Bitmap
import android.media.session.MediaSession
import androidx.compose.runtime.mutableStateOf

object GlobalMusicState {
    val isBuffering = mutableStateOf(false)
    var title = mutableStateOf("No Music Detected")
    var artist = mutableStateOf("Play music to start")
    var album = mutableStateOf("")
    var albumArt = mutableStateOf<Bitmap?>(null)
    var syncedLyrics = mutableStateOf<String?>(null)
    var mediaToken = mutableStateOf<MediaSession.Token?>(null)
    var currentPosition = mutableStateOf(0L)
    var isLoadingLyrics = mutableStateOf(false)
    var mediaUri = mutableStateOf<String?>(null)
}