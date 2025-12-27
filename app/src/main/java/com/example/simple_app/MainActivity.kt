package com.example.simple_app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.simple_app.ui.theme.Simple_appTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Simple_appTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MusicFetcherScreen()
                }
            }
        }
    }
}

@Composable
fun MusicFetcherScreen() {
    val context = LocalContext.current
    val title by GlobalMusicState.title
    val artist by GlobalMusicState.artist
    val album by GlobalMusicState.album
    val art by GlobalMusicState.albumArt

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Album Art Display (with placeholder fallback)
        art?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Album Art",
                modifier = Modifier
                    .size(260.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )
        } ?: Card(
            modifier = Modifier.size(260.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(Modifier.fillMaxSize()) {
                Text("No Art Found", Modifier.align(Alignment.Center))
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Metadata Display
        Text(text = title, style = MaterialTheme.typography.headlineMedium)
        Text(text = artist, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (album.isNotEmpty()) {
            Text(text = album, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }

        Spacer(modifier = Modifier.height(40.dp))

        // Settings Button
        Button(
            onClick = {
                context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
            },
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("Grant Notification Access")
        }

        Text(
            text = "Required for music detection",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}