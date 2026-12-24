package com.clipmasterai.app

import android.content.ContentValues
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.MediaStore
import android.graphics.Color
import android.text.Spannable
import android.text.SpannableString
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.graphics.Typeface
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Brush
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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.audio.GainProcessor
import androidx.media3.common.audio.ToInt16PcmAudioProcessor
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.RgbFilter
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Composition
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream

private data class ClipSegment(val startSeconds: Long, val endSeconds: Long)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ClipMasterLaunch(this) }
    }
}

@Composable
private fun ClipMasterLaunch(context: Context) {
    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(1800)
        showSplash = false
    }
    if (showSplash) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            androidx.compose.ui.graphics.Color(0xFF090B2B),
                            androidx.compose.ui.graphics.Color(0xFF4B1FA8),
                            androidx.compose.ui.graphics.Color(0xFF087E9B)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("▶", color = androidx.compose.ui.graphics.Color(0xFF55E6FF), style = MaterialTheme.typography.displayLarge)
                Text(
                    "CLIPMASTER AI",
                    color = androidx.compose.ui.graphics.Color.White,
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "MANISH SWM",
                    color = androidx.compose.ui.graphics.Color(0xFFFFD76A),
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "CREATED BY",
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    } else {
        ClipMasterScreen(context)
    }
}

@OptIn(ExperimentalMaterial3Api::class, UnstableApi::class)
@Composable
fun ClipMasterScreen(context: Context) {

    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var videoName by remember { mutableStateOf("अभी कोई वीडियो नहीं चुनी") }
    var durationMs by remember { mutableLongStateOf(0L) }
    var startText by remember { mutableStateOf("0") }
    var endText by remember { mutableStateOf("30") }
    var playheadSeconds by remember { mutableFloatStateOf(0f) }
    var aiCutPoints by remember { mutableStateOf<List<Long>>(emptyList()) }
    var clipSegments by remember { mutableStateOf<List<ClipSegment>>(emptyList()) }

    var message by remember { mutableStateOf("अपनी वीडियो चुनें।") }
    var busy by remember { mutableStateOf(false) }

    val creatorPrefs = remember { context.getSharedPreferences("clipmaster_settings", Context.MODE_PRIVATE) }
    var outputRatio by remember { mutableStateOf(creatorPrefs.getString("output_ratio", "9:16") ?: "9:16") }
    var selectedSpeed by remember { mutableFloatStateOf(creatorPrefs.getFloat("selected_speed", 1f)) }
    var aestheticSlowMotion by remember { mutableStateOf(creatorPrefs.getBoolean("aesthetic_slow_motion", true)) }
    var selectedFilter by remember { mutableStateOf(creatorPrefs.getString("selected_filter", "Original") ?: "Original") }
    var selectedZoom by remember { mutableStateOf(creatorPrefs.getString("selected_zoom", "Off") ?: "Off") }
    var selectedBlur by remember { mutableStateOf(creatorPrefs.getString("selected_blur", "Off") ?: "Off") }
    var includeWatermark by remember { mutableStateOf(creatorPrefs.getBoolean("include_watermark", true)) }
    var watermarkText by remember { mutableStateOf(creatorPrefs.getString("watermark_text", "MANISH SWM") ?: "MANISH SWM") }
    var captionText by remember { mutableStateOf("") }
    var visualImageUri by remember { mutableStateOf<Uri?>(null) }
    var visualImageName by remember { mutableStateOf("कोई visual image नहीं चुनी") }
    var visualStartText by remember { mutableStateOf("2") }
    var visualEndText by remember { mutableStateOf("7") }
    var brollImageUri by remember { mutableStateOf<Uri?>(null) }
    var brollImageName by remember { mutableStateOf("कोई दूसरा B-roll नहीं चुना") }
    var brollStartText by remember { mutableStateOf("8") }
    var brollEndText by remember { mutableStateOf("13") }
    var autoWordCaptions by remember { mutableStateOf(true) }
    var captionStyle by remember { mutableStateOf(creatorPrefs.getString("caption_style", "Yellow Pop") ?: "Yellow Pop") }
    var musicUri by remember { mutableStateOf<Uri?>(null) }
    var musicName by remember { mutableStateOf("कोई background music नहीं चुना") }
    var originalAudioVolume by remember { mutableFloatStateOf(1f) }
    var musicVolume by remember { mutableFloatStateOf(0.35f) }
    var voiceoverFile by remember { mutableStateOf<File?>(null) }
    var voiceoverName by remember { mutableStateOf("कोई voice-over रिकॉर्ड नहीं") }
    var voiceoverVolume by remember { mutableFloatStateOf(1f) }
    var fadeInSeconds by remember { mutableFloatStateOf(1f) }
    var fadeOutSeconds by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(outputRatio) { creatorPrefs.edit().putString("output_ratio", outputRatio).apply() }
    LaunchedEffect(selectedSpeed) { creatorPrefs.edit().putFloat("selected_speed", selectedSpeed).apply() }
    LaunchedEffect(aestheticSlowMotion) { creatorPrefs.edit().putBoolean("aesthetic_slow_motion", aestheticSlowMotion).apply() }
    LaunchedEffect(selectedFilter) { creatorPrefs.edit().putString("selected_filter", selectedFilter).apply() }
    LaunchedEffect(selectedZoom) { creatorPrefs.edit().putString("selected_zoom", selectedZoom).apply() }
    LaunchedEffect(selectedBlur) { creatorPrefs.edit().putString("selected_blur", selectedBlur).apply() }
    LaunchedEffect(captionStyle) { creatorPrefs.edit().putString("caption_style", captionStyle).apply() }
    var isRecordingVoiceover by remember { mutableStateOf(false) }
    var voiceRecorder by remember { mutableStateOf<MediaRecorder?>(null) }


    var selectedLanguage by remember {
        mutableStateOf(SpeechModelManager.Language.HINDI)
    }

    var languageMenu by remember { mutableStateOf(false) }
    var modelReady by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var transcript by remember { mutableStateOf("") }
    val visualIdeas = remember(transcript) { suggestVisualSearchTerms(transcript) }
    var autoVisualBusy by remember { mutableStateOf(false) }
    var speechWordsJson by remember { mutableStateOf("") }
    var semanticEndpoint by remember { mutableStateOf(context.getSharedPreferences("clipmaster_settings", Context.MODE_PRIVATE).getString("semantic_endpoint", "") ?: "") }
    var creatorHook by remember { mutableStateOf("") }
    var creatorTitle by remember { mutableStateOf("") }
    var creatorTags by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()

    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            try {
                val file = File(context.cacheDir, "clipmaster_voice_${System.currentTimeMillis()}.m4a")
                val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(128000)
                recorder.setAudioSamplingRate(44100)
                recorder.setOutputFile(file.absolutePath)
                recorder.prepare()
                recorder.start()
                voiceRecorder = recorder
                voiceoverFile = file
                isRecordingVoiceover = true
                voiceoverName = "Voice-over रिकॉर्ड हो रहा है…"
                message = "अब बोलें। Stop दबाने पर recording सेव होगी।"
            } catch (e: Exception) {
                voiceRecorder?.release()
                voiceRecorder = null
                isRecordingVoiceover = false
                message = "Recording शुरू नहीं हो पाई: ${e.message}"
            }
        } else message = "Voice-over के लिए microphone permission ज़रूरी है।"
    }

    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            musicUri = uri
            musicName = uri.lastPathSegment ?: "Selected audio"
            message = "Background music जुड़ गया। Export पर mix होगा।"
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            videoUri = uri

            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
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

                        Pair(ms, uri.lastPathSegment ?: "Selected video")
                    } finally {
                        retriever.release()
                    }
                }

                durationMs = info.first
                playheadSeconds = 0f
                aiCutPoints = emptyList()
                clipSegments = emptyList()
                speechWordsJson = ""
                videoName = info.second
                startText = "0"
                endText = minOf(60L, info.first / 1000L).toString()
                transcript = ""
                // Keep the creator's saved output ratio when selecting another video.
                captionText = ""

                message = if (durationMs > 0)
                    "वीडियो तैयार है।"
                else
                    "वीडियो की अवधि नहीं पढ़ पाए।"
            }
        }
    }

    modelReady = remember(selectedLanguage) {
        SpeechModelManager.isModelDownloaded(context, selectedLanguage)
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFFB9A1FF),
            background = androidx.compose.ui.graphics.Color(0xFF10111A),
            surface = androidx.compose.ui.graphics.Color(0xFF1A1C29)
        )
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.ContentCut,
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )

                    Spacer(Modifier.width(10.dp))

                    Column {
                        Text(
                            "ClipMaster AI",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text("AI VIDEO STUDIO  •  CREATOR TOOLS")
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = androidx.compose.ui.graphics.Color(0xFF24243A)
                    )
                ) {
                    Column(
                        Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("✨ CREATOR WORKSPACE", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        Text(
                            "लंबी वीडियो से छोटी क्लिप",
                            style = MaterialTheme.typography.titleLarge
                        )

                        Button(
                            onClick = {
                                picker.launch(arrayOf("video/*"))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.VideoLibrary, null)
                            Spacer(Modifier.width(8.dp))
                            Text("गैलरी से वीडियो चुनें")
                        }

                        Text(videoName)
                    }
                }

                Card {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("आउटपुट रेशियो", style = MaterialTheme.typography.titleLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("9:16", "1:1", "Original").forEach { ratio ->
                                if (outputRatio == ratio) {
                                    Button(onClick = { outputRatio = ratio }, modifier = Modifier.weight(1f)) { Text(ratio) }
                                } else {
                                    OutlinedButton(onClick = { outputRatio = ratio }, modifier = Modifier.weight(1f)) { Text(ratio) }
                                }
                            }
                        }
                        Text(
                            when (outputRatio) {
                                "9:16" -> "Shorts / Reels • 1080 × 1920"
                                "1:1" -> "Square post • 1080 × 1080"
                                else -> "मूल वीडियो का अनुपात"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text("AI face-aware crop चुने गए रेशियो में चेहरे को केंद्र के पास रखने की कोशिश करेगा।", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Card {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("वीडियो स्पीड", style = MaterialTheme.typography.titleMedium)
                        Text("एक्सपोर्ट में वीडियो और ऑडियो दोनों की स्पीड बदलेगी।", style = MaterialTheme.typography.bodySmall)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0.5f, 1f, 1.5f, 2f).forEach { speed ->
                                if (selectedSpeed == speed) {
                                    Button(onClick = { selectedSpeed = speed }, modifier = Modifier.weight(1f)) {
                                        Text("${speed}x")
                                    }
                                } else {
                                    OutlinedButton(onClick = {
                                        selectedSpeed = speed
                                        message = "${speed}x स्पीड चुनी गई।"
                                    }, modifier = Modifier.weight(1f)) {
                                        Text("${speed}x")
                                    }
                                }
                            }
                        }
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text("✨ AUTO AESTHETIC SLOW-MO", style = MaterialTheme.typography.titleSmall)
                                Text("हर 12 सेकंड में 2.5 सेकंड का smooth 0.5x slow-motion moment।", style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(checked = aestheticSlowMotion, onCheckedChange = { aestheticSlowMotion = it; message = if (it) "Aesthetic slow-motion ON" else "Aesthetic slow-motion OFF" })
                        }
                    }
                }

                Card {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("🎨 VIDEO FILTERS", style = MaterialTheme.typography.titleMedium)
                        Text("चुना हुआ filter export की गई वीडियो पर लागू होगा।", style = MaterialTheme.typography.bodySmall)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Original", "B&W", "Negative").forEach { filter ->
                                if (selectedFilter == filter) {
                                    Button(onClick = { selectedFilter = filter }, modifier = Modifier.weight(1f)) { Text(filter) }
                                } else {
                                    OutlinedButton(onClick = { selectedFilter = filter; message = "$filter filter चुना गया।" }, modifier = Modifier.weight(1f)) { Text(filter) }
                                }
                            }
                        }
                    }
                }

                Card {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("🎬 CINEMATIC ZOOM", style = MaterialTheme.typography.titleMedium)
                        Text("Export में हल्का zoom effect लागू होगा। ज्यादा zoom से किनारे कट सकते हैं।", style = MaterialTheme.typography.bodySmall)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Off", "1.1x", "1.2x").forEach { zoom ->
                                if (selectedZoom == zoom) {
                                    Button(onClick = { selectedZoom = zoom }, modifier = Modifier.weight(1f)) { Text(zoom) }
                                } else {
                                    OutlinedButton(onClick = { selectedZoom = zoom; message = "$zoom zoom चुना गया।" }, modifier = Modifier.weight(1f)) { Text(zoom) }
                                }
                            }
                        }
                    }
                }

                Card {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("CREATOR WATERMARK", style = MaterialTheme.typography.titleMedium)
                        Text("Export की गई वीडियो पर अपना creator नाम दिखाएँ।", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = watermarkText,
                            onValueChange = {
                                watermarkText = it.take(24)
                                creatorPrefs.edit().putString("watermark_text", watermarkText).apply()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Watermark नाम") },
                            singleLine = true,
                            enabled = includeWatermark
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(if (includeWatermark) "Watermark ON" else "Watermark OFF")
                            Switch(
                                checked = includeWatermark,
                                onCheckedChange = {
                                    includeWatermark = it
                                    creatorPrefs.edit().putBoolean("include_watermark", it).apply()
                                }
                            )
                        }
                    }
                }

                Card {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("✨ SOFT FOCUS BLUR", style = MaterialTheme.typography.titleMedium)
                        Text("यह effect पूरी चुनी हुई clip पर लगेगा। Blur बढ़ाने से export में समय और फोन की processing बढ़ सकती है।", style = MaterialTheme.typography.bodySmall)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Off", "Soft", "Strong").forEach { blur ->
                                if (selectedBlur == blur) {
                                    Button(onClick = { selectedBlur = blur }, modifier = Modifier.weight(1f)) { Text(blur) }
                                } else {
                                    OutlinedButton(onClick = { selectedBlur = blur; message = "$blur blur चुना गया।" }, modifier = Modifier.weight(1f)) { Text(blur) }
                                }
                            }
                        }
                    }
                }

                Card {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "क्लिप की सीमा (सेकंड)",
                            style = MaterialTheme.typography.titleMedium
                        )

                        OutlinedTextField(
                            value = startText,
                            onValueChange = {
                                startText = it.filter(Char::isDigit)
                            },
                            label = { Text("शुरुआत") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = endText,
                            onValueChange = {
                                endText = it.filter(Char::isDigit)
                            },
                            label = { Text("अंत") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Button(
                            enabled = durationMs > 0 && !busy,
                            onClick = {
                                startText = "0"
                                endText = minOf(30L, durationMs / 1000L).toString()
                                outputRatio = "9:16"
                                selectedSpeed = 1f
                                message = "Shorts preset तैयार: 9:16 और 30 सेकंड तक।"
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("✨ Auto Shorts Setup — 30s") }

                        Button(
                            enabled = videoUri != null && modelReady && !busy && durationMs > 0,
                            onClick = {
                                busy = true
                                message = "AI पूरी वीडियो के बोल और moments जाँच रहा है…"
                                val audioFile = File(context.cacheDir, "clipmaster_full_analysis.pcm")
                                scope.launch {
                                    try {
                                        val modelPath = SpeechModelManager.modelPath(context, selectedLanguage)
                                        val result = withContext(Dispatchers.IO) {
                                            AudioExtractor.extractClipAudio(
                                                context, videoUri!!, 0L, durationMs, audioFile
                                            )
                                            val recognizer = SpeechRecognizerHelper(context)
                                            try {
                                                recognizer.loadModel(modelPath)
                                                recognizer.recognize(audioFile)
                                            } finally {
                                                recognizer.close()
                                            }
                                        }
                                        val moment = findBestSpeechMoment(result, durationMs / 1000L)
                                        if (moment == null) {
                                            message = "इस वीडियो में साफ़ speech moments नहीं मिले। वीडियो या भाषा मॉडल जाँचें।"
                                        } else {
                                            startText = moment.first.toString()
                                            endText = moment.second.toString()
                                            outputRatio = "9:16"
                                            selectedSpeed = 1f
                                            val pack = makeCreatorPack(result, moment.first, moment.second)
                                            creatorHook = pack.first
                                            creatorTitle = pack.second
                                            creatorTags = pack.third
                                            transcript = pack.fourth
                                            speechWordsJson = result
                                            message = "AI ने संभावित अच्छा 30 सेकंड का बोलने वाला हिस्सा चुना। एक बार preview करके देखें।"
                                        }
                                    } catch (e: Exception) {
                                        message = "AI analysis नहीं हो पाया: ${e.message}"
                                    } finally {
                                        audioFile.delete()
                                        busy = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("🤖 AI Find Best Moment + Creator Pack") }
                        Text(
                            "पूरी वीडियो के speech timestamps से संभावित highlight चुनेगा। यह अभी बोलने वाले हिस्सों का विश्लेषण है, visual scene या viral होने की गारंटी नहीं।",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (creatorHook.isNotBlank()) {
                            HorizontalDivider()
                            Text("AI Hook: $creatorHook", style = MaterialTheme.typography.titleMedium)
                            Text("Title: $creatorTitle")
                            Text("Hashtags: $creatorTags")
                            OutlinedButton(
                                onClick = {
                                    val all = "Hook: $creatorHook\\nTitle: $creatorTitle\\nTags: $creatorTags"
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Creator Pack", all))
                                    message = "Hook, title और hashtags कॉपी हो गए।"
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Creator Pack Copy करें") }
                        }
                        HorizontalDivider()
                        Text("CLIP TIMELINE • BASIC EDITOR", style = MaterialTheme.typography.titleLarge)
                        Text("अभी single video clip trim, playhead और timed overlays उपलब्ध हैं। Multi-track split/merge अभी बाकी है।", style = MaterialTheme.typography.bodySmall)
                        Text("AI AUTO TIMELINE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text("Speech timestamps में pauses देखकर AI संभावित cut points सुझाएगा। सुझाव review के लिए हैं; अभी multi-clip export अगला implementation step है।", style = MaterialTheme.typography.bodySmall)
                        Button(
                            enabled = speechWordsJson.isNotBlank() && durationMs > 0 && !busy,
                            onClick = {
                                aiCutPoints = detectSpeechCutPoints(speechWordsJson, durationMs / 1000L)
                                message = if (aiCutPoints.isEmpty()) "AI को साफ़ speech pauses नहीं मिले। पहले AI Find Best Moment चलाएँ।" else "AI ने ${aiCutPoints.size} संभावित split points ढूँढे।"
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("✨ AI Detect Split Points") }
                        if (aiCutPoints.isNotEmpty()) {
                            Text("AI cut suggestions — किसी point को चुनकर clip का end set करें:", style = MaterialTheme.typography.bodySmall)
                            aiCutPoints.forEach { cutSecond ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Pause cut • ${cutSecond}s", style = MaterialTheme.typography.bodyMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        OutlinedButton(
                                            enabled = !busy && cutSecond < (endText.toLongOrNull() ?: Long.MAX_VALUE),
                                            onClick = {
                                                startText = cutSecond.toString()
                                                playheadSeconds = cutSecond.toFloat()
                                                message = "AI cut point ${cutSecond}s को clip start बनाया गया। Export से पहले range जाँचें।"
                                            }
                                        ) { Text("Start") }
                                        OutlinedButton(
                                            enabled = !busy && cutSecond > (startText.toLongOrNull() ?: 0L),
                                            onClick = {
                                                endText = cutSecond.toString()
                                                playheadSeconds = cutSecond.toFloat()
                                                message = "AI cut point ${cutSecond}s को clip end बनाया गया। Export से पहले range जाँचें।"
                                            }
                                        ) { Text("End") }
                                    }
                                }
                            }
                        }
                        Text(
                            "Playhead: ${playheadSeconds.toLong()}s / ${durationMs / 1000L}s",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = playheadSeconds.coerceIn(0f, (durationMs / 1000L).toFloat().coerceAtLeast(1f)),
                            onValueChange = { playheadSeconds = it },
                            valueRange = 0f..(durationMs / 1000L).toFloat().coerceAtLeast(1f),
                            enabled = durationMs > 0 && !busy
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                enabled = durationMs > 0 && !busy && playheadSeconds.toLong() < (endText.toLongOrNull() ?: 0L),
                                onClick = {
                                    startText = playheadSeconds.toLong().coerceAtLeast(0L).toString()
                                    message = "Timeline से clip का start point सेट हो गया।"
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Set In") }
                            OutlinedButton(
                                enabled = durationMs > 0 && !busy && playheadSeconds.toLong() > (startText.toLongOrNull() ?: 0L),
                                onClick = {
                                    endText = playheadSeconds.toLong().coerceAtMost(durationMs / 1000L).toString()
                                    message = "Timeline से clip का end point सेट हो गया।"
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Set Out") }
                        }
                        Text(
                            "Selected range: ${startText}s — ${endText}s  •  Export limit: 90s",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                enabled = durationMs > 0 && !busy && clipSegments.size < 10 &&
                                    (endText.toLongOrNull() ?: 0L) > (startText.toLongOrNull() ?: 0L) &&
                                    (endText.toLongOrNull() ?: 0L) <= durationMs / 1000L,
                                onClick = {
                                    val s = startText.toLongOrNull() ?: 0L
                                    val e = endText.toLongOrNull() ?: 0L
                                    if (clipSegments.any { s < it.endSeconds && e > it.startSeconds }) {
                                        message = "यह हिस्सा पहले से जोड़े गए segment से overlap करता है।"
                                    } else {
                                        clipSegments = (clipSegments + ClipSegment(s, e)).sortedBy { it.startSeconds }
                                        message = "Segment जोड़ा गया। कुल ${clipSegments.size} हिस्से तैयार हैं।"
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("＋ Add Segment") }
                            OutlinedButton(
                                enabled = clipSegments.isNotEmpty() && !busy,
                                onClick = { clipSegments = emptyList(); message = "Segment list साफ़ हुई।" },
                                modifier = Modifier.weight(1f)
                            ) { Text("Clear List") }
                        }
                        if (clipSegments.isNotEmpty()) {
                            Text("MULTI-CLIP QUEUE • ${clipSegments.size}/10", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            clipSegments.forEachIndexed { index, segment ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${index + 1}. ${segment.startSeconds}s – ${segment.endSeconds}s")
                                    TextButton(
                                        enabled = !busy,
                                        onClick = { clipSegments = clipSegments.filterIndexed { i, _ -> i != index } }
                                    ) { Text("Remove") }
                                }
                            }
                            Text("Export में ये हिस्से क्रम से जुड़ेंगे। Multi-clip export में timed image/B-roll और word captions फिलहाल लागू नहीं होंगे; static caption, filter और audio mix रहेंगे।", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Quick clip presets", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(15, 30, 60).forEach { seconds ->
                                OutlinedButton(
                                    enabled = durationMs > 0,
                                    onClick = {
                                        val start = startText.toLongOrNull() ?: 0L
                                        val end = minOf(
                                            durationMs / 1000L,
                                            start + seconds
                                        )
                                        endText = end.toString()
                                        message = "$seconds सेकंड का क्लिप प्रीसेट चुना गया।"
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("${seconds}s")
                                }
                            }
                        }

                        Text(
                            if (durationMs > 0)
                                "कुल अवधि: ${durationMs / 1000} सेकंड"
                            else
                                "पहले वीडियो चुनें।"
                        )

                        if (busy) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                "वीडियो प्रोसेस हो रही है। कृपया ऐप खुला रखें और export पूरा होने तक इंतज़ार करें।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Button(
                            enabled = videoUri != null && !busy && durationMs > 0,
                            onClick = {
                                val start = startText.toLongOrNull() ?: 0L
                                val end = endText.toLongOrNull() ?: 0L
                                val thermalTooHigh = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                    (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
                                        ?.currentThermalStatus
                                        ?.let { it >= PowerManager.THERMAL_STATUS_SEVERE } == true

                                if (thermalTooHigh) {
                                    message = "फोन का तापमान ज्यादा है। Export रोक दिया गया है। फोन ठंडा होने पर दोबारा कोशिश करें।"
                                } else if (
                                    (clipSegments.isEmpty() && (end <= start || end - start > 90 || end * 1000 > durationMs)) ||
                                    (clipSegments.isNotEmpty() && (
                                        clipSegments.any { it.endSeconds <= it.startSeconds || it.endSeconds * 1000L > durationMs } ||
                                        clipSegments.sumOf { it.endSeconds - it.startSeconds } > 90L
                                    ))
                                ) {
                                    message = "सभी segments सही रखें और कुल अवधि 90 सेकंड से कम रखें।"
                                } else {
                                    busy = true
                                    message = "वीडियो प्रोसेस हो रही है…"

                                    scope.launch {
                                        try {
                                            val crop = if (outputRatio != "Original") {
                                                withContext(Dispatchers.IO) {
                                                    detectFaceCrop(
                                                        context,
                                                        videoUri!!,
                                                        start * 1000,
                                                        end * 1000,
                                                        if (outputRatio == "1:1") 1f else 9f / 16f
                                                    )
                                                }
                                            } else null

                                            val exportSegments = if (clipSegments.isEmpty()) listOf(ClipSegment(start, end)) else clipSegments
                                            val timedWordsBySegment = if (autoWordCaptions && modelReady) {
                                                withContext(Dispatchers.IO) {
                                                    val recognizer = SpeechRecognizerHelper(context)
                                                    try {
                                                        recognizer.loadModel(SpeechModelManager.modelPath(context, selectedLanguage))
                                                        exportSegments.mapIndexed { index, segment ->
                                                            val captionAudio = File(context.cacheDir, "clipmaster_caption_audio_$index.pcm")
                                                            try {
                                                                AudioExtractor.extractClipAudio(
                                                                    context, videoUri!!,
                                                                    segment.startSeconds * 1000L,
                                                                    segment.endSeconds * 1000L,
                                                                    captionAudio
                                                                )
                                                                recognizer.recognize(captionAudio)
                                                            } finally {
                                                                captionAudio.delete()
                                                            }
                                                        }
                                                    } finally { recognizer.close() }
                                                }
                                            } else exportSegments.map { null }
                                            exportClip(
                                                context,
                                                videoUri!!,
                                                start * 1000,
                                                end * 1000,
                                                crop,
                                                selectedSpeed,
                                                outputRatio,
                                                selectedFilter,
                                                selectedZoom,
                                                selectedBlur,
                                                includeWatermark,
                                                watermarkText,
                                                captionText,
                                                visualImageUri,
                                                (visualStartText.toLongOrNull() ?: 0L) * 1000L,
                                                (visualEndText.toLongOrNull() ?: 0L) * 1000L,
                                                brollImageUri,
                                                (brollStartText.toLongOrNull() ?: 0L) * 1000L,
                                                (brollEndText.toLongOrNull() ?: 0L) * 1000L,
                                                timedWordsBySegment,
                                                captionStyle,
                                                musicUri,
                                                originalAudioVolume,
                                                musicVolume,
                                                voiceoverFile,
                                                voiceoverVolume,
                                                fadeInSeconds,
                                                fadeOutSeconds,
                                                exportSegments,
                                                aestheticSlowMotion
                                            ) { saved ->
                                                busy = false
                                                message = if (saved)
                                                    "वीडियो Movies/ClipMasterAI में सेव हो गई।"
                                                else
                                                    "एक्सपोर्ट नहीं हो पाया।"
                                            }

                                        } catch (e: Exception) {
                                            busy = false
                                            message = "प्रोसेसिंग में समस्या: ${e.message}"
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (busy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("प्रोसेसिंग…")
                            } else {
                                Text("क्लिप एक्सपोर्ट करें")
                            }
                        }
                    }
                }

                Card {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("🤖 AI Visual Storytelling • Auto Images", style = MaterialTheme.typography.titleLarge)
                        Text("Cloud Semantic AI transcript ka meaning samajhkar scenes aur image prompts chun sakta hai. Endpoint blank ho to local keyword fallback chalega; cloud feature tabhi live hoga jab secured Worker deploy karke endpoint set kiya ho.")
                        OutlinedTextField(
                            value = semanticEndpoint,
                            onValueChange = { value ->
                                semanticEndpoint = value
                                context.getSharedPreferences("clipmaster_settings", Context.MODE_PRIVATE).edit().putString("semantic_endpoint", value.trim()).apply()
                            },
                            label = { Text("Protected Cloud AI endpoint (HTTPS)") },
                            placeholder = { Text("https://your-secured-worker.example") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Text("Sirf HTTPS secured endpoint use karein. Public/unprotected URL ya API secret yahan na daalein. Cloud AI deploy na ho to local fallback hi chalega.", style = MaterialTheme.typography.bodySmall)
                        Button(
                            onClick = {
                                scope.launch {
                                    autoVisualBusy = true
                                    try {
                                        val clipStart = startText.toLongOrNull() ?: 0L
                                        val clipLength = ((endText.toLongOrNull() ?: 30L) - clipStart).coerceAtLeast(1L)
                                        var scenes: List<SemanticSceneClient.Scene> = emptyList()
                                        var cloudFallbackReason = ""
                                        if (semanticEndpoint.isNotBlank()) {
                                            message = "Cloud AI scenes analyze kar raha hai…"
                                            scenes = try {
                                                withContext(Dispatchers.IO) {
                                                    SemanticSceneClient.analyze(semanticEndpoint.trim(), transcript, speechWordsJson, clipLength.toDouble(), clipStart.toDouble())
                                                }
                                            } catch (cloudError: Exception) {
                                                cloudFallbackReason = cloudError.message ?: "Cloud AI unavailable"
                                                emptyList()
                                            }
                                        }
                                        val useCloud = scenes.isNotEmpty()
                                        val chosen = if (useCloud) scenes.take(2).map { it.sceneTitle to it.visualQuery } else visualIdeas.take(2)
                                        if (chosen.isEmpty()) {
                                            message = "Pehle AI Speech-to-Text chalao, taaki transcript se scenes ban saken."
                                        } else {
                                            val found = withContext(Dispatchers.IO) { chosen.map { idea -> downloadCommonsImage(context, idea.second) } }
                                            fun timing(index: Int): Pair<Long, Long>? {
                                                if (useCloud) {
                                                    val scene = scenes.getOrNull(index) ?: return null
                                                    val first = scene.startSec.toLong().coerceIn(0L, clipLength - 1L)
                                                    val last = scene.endSec.toLong().coerceIn(first + 1L, clipLength)
                                                    return first to last
                                                }
                                                return if (speechWordsJson.isNotBlank()) findVisualMoment(speechWordsJson, chosen[index].second, clipStart, clipLength) else null
                                            }
                                            val t1 = if (chosen.isNotEmpty()) timing(0) else null
                                            val t2 = if (chosen.size > 1) timing(1) else null
                                            if (found.getOrNull(0) != null) {
                                                visualImageUri = found[0]
                                                visualImageName = "Auto image 1 • " + chosen[0].first
                                                visualStartText = (t1?.first ?: 2L).toString()
                                                visualEndText = (t1?.second ?: minOf(7L, clipLength)).toString()
                                            }
                                            if (found.getOrNull(1) != null) {
                                                brollImageUri = found[1]
                                                brollImageName = "Auto image 2 • " + chosen[1].first
                                                brollStartText = (t2?.first ?: minOf(8L, clipLength - 1L).coerceAtLeast(0L)).toString()
                                                brollEndText = (t2?.second ?: minOf(13L, clipLength)).toString()
                                            }
                                            val count = found.count { it != null }
                                            message = if (count > 0) {
                                                count.toString() + " relevant images " + (if (useCloud) "Cloud Semantic AI" else "local fallback") + " se timeline par add ho gayi." +
                                                    (if (!useCloud && cloudFallbackReason.isNotBlank()) " (Cloud AI unavailable: $cloudFallbackReason)" else "")
                                            } else {
                                                "Images nahi mil paayi. Internet connection check karein." +
                                                    (if (cloudFallbackReason.isNotBlank()) " Cloud AI: $cloudFallbackReason" else "")
                                            }
                                        }
                                    } catch (error: Exception) {
                                        message = "Auto images mein problem: " + (error.message ?: "unknown error")
                                    } finally {
                                        autoVisualBusy = false
                                    }
                                }
                            },
                            enabled = !autoVisualBusy && transcript.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (autoVisualBusy) "AI scenes aur images search ho rahi hain…" else "✨ Auto Find & Add Images")
                        }
                        Text(visualImageName, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(value = visualStartText, onValueChange = { visualStartText = it.filter(Char::isDigit) }, label = { Text("Image 1 start (sec)") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = visualEndText, onValueChange = { visualEndText = it.filter(Char::isDigit) }, label = { Text("Image 1 end (sec)") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        Text("🎬 Second B-roll: $brollImageName", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(value = brollStartText, onValueChange = { brollStartText = it.filter(Char::isDigit) }, label = { Text("Image 2 start (sec)") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = brollEndText, onValueChange = { brollEndText = it.filter(Char::isDigit) }, label = { Text("Image 2 end (sec)") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        Text("Images Wikimedia Commons se aayengi; availability topic aur internet par depend karegi.", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Card {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("🎧 AUDIO STUDIO", style = MaterialTheme.typography.titleLarge)
                        Text("Gallery से music जोड़ें और दोनों audio tracks का volume export से पहले balance करें।", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { musicPicker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                            Text("🎵 Background Music चुनें")
                        }
                        Text(musicName, style = MaterialTheme.typography.bodySmall)
                        if (musicUri != null) {
                            OutlinedButton(onClick = { musicUri = null; musicName = "कोई background music नहीं चुना" }, modifier = Modifier.fillMaxWidth()) {
                                Text("Music हटाएँ")
                            }
                        }
                        Text("Original video audio: ${(originalAudioVolume * 100).toInt()}%")
                        Slider(value = originalAudioVolume, onValueChange = { originalAudioVolume = it }, valueRange = 0f..1f)
                        Text("Background music: ${(musicVolume * 100).toInt()}%")
                        Slider(value = musicVolume, onValueChange = { musicVolume = it }, valueRange = 0f..1f)
                        Text("Music clip की अवधि तक loop होगा।")
                        Text("Fade In: ${fadeInSeconds.toInt()} sec")
                        Slider(value = fadeInSeconds, onValueChange = { fadeInSeconds = it }, valueRange = 0f..5f, steps = 4)
                        Text("Fade Out: ${fadeOutSeconds.toInt()} sec")
                        Slider(value = fadeOutSeconds, onValueChange = { fadeOutSeconds = it }, valueRange = 0f..5f, steps = 4)
                        HorizontalDivider()
                        Text("🎙️ Voice-over Recording", style = MaterialTheme.typography.titleMedium)
                        Text(voiceoverName, style = MaterialTheme.typography.bodySmall)
                        if (isRecordingVoiceover) {
                            Button(onClick = {
                                try {
                                    voiceRecorder?.stop()
                                    voiceRecorder?.reset()
                                    voiceRecorder?.release()
                                    voiceRecorder = null
                                    isRecordingVoiceover = false
                                    voiceoverName = "Voice-over तैयार है"
                                    message = "Voice-over रिकॉर्ड हो गया; export में mix होगा।"
                                } catch (e: Exception) {
                                    voiceRecorder?.release()
                                    voiceRecorder = null
                                    isRecordingVoiceover = false
                                    voiceoverFile?.delete()
                                    voiceoverFile = null
                                    voiceoverName = "Recording सेव नहीं हुई"
                                    message = "Recording पूरी नहीं हो पाई। दोबारा रिकॉर्ड करें।"
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("⏹ Recording Stop करें") }
                        } else {
                            OutlinedButton(onClick = {
                                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    audioPermission.launch(Manifest.permission.RECORD_AUDIO)
                                } else audioPermission.launch(Manifest.permission.RECORD_AUDIO)
                            }, modifier = Modifier.fillMaxWidth()) { Text("🎙️ Voice-over रिकॉर्ड करें") }
                        }
                        if (voiceoverFile != null && !isRecordingVoiceover) {
                            Text("Voice-over Volume: ${(voiceoverVolume * 100).toInt()}%")
                            Slider(value = voiceoverVolume, onValueChange = { voiceoverVolume = it }, valueRange = 0f..1f)
                            OutlinedButton(onClick = { voiceoverFile?.delete(); voiceoverFile = null; voiceoverName = "कोई voice-over रिकॉर्ड नहीं" }, modifier = Modifier.fillMaxWidth()) { Text("Voice-over हटाएँ") }
                        }
                        Text("Fade controls background music और original audio पर लागू होंगे। Voice-over clip की शुरुआत से चलेगा।", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Card {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Animated Roman Hindi Captions", style = MaterialTheme.typography.titleLarge)
                        Text("हिंदी आवाज़ के शब्द English अक्षरों में, बोलने के समय के साथ एक-एक करके रंगीन highlight होंगे।", style = MaterialTheme.typography.bodySmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = autoWordCaptions, onCheckedChange = { autoWordCaptions = it })
                            Text("Export के समय auto word-sync captions")
                        }
                        Text("Hindi model से Roman Hindi और English model से English words मिलेंगे।", style = MaterialTheme.typography.bodySmall)
                        Text("Caption Style", style = MaterialTheme.typography.titleMedium)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Yellow Pop", "Cyan Glow", "Classic").forEach { style ->
                                if (captionStyle == style) {
                                    Button(onClick = { captionStyle = style }, modifier = Modifier.weight(1f)) { Text(style) }
                                } else {
                                    OutlinedButton(onClick = { captionStyle = style }, modifier = Modifier.weight(1f)) { Text(style) }
                                }
                            }
                        }
                        HorizontalDivider()
                        Text("Premium Caption Overlay", style = MaterialTheme.typography.titleLarge)
                        Text("अपना छोटा कैप्शन लिखें; यह पूरी क्लिप पर नीचे स्टाइल में दिखेगा।", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = captionText,
                            onValueChange = { captionText = it.take(90) },
                            label = { Text("वीडियो कैप्शन / Hook") },
                            placeholder = { Text("जैसे: अंत तक देखना! 🔥") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2
                        )
                        Text("Auto word-sync subtitles उपलब्ध हैं; नीचे लिखा Hook पूरी क्लिप पर fixed overlay की तरह दिखेगा।", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Card {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "AI Speech-to-Text",
                            style = MaterialTheme.typography.titleLarge
                        )

                        Text("भाषा चुनें")

                        Box {
                            OutlinedButton(
                                onClick = { languageMenu = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (selectedLanguage ==
                                        SpeechModelManager.Language.HINDI
                                    ) "हिंदी" else "English"
                                )
                            }

                            DropdownMenu(
                                expanded = languageMenu,
                                onDismissRequest = {
                                    languageMenu = false
                                }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("हिंदी") },
                                    onClick = {
                                        selectedLanguage =
                                            SpeechModelManager.Language.HINDI
                                        languageMenu = false
                                    }
                                )

                                DropdownMenuItem(
                                    text = { Text("English") },
                                    onClick = {
                                        selectedLanguage =
                                            SpeechModelManager.Language.ENGLISH
                                        languageMenu = false
                                    }
                                )
                            }
                        }

                        Text(
                            if (modelReady)
                                "भाषा मॉडल डाउनलोड है।"
                            else
                                "पहले भाषा मॉडल डाउनलोड करें।"
                        )

                        Button(
                            enabled = !busy && !modelReady,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    downloadProgress = 0
                                    message = "भाषा मॉडल डाउनलोड हो रहा है…"

                                    try {
                                        SpeechModelManager.downloadModel(
                                            context,
                                            selectedLanguage
                                        ) { progress ->
                                            downloadProgress = progress
                                        }

                                        modelReady = true
                                        message = "भाषा मॉडल तैयार है।"
                                    } catch (e: Exception) {
                                        message = "डाउनलोड नहीं हुआ: ${e.message}"
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (modelReady)
                                    "मॉडल डाउनलोड हो चुका है"
                                else
                                    "Download Language Model"
                            )
                        }

                        if (downloadProgress > 0 && downloadProgress < 100) {
                            LinearProgressIndicator(
                                progress = { downloadProgress / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("$downloadProgress%")
                        }

                        Button(
                            enabled = videoUri != null &&
                                modelReady &&
                                !busy &&
                                durationMs > 0,
                            onClick = {
                                val start = startText.toLongOrNull() ?: 0L
                                val end = endText.toLongOrNull() ?: 0L

                                if (
                                    end <= start ||
                                    end - start > 90 ||
                                    end * 1000 > durationMs
                                ) {
                                    message = "पहले सही Start और End चुनें।"
                                } else {
                                    scope.launch {
                                        busy = true
                                        transcript = ""
                                        message = "ऑडियो पहचाना जा रहा है…"

                                        val audioFile = File(
                                            context.cacheDir,
                                            "clipmaster_audio.pcm"
                                        )

                                        try {
                                            val path = SpeechModelManager.modelPath(
                                                context,
                                                selectedLanguage
                                            )

                                            
val result = withContext(Dispatchers.IO) {
    AudioExtractor.extractClipAudio(
        context,
        videoUri!!,
        start * 1000,
        end * 1000,
        audioFile
    )

    val recognizer = SpeechRecognizerHelper(context)

    try {
        recognizer.loadModel(path)
        val json = recognizer.recognize(audioFile)
        JSONObject(json).optString("text").ifBlank { json }
    } finally {
        recognizer.close()
    }
}

                                            transcript = result.ifBlank {
                                                "कोई आवाज़ पहचान नहीं पाई।"
                                            }
                                            message = "Transcription पूरी हुई।"

                                        } catch (e: Exception) {
                                            message = "पहचान नहीं हो पाई: ${e.message}"
                                        } finally {
                                            audioFile.delete()
                                            busy = false
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Transcribe Selected Clip")
                        }

                        if (transcript.isNotBlank()) {
                            HorizontalDivider()
                            Text("पहचाना गया टेक्स्ट")
                            Text(transcript)
                            OutlinedButton(
                                onClick = {
                                    val clipboard = context.getSystemService(
                                        Context.CLIPBOARD_SERVICE
                                    ) as ClipboardManager
                                    clipboard.setPrimaryClip(
                                        ClipData.newPlainText("ClipMaster transcript", transcript)
                                    )
                                    message = "ट्रांसक्रिप्ट कॉपी हो गया।"
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("ट्रांसक्रिप्ट कॉपी करें")
                            }
                        }
                    }
                }

                if (busy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("STUDIO STATUS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(message, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                Text(
                    "नोट: पहली बार भाषा मॉडल डाउनलोड करने के लिए इंटरनेट चाहिए।",
                    style = MaterialTheme.typography.bodySmall
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                Text(
                    "Created by Manish SWM",
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}



private fun downloadCommonsImage(context: Context, query: String): Uri? {
    var connection: java.net.HttpURLConnection? = null
    return try {
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        val api = java.net.URL("https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=filetype%3Abitmap%20$encoded&gsrnamespace=6&gsrlimit=1&prop=imageinfo&iiprop=url&iiurlwidth=900&format=json")
        connection = (api.openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("User-Agent", "ClipMasterAI/1.0 (Android video editor)")
        }
        val response = connection.inputStream.bufferedReader().use { it.readText() }
        val pages = JSONObject(response).optJSONObject("query")?.optJSONObject("pages") ?: return null
        val keys = pages.keys()
        if (!keys.hasNext()) return null
        val page = pages.optJSONObject(keys.next()) ?: return null
        val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: return null
        val imageUrl = info.optString("thumburl", info.optString("url", ""))
        if (imageUrl.isBlank()) return null
        var imageConnection: java.net.HttpURLConnection? = null
        try {
            imageConnection = (java.net.URL(imageUrl).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 20000
                setRequestProperty("User-Agent", "ClipMasterAI/1.0")
            }
            val file = File(context.cacheDir, "auto_visual_${System.currentTimeMillis()}.jpg")
            imageConnection.inputStream.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
            if (file.length() > 0L) Uri.fromFile(file) else null
        } finally {
            imageConnection?.disconnect()
        }
    } catch (_: Exception) {
        null
    } finally {
        connection?.disconnect()
    }
}

private fun findVisualMoment(json: String, query: String, clipStart: Long, clipLength: Long): Pair<Long, Long>? {
    val tokens = when {
        query.contains("classroom") -> listOf("school", "स्कूल", "विद्यालय", "पढ़ाई", "पढ़ाई", "student", "class")
        query.contains("food") -> listOf("खाना", "भोजन", "food", "eat", "खाया", "cook")
        query.contains("river") -> listOf("पानी", "water", "नदी", "river", "समुद्र", "समुंदर")
        query.contains("rain") -> listOf("बारिश", "बारिस", "rain", "बादल", "cloud")
        query.contains("family") -> listOf("घर", "मकान", "home", "house", "परिवार", "family")
        query.contains("business") -> listOf("पैसा", "धन", "money", "कमाई", "business", "व्यापार")
        query.contains("smartphone") -> listOf("मोबाइल", "फोन", "mobile", "phone", "कंप्यूटर", "computer")
        query.contains("sports") -> listOf("खेल", "क्रिकेट", "football", "मैच", "game", "खिलाड़ी")
        query.contains("forest") -> listOf("पेड़", "पेड़", "जंगल", "forest", "tree", "nature", "प्रकृति")
        query.contains("travel") -> listOf("यात्रा", "सफर", "travel", "गाड़ी", "गाड़ी", "car", "train")
        else -> emptyList()
    }
    if (tokens.isEmpty()) return null
    val words = try { JSONObject(json).optJSONArray("result") ?: return null } catch (_: Exception) { return null }
    for (i in 0 until words.length()) {
        val item = words.optJSONObject(i) ?: continue
        val word = item.optString("word", "").lowercase().trim()
        if (tokens.any { word.contains(it) || (word.length >= 3 && it.contains(word)) }) {
            val absoluteStart = item.optDouble("start", -1.0)
            if (absoluteStart < clipStart || absoluteStart < 0.0) continue
            val relative = (absoluteStart - clipStart).toLong().coerceIn(0L, clipLength - 1L)
            val end = minOf(clipLength, relative + 5L).coerceAtLeast(relative + 1L)
            return Pair(relative, end)
        }
    }
    return null
}

private fun suggestVisualSearchTerms(transcript: String): List<Pair<String, String>> {
    val text = transcript.lowercase()
    val rules = listOf(
        listOf("school", "स्कूल", "विद्यालय", "पढ़ाई", "पढ़ाई") to ("School / classroom" to "students studying in classroom"),
        listOf("खाना", "भोजन", "food", "eat", "खाया") to ("Food / cooking" to "food preparation close up"),
        listOf("पानी", "water", "नदी", "river", "समुद्र", "समुंदर") to ("Water / nature" to "flowing river nature scenery"),
        listOf("बारिश", "बारिस", "rain", "बादल", "cloud") to ("Rain / weather" to "rain falling cinematic scenery"),
        listOf("घर", "मकान", "home", "house", "परिवार", "family") to ("Home / family" to "warm family home scene"),
        listOf("पैसा", "धन", "money", "कमाई", "business", "व्यापार") to ("Money / business" to "small business working scene"),
        listOf("मोबाइल", "फोन", "mobile", "phone", "कंप्यूटर", "computer") to ("Technology" to "smartphone technology close up"),
        listOf("खेल", "क्रिकेट", "football", "मैच", "game", "खिलाड़ी") to ("Sports" to "sports action stadium"),
        listOf("पेड़", "पेड़", "जंगल", "forest", "tree", "nature", "प्रकृति") to ("Nature" to "green forest nature landscape"),
        listOf("यात्रा", "सफर", "travel", "गाड़ी", "गाड़ी", "car", "train") to ("Travel / transport" to "road trip scenic travel")
    )
    return rules.filter { rule -> rule.first.any { keyword -> text.contains(keyword) } }
        .map { it.second }.distinct().take(4)
}


private fun detectSpeechCutPoints(json: String, durationSeconds: Long): List<Long> {
    val words = try { JSONObject(json).optJSONArray("result") ?: return emptyList() } catch (_: Exception) { return emptyList() }
    val spoken = (0 until words.length()).mapNotNull { index ->
        val item = words.optJSONObject(index) ?: return@mapNotNull null
        val start = item.optDouble("start", -1.0)
        val end = item.optDouble("end", -1.0)
        if (start >= 0.0 && end > start) start to end else null
    }.sortedBy { it.first }
    if (spoken.size < 2) return emptyList()
    val cuts = mutableListOf<Long>()
    var lastBoundary = 0L
    for (index in 0 until spoken.lastIndex) {
        val currentEnd = spoken[index].second
        val nextStart = spoken[index + 1].first
        val gap = nextStart - currentEnd
        val candidate = ((currentEnd + nextStart) / 2.0).toLong()
        if (gap >= 1.15 && candidate - lastBoundary >= 4L && durationSeconds - candidate >= 4L) {
            cuts.add(candidate)
            lastBoundary = candidate
        }
    }
    return cuts.distinct().take(12)
}

private fun findBestSpeechMoment(json: String, durationSeconds: Long): Pair<Long, Long>? {
    val words = try {
        JSONObject(json).optJSONArray("result") ?: return null
    } catch (_: Exception) { return null }
    if (words.length() == 0) return null
    val items = mutableListOf<Triple<Double, Double, String>>()
    for (i in 0 until words.length()) {
        val item = words.optJSONObject(i) ?: continue
        val start = item.optDouble("start", -1.0)
        val end = item.optDouble("end", -1.0)
        val word = item.optString("word", "").lowercase()
        if (start >= 0 && end > start && word.isNotBlank()) items.add(Triple(start, end, word))
    }
    if (items.isEmpty()) return null
    val length = minOf(30L, durationSeconds.coerceAtLeast(1L))
    val step = 5L
    val exciting = listOf(
        "लेकिन", "क्योंकि", "देखो", "सुनो", "अचानक", "सच", "कमाल", "गलती",
        "रहस्य", "खास", "मजेदार", "सोचो", "मिला", "जीत", "हार", "बड़ा",
        "but", "because", "wait", "secret", "amazing", "crazy", "mistake",
        "truth", "important", "wow", "finally", "never", "best", "why", "how"
    )
    var bestStart = 0L
    var bestScore = Double.NEGATIVE_INFINITY
    var start = 0L
    while (start + length <= durationSeconds || (durationSeconds <= length && start == 0L)) {
        val end = minOf(durationSeconds, start + length)
        val inWindow = items.filter { it.first >= start && it.first < end }
        val keywordHits = inWindow.count { w -> exciting.any { key -> w.third.contains(key) } }
        val duration = (end - start).coerceAtLeast(1L).toDouble()
        val speechRate = inWindow.size / duration
        val score = inWindow.size + keywordHits * 2.5 + speechRate * 5.0
        if (inWindow.size >= 5 && score > bestScore) {
            bestScore = score
            bestStart = start
        }
        if (durationSeconds <= length) break
        start += step
    }
    if (bestScore == Double.NEGATIVE_INFINITY) return null
    return Pair(bestStart, minOf(durationSeconds, bestStart + length))
}

private fun makeCreatorPack(
    json: String,
    startSeconds: Long,
    endSeconds: Long
): Quadruple<String, String, String, String> {
    val words = JSONObject(json).optJSONArray("result") ?: return Quadruple(
        "यहाँ से शुरू करें", "इस वीडियो का खास पल", "#Shorts #Reels #Hindi", ""
    )
    val selected = mutableListOf<String>()
    for (i in 0 until words.length()) {
        val item = words.optJSONObject(i) ?: continue
        val at = item.optDouble("start", -1.0)
        if (at >= startSeconds && at < endSeconds) {
            val word = item.optString("word", "").trim()
            if (word.isNotBlank()) selected.add(word)
        }
    }
    val text = selected.joinToString(" ")
    val clean = text.replace(Regex("\\s+"), " ").trim()
    val title = clean.split(" ").take(9).joinToString(" ").ifBlank { "वीडियो का सबसे खास पल" }
        .let { if (it.length > 58) it.take(55) + "..." else it }
    val hook = clean.split(" ").take(6).joinToString(" ").ifBlank { "आखिर में क्या हुआ?" }
    val tags = "#Shorts #YouTubeShorts #Reels #Hindi #ViralVideo"
    return Quadruple(hook, title, tags, clean)
}

private data class Quadruple<A, B, C, D>(
    val first: A, val second: B, val third: C, val fourth: D
)


@UnstableApi
private class TimedImageOverlay(
    private val image: Bitmap,
    private val startUs: Long,
    private val endUs: Long
) : BitmapOverlay() {
    private val empty = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
    override fun getBitmap(presentationTimeUs: Long): Bitmap =
        if (presentationTimeUs in startUs..endUs) image else empty

    override fun getOverlaySettings(presentationTimeUs: Long): androidx.media3.common.OverlaySettings {
        val progress = ((presentationTimeUs - startUs).toFloat() / 450_000f).coerceIn(0f, 1f)
        val remaining = ((endUs - presentationTimeUs).toFloat() / 250_000f).coerceIn(0f, 1f)
        val scale = 0.38f + 0.07f * progress
        return StaticOverlaySettings.Builder()
            .setScale(scale, scale)
            .setBackgroundFrameAnchor(0f, 0.42f)
            .setOverlayFrameAnchor(0f, 0f)
            .setAlphaScale(minOf(progress, remaining).coerceIn(0f, 1f))
            .build()
    }

    override fun release() {
        super.release()
        if (!image.isRecycled) image.recycle()
        if (!empty.isRecycled) empty.recycle()
    }
}

private fun detectFaceCrop(
    context: Context,
    uri: Uri,
    startMs: Long,
    endMs: Long,
    targetRatio: Float
): Crop {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .build()
        val detector = FaceDetection.getClient(options)

        val centersX = mutableListOf<Float>()
        val centersY = mutableListOf<Float>()
        var frameWidth = 0
        var frameHeight = 0

        try {
            // Sample several points across the selected clip so one opening
            // frame does not decide the crop for the entire video.
            for (i in 0 until 7) {
                val sampleMs = startMs +
                    ((endMs - startMs).coerceAtLeast(0L) * i / 6L)
                val bitmap = retriever.getFrameAtTime(
                    sampleMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST
                ) ?: continue

                try {
                    frameWidth = bitmap.width
                    frameHeight = bitmap.height
                    val faces = Tasks.await(
                        detector.process(InputImage.fromBitmap(bitmap, 0))
                    )
                    val face = faces.maxByOrNull {
                        it.boundingBox.width() * it.boundingBox.height()
                    }
                    if (face != null) {
                        centersX.add(
                            (face.boundingBox.centerX().toFloat() / bitmap.width)
                                .coerceIn(0f, 1f)
                        )
                        centersY.add(
                            (face.boundingBox.centerY().toFloat() / bitmap.height)
                                .coerceIn(0f, 1f)
                        )
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        } finally {
            detector.close()
        }

        // If no face is found, use the center. Still apply a real 9:16 output.
        if (frameWidth <= 0 || frameHeight <= 0) {
            val probe = retriever.getFrameAtTime(
                startMs * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST
            )
            if (probe != null) {
                frameWidth = probe.width
                frameHeight = probe.height
                probe.recycle()
            }
        }
        if (frameWidth <= 0 || frameHeight <= 0) {
            return Crop(-1f, 1f, -1f, 1f)
        }

        fun median(values: List<Float>): Float {
            if (values.isEmpty()) return 0.5f
            val sorted = values.sorted()
            return sorted[sorted.size / 2]
        }

        val centerX = median(centersX)
        val centerY = median(centersY)
        val sourceRatio = frameWidth.toFloat() / frameHeight.toFloat()
        if (sourceRatio > targetRatio) {
            val halfWidth = targetRatio / sourceRatio
            val center = centerX * 2f - 1f
            val left = (center - halfWidth)
                .coerceIn(-1f, 1f - 2f * halfWidth)
            return Crop(left, left + 2f * halfWidth, -1f, 1f)
        }

        if (sourceRatio < targetRatio) {
            val halfHeight = sourceRatio / targetRatio
            val center = 1f - centerY * 2f
            val bottom = (center - halfHeight)
                .coerceIn(-1f, 1f - 2f * halfHeight)
            return Crop(-1f, 1f, bottom, bottom + 2f * halfHeight)
        }

        return Crop(-1f, 1f, -1f, 1f)
    } finally {
        retriever.release()
    }
}

@OptIn(UnstableApi::class)
private fun exportClip(
    context: Context,
    uri: Uri,
    startMs: Long,
    endMs: Long,
    crop: Crop?,
    speed: Float,
    outputRatio: String,
    selectedFilter: String,
    selectedZoom: String,
    selectedBlur: String,
    includeWatermark: Boolean,
    watermarkText: String,
    captionText: String,
    visualImageUri: Uri?,
    visualStartMs: Long,
    visualEndMs: Long,
    brollImageUri: Uri?,
    brollStartMs: Long,
    brollEndMs: Long,
    timedWordsBySegment: List<String?>,
    captionStyle: String,
    musicUri: Uri?,
    originalAudioVolume: Float,
    musicVolume: Float,
    voiceoverFile: File?,
    voiceoverVolume: Float,
    fadeInSeconds: Float,
    fadeOutSeconds: Float,
    segments: List<ClipSegment>,
    aestheticSlowMotion: Boolean,
    onDone: (Boolean) -> Unit
) {
    val output = File(
        context.cacheDir,
        "clipmaster_${System.currentTimeMillis()}.mp4"
    )

    val safeSegments = segments.filter { it.endSeconds > it.startSeconds }
    if (safeSegments.isEmpty()) { onDone(false); return }
    val mediaItems = safeSegments.map { segment ->
        MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(segment.startSeconds * 1000L)
                    .setEndPositionMs(segment.endSeconds * 1000L)
                    .build()
            )
            .build()
    }
    val isMultiClip = mediaItems.size > 1

    val videoEffects = mutableListOf<androidx.media3.common.Effect>()
    if (crop != null) videoEffects.add(crop)
    if (outputRatio != "Original") {
        val outputHeight = if (outputRatio == "1:1") 1080 else 1920
        videoEffects.add(Presentation.createForWidthAndHeight(1080, outputHeight, Presentation.LAYOUT_SCALE_TO_FIT))
    }
    when (selectedFilter) {
        "B&W" -> videoEffects.add(RgbFilter.createGrayscaleFilter())
        "Negative" -> videoEffects.add(RgbFilter.createInvertedFilter())
    }
    val zoomScale = when (selectedZoom) {
        "1.1x" -> 1.1f
        "1.2x" -> 1.2f
        else -> 1f
    }
    if (zoomScale > 1f) {
        videoEffects.add(ScaleAndRotateTransformation.Builder().setScale(zoomScale, zoomScale).build())
    }
    when (selectedBlur) {
        "Soft" -> videoEffects.add(GaussianBlur(4f))
        "Strong" -> videoEffects.add(GaussianBlur(8f))
    }
    if (includeWatermark && watermarkText.isNotBlank()) {
        val watermark = SpannableString(watermarkText.trim())
        watermark.setSpan(ForegroundColorSpan(Color.WHITE), 0, watermark.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        watermark.setSpan(BackgroundColorSpan(Color.argb(150, 12, 12, 24)), 0, watermark.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        watermark.setSpan(StyleSpan(Typeface.BOLD), 0, watermark.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        val watermarkSettings = StaticOverlaySettings.Builder()
            .setBackgroundFrameAnchor(0.82f, 0.82f)
            .setOverlayFrameAnchor(0f, 0f)
            .setAlphaScale(0.82f)
            .build()
        videoEffects.add(OverlayEffect(listOf(TextOverlay.createStaticTextOverlay(watermark, watermarkSettings))))
    }
    if (captionText.isNotBlank()) {
        val styledCaption = SpannableString(captionText.trim())
        styledCaption.setSpan(ForegroundColorSpan(Color.WHITE), 0, styledCaption.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        styledCaption.setSpan(BackgroundColorSpan(Color.argb(210, 20, 20, 28)), 0, styledCaption.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        styledCaption.setSpan(StyleSpan(Typeface.BOLD), 0, styledCaption.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        val captionSettings = StaticOverlaySettings.Builder()
            .setBackgroundFrameAnchor(0f, -0.72f)
            .setOverlayFrameAnchor(0f, 0f)
            .build()
        videoEffects.add(OverlayEffect(listOf(TextOverlay.createStaticTextOverlay(styledCaption, captionSettings))))
    }

    val outputDurationMs = (safeSegments.sumOf { (it.endSeconds - it.startSeconds).coerceAtLeast(0L) } * 1000.0 / speed).toLong()
    val editedItems = mediaItems.mapIndexed { index, item ->
        val segment = safeSegments[index]
        val segmentStartMs = segment.startSeconds * 1000L
        val segmentEndMs = segment.endSeconds * 1000L
        val segmentEffects = videoEffects.toMutableList()

        fun addTimedImage(imageUri: Uri?, overlayStartMs: Long, overlayEndMs: Long) {
            if (imageUri == null || overlayEndMs <= overlayStartMs) return
            val visibleStartMs = maxOf(segmentStartMs, overlayStartMs)
            val visibleEndMs = minOf(segmentEndMs, overlayEndMs)
            if (visibleEndMs <= visibleStartMs) return
            try {
                val decoded = context.contentResolver.openInputStream(imageUri)?.use { BitmapFactory.decodeStream(it) }
                    ?: return
                val maxSide = 720
                val ratio = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
                val image = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * ratio).toInt().coerceAtLeast(1),
                    (decoded.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
                if (image !== decoded) decoded.recycle()
                val relativeStartUs = ((visibleStartMs - segmentStartMs) * 1000L / speed).toLong()
                val relativeEndUs = ((visibleEndMs - segmentStartMs) * 1000L / speed).toLong()
                if (relativeEndUs > relativeStartUs) {
                    segmentEffects.add(OverlayEffect(listOf(TimedImageOverlay(image, relativeStartUs, relativeEndUs))))
                } else if (!image.isRecycled) image.recycle()
            } catch (_: Exception) { }
        }

        addTimedImage(visualImageUri, visualStartMs, visualEndMs)
        addTimedImage(brollImageUri, brollStartMs, brollEndMs)

        val wordsJson = timedWordsBySegment.getOrNull(index)
        if (!wordsJson.isNullOrBlank()) {
            try {
                segmentEffects.add(OverlayEffect(listOf(TimedRomanHindiWordOverlay(wordsJson, speed, captionStyle))))
            } catch (_: Exception) { }
        }

        val segmentSpeedProvider = if (aestheticSlowMotion) aestheticSpeedProvider(speed) else constantSpeedProvider(speed)
        val audioProcessors = listOf(
            ToInt16PcmAudioProcessor(),
            GainProcessor(fadeGainProvider(originalAudioVolume, fadeInSeconds, fadeOutSeconds, outputDurationMs))
        )
        EditedMediaItem.Builder(item)
            .setSpeed(segmentSpeedProvider)
            .setEffects(Effects(audioProcessors, segmentEffects))
            .build()
    }

    val mainSequence = EditedMediaItemSequence.withAudioAndVideoFrom(editedItems)
    val composition = if (musicUri != null) {
        val musicEdited = EditedMediaItem.Builder(MediaItem.fromUri(musicUri))
            .setEffects(Effects(listOf(
                ToInt16PcmAudioProcessor(),
                GainProcessor(fadeGainProvider(musicVolume, fadeInSeconds, fadeOutSeconds, outputDurationMs))
            ), emptyList()))
            .build()
        val musicSequence = EditedMediaItemSequence.withAudioFrom(listOf(musicEdited))
            .buildUpon()
            .setIsLooping(true)
            .build()
        val voiceSequence = voiceoverFile?.takeIf { it.exists() && it.length() > 0L }?.let { file ->
            val voiceItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(file)))
                .setEffects(Effects(listOf(
                    ToInt16PcmAudioProcessor(),
                    GainProcessor(constantGainProvider(voiceoverVolume))
                ), emptyList()))
                .build()
            EditedMediaItemSequence.withAudioFrom(listOf(voiceItem))
        }
        if (voiceSequence != null) Composition.Builder(mainSequence, musicSequence, voiceSequence).build()
        else Composition.Builder(mainSequence, musicSequence).build()
    } else {
        val voiceSequence = voiceoverFile?.takeIf { it.exists() && it.length() > 0L }?.let { file ->
            val voiceItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(file)))
                .setEffects(Effects(listOf(
                    ToInt16PcmAudioProcessor(),
                    GainProcessor(constantGainProvider(voiceoverVolume))
                ), emptyList()))
                .build()
            EditedMediaItemSequence.withAudioFrom(listOf(voiceItem))
        }
        if (voiceSequence != null) Composition.Builder(mainSequence, voiceSequence).build()
        else Composition.Builder(mainSequence).build()
    }

    val transformer = Transformer.Builder(context)
        .setVideoMimeType(MimeTypes.VIDEO_H264)
        .setAudioMimeType(MimeTypes.AUDIO_AAC)
        .addListener(object : Transformer.Listener {
            override fun onCompleted(
                composition: androidx.media3.transformer.Composition,
                exportResult: ExportResult
            ) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, output.name)
                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(
                                MediaStore.Video.Media.RELATIVE_PATH,
                                "Movies/ClipMasterAI"
                            )
                            put(MediaStore.Video.Media.IS_PENDING, 1)
                        }
                    }

                    val collection =
                        MediaStore.Video.Media.getContentUri(
                            MediaStore.VOLUME_EXTERNAL_PRIMARY
                        )
                    val savedUri =
                        context.contentResolver.insert(collection, values)

                    if (savedUri != null) {
                        context.contentResolver.openOutputStream(savedUri)?.use {
                            out ->
                            FileInputStream(output).use { input ->
                                input.copyTo(out)
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val done = ContentValues().apply {
                                put(MediaStore.Video.Media.IS_PENDING, 0)
                            }
                            context.contentResolver.update(
                                savedUri, done, null, null
                            )
                        }
                        output.delete()
                        onDone(true)
                    } else {
                        onDone(false)
                    }
                } catch (_: Exception) {
                    output.delete()
                    onDone(false)
                }
            }

            override fun onError(
                composition: androidx.media3.transformer.Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                output.delete()
                onDone(false)
            }
        })
        .build()

    try {
        transformer.start(composition, output.absolutePath)
    } catch (_: Exception) {
        output.delete()
        onDone(false)
    }
}



@OptIn(UnstableApi::class)
private fun constantSpeedProvider(speed: Float): SpeedProvider = object : SpeedProvider {
    override fun getSpeed(presentationTimeUs: Long): Float = speed
    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
}

@OptIn(UnstableApi::class)
private fun aestheticSpeedProvider(baseSpeed: Float): SpeedProvider = object : SpeedProvider {
    private val cycleUs = 12_000_000L
    private val slowStartUs = 4_000_000L
    private val slowEndUs = 6_500_000L

    override fun getSpeed(presentationTimeUs: Long): Float {
        val position = presentationTimeUs.coerceAtLeast(0L) % cycleUs
        return if (position in slowStartUs until slowEndUs) baseSpeed * 0.5f else baseSpeed
    }

    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
        val safeTime = timeUs.coerceAtLeast(0L)
        val position = safeTime % cycleUs
        val delta = when {
            position < slowStartUs -> slowStartUs - position
            position < slowEndUs -> slowEndUs - position
            else -> cycleUs - position + slowStartUs
        }
        return safeTime + delta
    }
}

private fun fadeGainProvider(gain: Float, fadeInSeconds: Float, fadeOutSeconds: Float, durationMs: Long): GainProcessor.GainProvider =
    object : GainProcessor.GainProvider {
        private val safeGain = gain.coerceIn(0f, 1f)
        private val fadeInSamples = (fadeInSeconds.coerceAtLeast(0f) * 44100f).toLong()
        private val fadeOutSamples = (fadeOutSeconds.coerceAtLeast(0f) * 44100f).toLong()
        private val totalSamples = (durationMs.coerceAtLeast(0L) * 44100L) / 1000L
        override fun getGainFactorAtSamplePosition(samplePosition: Long, sampleRate: Int): Float {
            val fadeIn = (fadeInSeconds.coerceAtLeast(0f) * sampleRate).toLong()
            val fadeOut = (fadeOutSeconds.coerceAtLeast(0f) * sampleRate).toLong()
            val total = (durationMs.coerceAtLeast(0L) * sampleRate) / 1000L
            val inFactor = if (fadeIn > 0L) (samplePosition.toFloat() / fadeIn).coerceIn(0f, 1f) else 1f
            val outFactor = if (fadeOut > 0L && total > 0L) ((total - samplePosition).toFloat() / fadeOut).coerceIn(0f, 1f) else 1f
            return safeGain * minOf(inFactor, outFactor)
        }
        override fun isUnityUntil(samplePosition: Long, sampleRate: Int): Long =
            if (safeGain == 1f && fadeInSeconds <= 0f && fadeOutSeconds <= 0f) C.TIME_END_OF_SOURCE else C.TIME_UNSET
    }

private fun constantGainProvider(gain: Float): GainProcessor.GainProvider =
    object : GainProcessor.GainProvider {
        private val safeGain = gain.coerceIn(0f, 1f)
        override fun getGainFactorAtSamplePosition(samplePosition: Long, sampleRate: Int): Float = safeGain
        override fun isUnityUntil(samplePosition: Long, sampleRate: Int): Long =
            if (safeGain == 1f) C.TIME_END_OF_SOURCE else C.TIME_UNSET
    }

@UnstableApi
private class TimedRomanHindiWordOverlay(
    json: String,
    private val speed: Float,
    private val captionStyle: String
) : BitmapOverlay() {
    private data class Word(val start: Double, val end: Double, val text: String)
    private val words = try {
        val arr = JSONObject(json).optJSONArray("result")
        if (arr == null) emptyList() else (0 until arr.length()).mapNotNull { i ->
            val item = arr.optJSONObject(i) ?: return@mapNotNull null
            val s = item.optDouble("start", -1.0)
            val e = item.optDouble("end", -1.0)
            val w = item.optString("word", "").trim()
            if (s < 0 || e <= s || w.isBlank()) null else Word(s, e, romanizeHindi(w))
        }
    } catch (_: Exception) { emptyList() }
    private val bitmap = Bitmap.createBitmap(1080, 190, Bitmap.Config.ARGB_8888)
    private val canvas = android.graphics.Canvas(bitmap)
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = android.graphics.Paint.Align.CENTER
        textSize = 72f
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        setShadowLayer(5f, 0f, 3f, Color.BLACK)
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        val seconds = presentationTimeUs / 1_000_000.0 * speed
        val word = words.firstOrNull { seconds >= it.start && seconds <= it.end }
        if (word != null && word.text.isNotBlank()) {
            val pulse = 1f + (0.06f * (1f - ((seconds - word.start) / (word.end - word.start).coerceAtLeast(0.01)).toFloat()))
            canvas.save()
            canvas.scale(pulse, pulse, 540f, 100f)
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = 14f
            paint.color = Color.BLACK
            canvas.drawText(word.text, 540f, 125f, paint)
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = when (captionStyle) {
                "Cyan Glow" -> Color.rgb(70, 235, 255)
                "Classic" -> Color.WHITE
                else -> Color.rgb(255, 220, 45)
            }
            canvas.drawText(word.text, 540f, 125f, paint)
            canvas.restore()
        }
        return bitmap
    }

    override fun getOverlaySettings(presentationTimeUs: Long): androidx.media3.common.OverlaySettings =
        StaticOverlaySettings.Builder()
            .setBackgroundFrameAnchor(0f, -0.62f)
            .setOverlayFrameAnchor(0f, 0f)
            .setScale(if (captionStyle == "Classic") 0.82f else 0.9f, if (captionStyle == "Classic") 0.82f else 0.9f)
            .build()

    override fun release() {
        super.release()
        if (!bitmap.isRecycled) bitmap.recycle()
    }
}

private fun romanizeHindi(input: String): String {
    val consonants = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
        'ष' to "sh", 'स' to "s", 'ह' to "h", 'क़' to "q", 'ख़' to "kh",
        'ज़' to "z", 'ड़' to "r", 'ढ़' to "rh", 'फ़' to "f"
    )
    val marks = mapOf('ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ं' to "n", 'ँ' to "n", 'ः' to "h")
    val vowels = mapOf('अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u", 'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au")
    val out = StringBuilder()
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        val base = consonants[ch]
        if (base != null) {
            out.append(base)
            val next = input.getOrNull(i + 1)
            when {
                next == '्' -> i++
                next != null && marks.containsKey(next) -> { out.append(marks[next]); i++ }
                else -> out.append('a')
            }
        } else if (vowels.containsKey(ch)) out.append(vowels[ch])
        else if (ch != '़' && ch != '्') out.append(ch)
        i++
    }
    return out.toString().replace("aa", "a")
}
