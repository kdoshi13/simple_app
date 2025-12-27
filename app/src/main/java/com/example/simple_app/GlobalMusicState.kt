package com.example.simple_app

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf

object GlobalMusicState {
    var title = mutableStateOf("No Music Detected")
    var artist = mutableStateOf("Play music in any app")
    var album = mutableStateOf("")
    var albumArt = mutableStateOf<Bitmap?>(null)
}