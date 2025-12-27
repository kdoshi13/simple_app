package com.example.simple_app

import android.content.ComponentName
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.simple_app.ui.theme.Simple_appTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Simple_appTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    LyricsScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun LyricsScreen() {
    val context = LocalContext.current
    var hasNotificationPermission by remember { mutableStateOf(false) }

    fun checkPermission() {
        val enabledListeners = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        hasNotificationPermission = enabledListeners?.contains(ComponentName(context, MusicListenerService::class.java).flattenToString()) == true
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                checkPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) { checkPermission() }

    if (hasNotificationPermission) {
        // Proactively request a rebind to ensure the service is connected.
        LaunchedEffect(Unit) {
            NotificationListenerService.requestRebind(
                ComponentName(context.applicationContext, MusicListenerService::class.java)
            )
        }

        val title by GlobalMusicState.title
        val artist by GlobalMusicState.artist
        val album by GlobalMusicState.album
        val albumArt by GlobalMusicState.albumArt
        val lrcText by GlobalMusicState.syncedLyrics
        val currentPosition by GlobalMusicState.currentPosition
        val isLoadingLyrics by GlobalMusicState.isLoadingLyrics
        val isBuffering by GlobalMusicState.isBuffering
        val mediaUri by GlobalMusicState.mediaUri

        var showEditDialog by remember { mutableStateOf(false) }
        val clipboardManager: ClipboardManager = LocalClipboardManager.current
        
        val pullRefreshState = rememberPullRefreshState(refreshing = isLoadingLyrics, onRefresh = { LyricsRepository.fetchLyrics(title, artist, album) })

        Box(modifier = Modifier.pullRefresh(pullRefreshState)) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(240.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (albumArt != null) {
                        Image(
                            bitmap = albumArt!!.asImageBitmap(),
                            contentDescription = "Album Art",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = "No Album Art",
                            modifier = Modifier.size(120.dp),
                            tint = Color.Gray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                        Text(text = artist, style = MaterialTheme.typography.titleMedium, color = Color.Gray, textAlign = TextAlign.Center)
                    }
                    if (mediaUri != null) {
                        IconButton(onClick = { 
                            lrcText?.let {
                                val values = ContentValues().apply {
                                    put("lyrics", it)
                                }
                                try {
                                    val updatedRows = context.contentResolver.update(Uri.parse(mediaUri), values, null, null)
                                    if (updatedRows > 0) {
                                        Toast.makeText(context, "Lyrics embedded in the file", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "Failed to embed lyrics", Toast.LENGTH_SHORT).show()
                                    }
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Error embedding lyrics: ${e.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }) {
                            Icon(Icons.Default.Download, contentDescription = "Embed Lyrics")
                        }
                    }
                    IconButton(onClick = { 
                        lrcText?.let {
                            clipboardManager.setText(AnnotatedString(it))
                            Toast.makeText(context, "Lyrics copied to clipboard", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = "Copy Lyrics")
                    }
                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Song Info")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                if (showEditDialog) {
                    EditInfoDialog(
                        title = title,
                        artist = artist,
                        album = album,
                        onDismiss = { showEditDialog = false },
                        onSave = { newTitle, newArtist, newAlbum ->
                            GlobalMusicState.title.value = newTitle
                            GlobalMusicState.artist.value = newArtist
                            GlobalMusicState.album.value = newAlbum
                            LyricsRepository.fetchLyrics(newTitle, newArtist, newAlbum)
                            showEditDialog = false
                        }
                    )
                }

                if (isBuffering) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (lrcText.isNullOrEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Lyrics not found on LRCLIB")
                    }
                } else {
                    SelectionContainer {
                        Box(modifier = Modifier.fillMaxSize()) {
                            val listState = rememberLazyListState()
                            val parsedLyrics = remember(lrcText) {
                                lrcText?.split("\n")?.mapNotNull { line ->
                                    val regex = Regex("""\[(\d+):(\d+\.\d+)\](.*)""")
                                    val match = regex.find(line)
                                    if (match != null) {
                                        val min = match.groupValues[1].toLong()
                                        val sec = match.groupValues[2].toFloat()
                                        val timeMs = (min * 60 * 1000 + (sec * 1000).toLong())
                                        val text = match.groupValues[3].trim()
                                        timeMs to text
                                    } else null
                                } ?: emptyList()
                            }

                            val currentIndex = parsedLyrics.indexOfLast { it.first <= currentPosition }
                            val density = LocalDensity.current

                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val halfScreenHeightPx = with(density) { (maxHeight / 2).toPx() }

                                LaunchedEffect(currentIndex) {
                                    if (currentIndex >= 0) {
                                        // Approximate item height for centering calculation
                                        val itemHeightPx = density.run { 48.dp.toPx() }
                                        val offset = (halfScreenHeightPx - itemHeightPx / 2).toInt()
                                        listState.animateScrollToItem(currentIndex, scrollOffset = -offset)
                                    }
                                }

                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    itemsIndexed(parsedLyrics) { index, line ->
                                        val isCurrentLine = index == currentIndex
                                        Text(
                                            text = line.second,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (isCurrentLine) Modifier
                                                        .background(
                                                            MaterialTheme.colorScheme.primaryContainer,
                                                            RoundedCornerShape(8.dp)
                                                        )
                                                        .padding(vertical = 12.dp)
                                                    else Modifier.padding(vertical = 8.dp)
                                                ),
                                            color = if (isCurrentLine) MaterialTheme.colorScheme.onPrimaryContainer else Color.Gray,
                                            style = if (isCurrentLine) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
                                        )
                                    }
                                }
                            }
                            val surfaceColor = MaterialTheme.colorScheme.surface
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(80.dp)
                                    .background(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(surfaceColor, Color.Transparent)
                                        )
                                    )
                                    .align(Alignment.TopCenter)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(80.dp)
                                    .background(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, surfaceColor)
                                        )
                                    )
                                    .align(Alignment.BottomCenter)
                            )
                        }
                    }
                }
            }
            PullRefreshIndicator(refreshing = isLoadingLyrics, state = pullRefreshState, modifier = Modifier.align(Alignment.TopCenter))
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Permission Required", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Text("To read song information, please grant Notification Access permission to this app.", textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                Text("Open Settings")
            }
        }
    }
}

@Composable
fun EditInfoDialog(
    title: String,
    artist: String,
    album: String,
    onDismiss: () -> Unit,
    onSave: (title: String, artist: String, album: String) -> Unit
) {
    var editableTitle by remember { mutableStateOf(title) }
    var editableArtist by remember { mutableStateOf(artist) }
    var editableAlbum by remember { mutableStateOf(album) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Song Info") },
        text = {
            Column {
                TextField(
                    value = editableTitle,
                    onValueChange = { editableTitle = it },
                    label = { Text("Title") }
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = editableArtist,
                    onValueChange = { editableArtist = it },
                    label = { Text("Artist") }
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = editableAlbum,
                    onValueChange = { editableAlbum = it },
                    label = { Text("Album") }
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(editableTitle, editableArtist, editableAlbum) }) {
                Text("Save")
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
