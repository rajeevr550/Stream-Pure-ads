package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.StreamCategory
import com.example.youtube.YouTubeUrlParser

@Composable
fun AddStreamDialog(
    onResolveYouTubeMetadata: suspend (String) -> Pair<String, String>?,
    onDismiss: () -> Unit,
    onAddStream: (title: String, url: String, category: StreamCategory, channel: String, playNow: Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var channelName by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(StreamCategory.MUSIC) }
    var playImmediately by remember { mutableStateOf(true) }
    var isResolvingMeta by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val detectedYouTubeId = remember(streamUrl) {
        YouTubeUrlParser.extractVideoId(streamUrl)
    }

    val detectedFormat = remember(streamUrl, detectedYouTubeId) {
        val lower = streamUrl.trim().lowercase()
        when {
            detectedYouTubeId != null -> "YouTube Video ($detectedYouTubeId)"
            lower.contains(".m3u8") -> "HLS Stream"
            lower.contains(".mp3") -> "MP3 Audio"
            lower.contains(".webm") -> "WebM Video"
            lower.contains(".mp4") -> "HD MP4"
            lower.startsWith("https://") -> "Direct URL"
            else -> null
        }
    }

    // Automatically fetch real YouTube title & channel via official oEmbed when a YouTube URL is pasted
    LaunchedEffect(detectedYouTubeId) {
        if (detectedYouTubeId != null) {
            isResolvingMeta = true
            val meta = onResolveYouTubeMetadata(streamUrl)
            if (meta != null) {
                if (title.isBlank()) title = meta.first
                if (channelName.isBlank()) channelName = meta.second
            }
            isResolvingMeta = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddLink,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Add YouTube or Stream URL",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Paste any YouTube link (youtube.com / youtu.be) or direct .mp4, .m3u8, .webm, or .mp3 stream URL.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = {
                        streamUrl = it
                        errorMessage = null
                    },
                    label = { Text("YouTube Link or Media URL") },
                    placeholder = { Text("https://www.youtube.com/watch?v=... or .m3u8") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    trailingIcon = {
                        if (isResolvingMeta) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    },
                    supportingText = {
                        if (detectedFormat != null) {
                            Text(
                                text = "Detected: $detectedFormat",
                                color = if (detectedYouTubeId != null) Color(0xFFFF0033) else MaterialTheme.colorScheme.secondary
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_stream_url_input")
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorMessage = null
                    },
                    label = {
                        Text(
                            if (detectedYouTubeId != null) "Title (auto-filled from YouTube)"
                            else "Stream Title"
                        )
                    },
                    placeholder = { Text("e.g., Sunset Synthwave Live") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_stream_title_input")
                )

                OutlinedTextField(
                    value = channelName,
                    onValueChange = { channelName = it },
                    label = { Text("Channel / Artist (optional)") },
                    placeholder = { Text("Auto-detected for YouTube") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_stream_channel_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Category",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(StreamCategory.selectableCategories) { cat ->
                            val selected = cat == selectedCategory
                            FilterChip(
                                selected = selected,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                }

                // Quick-fill test URL buttons
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Quick Fill Examples",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = {
                                title = ""
                                channelName = ""
                                streamUrl = "https://www.youtube.com/watch?v=jfKfPfyJRdk"
                                selectedCategory = StreamCategory.LOFI
                                errorMessage = null
                            }
                        ) {
                            Text("YouTube Lo-Fi")
                        }
                        TextButton(
                            onClick = {
                                title = "Custom HLS Adaptive Test"
                                streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
                                channelName = "HLS Studio"
                                selectedCategory = StreamCategory.TECH
                                errorMessage = null
                            }
                        ) {
                            Text("Sample HLS")
                        }
                        TextButton(
                            onClick = {
                                title = "Late Night Ambient MP3"
                                streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3"
                                channelName = "Ambient Waves"
                                selectedCategory = StreamCategory.MUSIC
                                errorMessage = null
                            }
                        ) {
                            Text("Sample MP3")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Play immediately after adding",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Switch(
                        checked = playImmediately,
                        onCheckedChange = { playImmediately = it }
                    )
                }

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val cleanTitle = title.trim()
                            val cleanUrl = streamUrl.trim()
                            when {
                                !cleanUrl.startsWith("https://", ignoreCase = true) &&
                                    !cleanUrl.startsWith("http://", ignoreCase = true) -> {
                                    errorMessage = "Please enter a valid http(s):// YouTube or stream URL."
                                }
                                cleanTitle.isEmpty() && detectedYouTubeId == null -> {
                                    errorMessage = "Please enter a stream title."
                                }
                                else -> {
                                    onAddStream(
                                        cleanTitle,
                                        cleanUrl,
                                        selectedCategory,
                                        channelName,
                                        playImmediately
                                    )
                                    onDismiss()
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("add_stream_confirm_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add & Save")
                    }
                }
            }
        }
    }
}
