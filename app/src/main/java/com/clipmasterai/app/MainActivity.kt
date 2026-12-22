package com.clipmasterai.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.media.MediaMetadataRetriever
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ClipMasterScreen(this) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipMasterScreen(context: Context) {
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var videoName by remember { mutableStateOf("अभी कोई वीडियो नहीं चुनी") }
    var durationMs by remember { mutableLongStateOf(0L) }
    var startText by remember { mutableStateOf("0") }
    var endText by remember { mutableStateOf("30") }
    var message by remember { mutableStateOf("अपनी वीडियो चुनकर क्लिप बनाना शुरू करें।") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            videoUri = uri
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            scope.launch {
                val info = withContext(Dispatchers.IO) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        val ms = retriever.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_DURATION
                        )?.toLongOrNull() ?: 0L
                        val name = uri.lastPathSegment ?: "Selected video"
                        Pair(ms, name)
                    } finally { retriever.release() }
                }
                durationMs = info.first
                videoName = info.second
                startText = "0"
                endText = minOf(60L, (info.first / 1000L)).toString()
                message = if (durationMs > 0) "वीडियो तैयार है। क्लिप की सीमा चुनें।"
                          else "वीडियो की अवधि पढ़ नहीं पाए। दूसरी वीडियो चुनें।"
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFFB9A1FF),
        background = androidx.compose.ui.graphics.Color(0xFF10111A),
        surface = androidx.compose.ui.graphics.Color(0xFF1A1C29)
    )) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ContentCut, null, tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("ClipMaster AI", style = MaterialTheme.typography.headlineSmall)
                        Text("VIDEO CLIP MAKER · VERSION 1.0",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary)
                    }
                }
                Card {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("लंबी वीडियो से छोटी क्लिप", style = MaterialTheme.typography.titleLarge)
                        Text("पहले वर्जन में फोन में मौजूद वीडियो को काटकर MP4 सेव किया जा सकता है।")
                        Button(
                            onClick = { picker.launch(arrayOf("video/*")) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.VideoLibrary, null)
                            Spacer(Modifier.width(8.dp))
                            Text("गैलरी से वीडियो चुनें")
                        }
                        Text(videoName, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Card {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("क्लिप की सीमा (सेकंड)", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = startText, onValueChange = { startText = it.filter(Char::isDigit) },
                            label = { Text("शुरुआत") }, modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = endText, onValueChange = { endText = it.filter(Char::isDigit) },
                            label = { Text("अंत") }, modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Text(
                            if (durationMs > 0) "वीडियो की कुल अवधि: ${durationMs / 1000} सेकंड"
                            else "पहले वीडियो चुनें।",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            enabled = videoUri != null && !busy && durationMs > 0,
                            onClick = {
                                val start = startText.toLongOrNull() ?: 0L
                                val end = endText.toLongOrNull() ?: 0L
                                if (end <= start || end - start > 90 || end * 1000 > durationMs) {
                                    message = "सही समय चुनें। क्लिप 1 से 90 सेकंड की होनी चाहिए।"
                                } else {
                                    busy = true
                                    message = "वीडियो प्रोसेस हो रही है…"
                                    exportClip(context, videoUri!!, start * 1000, end * 1000,
                                        onDone = { saved ->
                                            busy = false
                                            message = if (saved) "क्लिप Movies/ClipMasterAI में सेव हो गई।"
                                                      else "एक्सपोर्ट नहीं हो पाया। दूसरी वीडियो आज़माएँ।"
                                        })
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (busy) CircularProgressIndicator(
                                modifier = Modifier.size(18.dp), strokeWidth = 2.dp
                            ) else Icon(Icons.Default.ContentCut, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (busy) "बना रहा है…" else "क्लिप एक्सपोर्ट करें")
                        }
                    }
                }
                Card {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("YouTube लिंक", style = MaterialTheme.typography.titleMedium)
                        Text("लिंक से सीधे वीडियो डाउनलोड करना इस शुरुआती वर्जन में शामिल नहीं है। अपनी या अनुमति-प्राप्त वीडियो डाउनलोड/सेव करके गैलरी से चुनें।")
                    }
                }
                Text(message, color = MaterialTheme.colorScheme.primary)
                Text("नोट: यह बेसिक ट्रिमर है। AI highlights, auto hooks, captions और 9:16 smart reframing अगले चरण में जोड़े जाएँगे।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun exportClip(
    context: Context,
    uri: Uri,
    startMs: Long,
    endMs: Long,
    onDone: (Boolean) -> Unit
) {
    val output = File(context.cacheDir, "clipmaster_${System.currentTimeMillis()}.mp4")
    val mediaItem = MediaItem.Builder()
        .setUri(uri)
        .setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(startMs)
                .setEndPositionMs(endMs)
                .build()
        ).build()
    val edited = EditedMediaItem.Builder(mediaItem).build()
    val transformer = Transformer.Builder(context)
        .setVideoMimeType(MimeTypes.VIDEO_H264)
        .setAudioMimeType(MimeTypes.AUDIO_AAC)
        .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: androidx.media3.transformer.Composition,
                                     exportResult: ExportResult) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, output.name)
                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/ClipMasterAI")
                            put(MediaStore.Video.Media.IS_PENDING, 1)
                        }
                    }
                    val collection = MediaStore.Video.Media.getContentUri(
                        MediaStore.VOLUME_EXTERNAL_PRIMARY
                    )
                    val savedUri = context.contentResolver.insert(collection, values)
                    if (savedUri != null) {
                        context.contentResolver.openOutputStream(savedUri)?.use { out ->
                            FileInputStream(output).use { input -> input.copyTo(out) }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val done = ContentValues().apply {
                                put(MediaStore.Video.Media.IS_PENDING, 0)
                            }
                            context.contentResolver.update(savedUri, done, null, null)
                        }
                        output.delete()
                        onDone(true)
                    } else onDone(false)
                } catch (_: Exception) { onDone(false) }
            }

            override fun onError(
                composition: androidx.media3.transformer.Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                output.delete()
                onDone(false)
            }
        }).build()
    try {
        transformer.start(edited, output.absolutePath)
    } catch (_: Exception) {
        output.delete()
        onDone(false)
    }
}
