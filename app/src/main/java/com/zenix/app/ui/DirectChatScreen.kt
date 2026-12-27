package com.zenix.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.zenix.app.model.ZenixMessage
import com.zenix.app.model.ZenixUser
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private const val MAX_PHOTOS_PER_SEND = 6
private const val MAX_VOICE_SECONDS = 90
private const val MAX_PHOTO_BASE64_CHARS = 420_000

private fun formatChatBubbleTime(ms: Long): String {
    if (ms <= 0L) return ""
    return runCatching {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
    }.getOrDefault("")
}

private fun formatVoiceDuration(seconds: Int): String {
    val safeSec = seconds.coerceAtLeast(0)
    val mins = safeSec / 60
    val secs = safeSec % 60
    return String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
}

private fun decodeImagePayloadToBitmap(raw: String): ImageBitmap? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    val base64Part = if (clean.startsWith("data:image", ignoreCase = true) && clean.contains(",")) {
        clean.substringAfter(",")
    } else if (!clean.startsWith("http://", ignoreCase = true) &&
        !clean.startsWith("https://", ignoreCase = true) &&
        !clean.startsWith("/")
    ) {
        clean
    } else {
        null
    }
    if (base64Part != null) {
        return runCatching {
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    if (clean.startsWith("/")) {
        return runCatching {
            android.graphics.BitmapFactory.decodeFile(clean)?.asImageBitmap()
        }.getOrNull()
    }
    return null
}

private fun encodeUriToCompactBase64(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        val inputStream = context.contentResolver.openInputStream(uri) ?: return null
        val original = inputStream.use { android.graphics.BitmapFactory.decodeStream(it) } ?: return null
        var maxDim = 768
        var quality = 65
        var encoded: String? = null

        repeat(4) {
            val ratio = minOf(
                maxDim.toFloat() / original.width.coerceAtLeast(1),
                maxDim.toFloat() / original.height.coerceAtLeast(1),
                1f
            )
            val targetW = (original.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (original.height * ratio).toInt().coerceAtLeast(1)
            val scaled = if (ratio < 1f) {
                android.graphics.Bitmap.createScaledBitmap(original, targetW, targetH, true)
            } else {
                original
            }
            val out = ByteArrayOutputStream()
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, out)
            val candidate = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            if (candidate.length <= MAX_PHOTO_BASE64_CHARS) {
                encoded = candidate
                return@repeat
            }
            maxDim = (maxDim * 0.72f).toInt().coerceAtLeast(320)
            quality = (quality - 12).coerceAtLeast(35)
        }
        encoded
    }.getOrNull()
}

private fun encodeAudioFileToBase64(file: File): String? {
    if (!file.exists() || file.length() <= 0L) return null
    return runCatching {
        val bytes = file.readBytes()
        if (bytes.size > 650_000) null else Base64.encodeToString(bytes, Base64.NO_WRAP)
    }.getOrNull()
}

private fun decodeAudioBase64ToTempFile(context: android.content.Context, rawAudio: String, idTag: String): File? {
    val clean = rawAudio.trim()
    if (clean.isEmpty()) return null
    val base64Part = if (clean.startsWith("data:audio", ignoreCase = true) && clean.contains(",")) {
        clean.substringAfter(",")
    } else {
        clean
    }
    return runCatching {
        val bytes = Base64.decode(base64Part, Base64.DEFAULT)
        if (bytes.isEmpty()) return null
        val outFile = File(context.cacheDir, "zenix_play_${idTag.hashCode()}.m4a")
        outFile.writeBytes(bytes)
        outFile
    }.getOrNull()
}

@Composable
internal fun ZenixDirectChatScreen(
    currentUserId: String,
    peerUid: String,
    usersByUid: Map<String, ZenixUser>,
    messages: List<ZenixMessage>,
    onBackClick: () -> Unit,
    onSendMessage: (String) -> Unit,
    onSendPhotos: (List<String>) -> Unit = {},
    onSendVoiceNote: (audioBase64: String, durationSeconds: Int) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    var mediaNotice by remember { mutableStateOf<String?>(null) }
    var fullScreenImageRaw by remember { mutableStateOf<String?>(null) }

    var isRecording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFile by remember { mutableStateOf<File?>(null) }

    var playingMessageId by remember { mutableStateOf<String?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    val listState = rememberLazyListState()

    val peerUser = usersByUid[peerUid]
    val peerTitle = peerUser?.displayName
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: peerUser?.username?.trim()?.takeIf { it.isNotEmpty() }
        ?: peerUid.take(8)
    val peerInitial = peerTitle.firstOrNull()?.uppercaseChar()?.toString() ?: "Z"

    fun stopPlayer() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        playingMessageId = null
    }

    fun discardRecording() {
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        isRecording = false
        recordSeconds = 0
        recordFile?.delete()
        recordFile = null
    }

    fun openAppSettingsForPermissions() {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun startRecordingInternal() {
        if (isRecording) return
        stopPlayer()
        val outFile = File(context.cacheDir, "zenix_voice_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        val ok = runCatching {
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(22050)
            mr.setAudioEncodingBitRate(32000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
        }.isSuccess

        if (ok) {
            recorder = mr
            recordFile = outFile
            recordSeconds = 0
            isRecording = true
            mediaNotice = null
        } else {
            runCatching { mr.release() }
            outFile.delete()
            mediaNotice = "Unable to start voice recording"
        }
    }

    fun finishAndSendRecording() {
        val activeRecorder = recorder
        val file = recordFile
        val duration = recordSeconds.coerceAtLeast(1)
        runCatching {
            activeRecorder?.stop()
            activeRecorder?.release()
        }
        recorder = null
        isRecording = false
        recordSeconds = 0
        recordFile = null

        if (file != null && file.exists()) {
            val encoded = encodeAudioFileToBase64(file)
            file.delete()
            if (encoded != null) {
                onSendVoiceNote(encoded, duration)
            } else {
                mediaNotice = "Voice note too large (keep under 90s)"
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startRecordingInternal()
        } else {
            mediaNotice = "Mic permission denied — tap mic again to open App Settings"
            openAppSettingsForPermissions()
        }
    }

    val multiPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS_PER_SEND)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val capped = if (uris.size > MAX_PHOTOS_PER_SEND) {
            mediaNotice = "Up to $MAX_PHOTOS_PER_SEND photos allowed per send; taking first $MAX_PHOTOS_PER_SEND"
            uris.take(MAX_PHOTOS_PER_SEND)
        } else {
            mediaNotice = null
            uris
        }
        val encodedList = capped.mapNotNull { encodeUriToCompactBase64(context, it) }
        if (encodedList.isNotEmpty()) {
            onSendPhotos(encodedList)
        } else {
            mediaNotice = "Could not process selected photo(s)"
        }
    }

    val fallbackPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val capped = if (uris.size > MAX_PHOTOS_PER_SEND) {
            mediaNotice = "Up to $MAX_PHOTOS_PER_SEND photos allowed per send; taking first $MAX_PHOTOS_PER_SEND"
            uris.take(MAX_PHOTOS_PER_SEND)
        } else {
            mediaNotice = null
            uris
        }
        val encodedList = capped.mapNotNull { encodeUriToCompactBase64(context, it) }
        if (encodedList.isNotEmpty()) {
            onSendPhotos(encodedList)
        } else {
            mediaNotice = "Could not process selected photo(s)"
        }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(1000L)
            recordSeconds += 1
            if (recordSeconds >= MAX_VOICE_SECONDS) {
                finishAndSendRecording()
                break
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            discardRecording()
            stopPlayer()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Surface(
            color = Color.White,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color(0xFF111827)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(Color(0xFFDCFCE7), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = peerInitial,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF15803D)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = peerTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF111827),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (peerUser?.isOnline == true) "Online" else "Direct chat",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (peerUser?.isOnline == true) Color(0xFF16A34A) else Color(0xFF6B7280),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!mediaNotice.isNullOrBlank()) {
            Surface(
                color = Color(0xFFFEF3C7),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = mediaNotice.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF92400E),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { mediaNotice = null },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            tint = Color(0xFF92400E),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == currentUserId
                val liveSenderName = usersByUid[msg.senderId]?.displayName
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: usersByUid[msg.senderId]?.username?.trim()?.takeIf { it.isNotEmpty() }
                    ?: if (isMine) "You" else peerTitle

                val photoBitmap = remember(msg.imageUrl) {
                    decodeImagePayloadToBitmap(msg.imageUrl)
                }
                val isAudioMessage = msg.text.startsWith("VOICE_B64:")
                val audioPayload = if (isAudioMessage) {
                    msg.text.removePrefix("VOICE_B64:").substringAfter(":", "")
                } else {
                    ""
                }
                val audioDurationSec = if (isAudioMessage) {
                    msg.text.removePrefix("VOICE_B64:").substringBefore(":").toIntOrNull() ?: 0
                } else {
                    0
                }
                val isPlayingThis = playingMessageId == msg.id

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    Surface(
                        color = if (isMine) Color(0xFFDCFCE7) else Color.White,
                        shape = RoundedCornerShape(
                            topStart = 14.dp,
                            topEnd = 14.dp,
                            bottomStart = if (isMine) 14.dp else 4.dp,
                            bottomEnd = if (isMine) 4.dp else 14.dp
                        ),
                        tonalElevation = 1.dp,
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!isMine) {
                                Text(
                                    text = liveSenderName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF15803D),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (photoBitmap != null) {
                                Image(
                                    bitmap = photoBitmap,
                                    contentDescription = "Photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { fullScreenImageRaw = msg.imageUrl }
                                )
                            } else if (msg.imageUrl.isNotBlank()) {
                                Text(
                                    text = "Photo attachment",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF6B7280)
                                )
                            }

                            if (isAudioMessage && audioPayload.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (isPlayingThis) {
                                                stopPlayer()
                                            } else {
                                                stopPlayer()
                                                val tempFile = decodeAudioBase64ToTempFile(
                                                    context = context,
                                                    rawAudio = audioPayload,
                                                    idTag = msg.id
                                                )
                                                if (tempFile != null) {
                                                    val mp = MediaPlayer()
                                                    val prepared = runCatching {
                                                        mp.setDataSource(tempFile.absolutePath)
                                                        mp.prepare()
                                                        mp.setOnCompletionListener {
                                                            stopPlayer()
                                                        }
                                                        mp.start()
                                                    }.isSuccess
                                                    if (prepared) {
                                                        mediaPlayer = mp
                                                        playingMessageId = msg.id
                                                    } else {
                                                        runCatching { mp.release() }
                                                        mediaNotice = "Unable to play voice message"
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .background(Color(0xFF16A34A), CircleShape)
                                    ) {
                                        Icon(
                                            imageVector = if (isPlayingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlayingThis) "Pause" else "Play",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = Color(0xFF15803D),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Voice • ${formatVoiceDuration(audioDurationSec)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF111827)
                                    )
                                }
                            } else if (msg.text.isNotBlank()) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF111827)
                                )
                            }

                            Row(
                                modifier = Modifier.align(Alignment.End),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val tLabel = formatChatBubbleTime(msg.timestampMs)
                                if (tLabel.isNotBlank()) {
                                    Text(
                                        text = tLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF6B7280)
                                    )
                                }
                                if (isMine) {
                                    Icon(
                                        imageVector = if (msg.isRead) Icons.Rounded.DoneAll else Icons.Rounded.Check,
                                        contentDescription = if (msg.isRead) "Read" else "Sent",
                                        tint = if (msg.isRead) Color(0xFF16A34A) else Color(0xFF6B7280),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            color = Color.White,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isRecording) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(Color(0xFFDC2626), CircleShape)
                    )
                    Text(
                        text = "Recording ${formatVoiceDuration(recordSeconds)} / 01:30",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF111827),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { discardRecording() }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Discard voice",
                            tint = Color(0xFFDC2626)
                        )
                    }
                    IconButton(onClick = { finishAndSendRecording() }) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Send voice",
                            tint = Color(0xFF16A34A)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                multiPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } else {
                                fallbackPhotoLauncher.launch("image/*")
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = "Send photos (up to 6)",
                            tint = Color(0xFF15803D)
                        )
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Message...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        shape = RoundedCornerShape(24.dp),
                        maxLines = 4,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    if (draft.isNotBlank()) {
                        IconButton(
                            onClick = {
                                val trimmed = draft.trim()
                                if (trimmed.isNotEmpty()) {
                                    draft = ""
                                    onSendMessage(trimmed)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = Color(0xFF16A34A)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    startRecordingInternal()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Record voice (up to 90s)",
                                tint = Color(0xFF15803D)
                            )
                        }
                    }
                }
            }
        }
    }

    val activeFullImage = fullScreenImageRaw
    if (activeFullImage != null) {
        val fullBitmap = remember(activeFullImage) { decodeImagePayloadToBitmap(activeFullImage) }
        Dialog(
            onDismissRequest = { fullScreenImageRaw = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                if (fullBitmap != null) {
                    Image(
                        bitmap = fullBitmap,
                        contentDescription = "Full screen photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    )
                }
                IconButton(
                    onClick = { fullScreenImageRaw = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .background(Color(0x88000000), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color.White
                    )
                }
            }
        }
    }
}
