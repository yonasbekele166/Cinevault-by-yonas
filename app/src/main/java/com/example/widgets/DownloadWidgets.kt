package com.example.widgets

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.config.StreamProviders
import com.example.models.DownloadItem
import com.example.models.OfflineSubtitleTrack
import com.example.models.StreamQuality
import com.example.models.formatSubtitleOffset
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaObsidian
import com.example.ui.theme.CinemaSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadQualitySheet(
    title: String,
    subtitle: String,
    initialProviderId: String,
    hasCachedStream: Boolean,
    onStartDownload: (quality: StreamQuality, providerId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedProviderId by remember(initialProviderId) {
        mutableStateOf(StreamProviders.normalizeId(initialProviderId))
    }
    var pendingQuality by remember { mutableStateOf<StreamQuality?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val q = pendingQuality
        pendingQuality = null
        if (q != null) {
            onStartDownload(q, selectedProviderId)
            onDismiss()
        }
    }

    fun triggerDownloadWithNotificationCheck(quality: StreamQuality) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingQuality = quality
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        onStartDownload(quality, selectedProviderId)
        onDismiss()
    }

    val qualityOptions = listOf(
        Triple(StreamQuality.AUTO, "Auto / Best Available", "Captures highest quality stream available on server"),
        Triple(StreamQuality.Q1080, "1080p • Full HD", "Best clarity (~1.2–2.2 GB/hr)"),
        Triple(StreamQuality.Q720, "720p • HD", "Sharp & balanced storage (~600–950 MB/hr)"),
        Triple(StreamQuality.Q480, "480p • Data Saver", "Fastest download & smallest size (~280–450 MB/hr)")
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CinemaSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    tint = CinemaCrimson
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Download for Offline Viewing",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "$title • $subtitle",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                color = if (hasCachedStream) CinemaEmerald.copy(alpha = 0.14f) else CinemaCard,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Icon(
                        imageVector = if (hasCachedStream) Icons.Filled.CheckCircle else Icons.Filled.HighQuality,
                        contentDescription = null,
                        tint = if (hasCachedStream) CinemaEmerald else CinemaGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hasCachedStream) {
                            "Stream URL captured from active player — instant download ready"
                        } else {
                            "Will capture playable MP4 / HLS stream with automatic server fallback"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasCachedStream) CinemaEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Preferred Source Server",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                StreamProviders.providers.forEach { provider ->
                    val selected = provider.id == selectedProviderId
                    FilterChip(
                        selected = selected,
                        onClick = { selectedProviderId = provider.id },
                        label = { Text(provider.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinemaCrimson,
                            selectedLabelColor = Color.White,
                            containerColor = CinemaCard,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.testTag("download_server_chip_${provider.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Select Download Quality",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                qualityOptions.forEach { (quality, label, desc) ->
                    val isAuto = quality == StreamQuality.AUTO
                    Surface(
                        color = CinemaCard,
                        shape = MaterialTheme.shapes.medium,
                        border = if (isAuto) BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.65f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { triggerDownloadWithNotificationCheck(quality) }
                            .testTag("download_quality_${quality.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isAuto) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = CinemaEmerald,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Start $label download",
                                tint = if (isAuto) CinemaCrimson else CinemaGold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DeleteDownloadDialog(
    item: DownloadItem,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CinemaSurface,
        titleContentColor = Color.White,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = null,
                tint = CinemaCrimson
            )
        },
        title = {
            Text(text = "Delete Offline Download?")
        },
        text = {
            val subtitle = if (item.isTv) "${item.title} (${item.displaySubtitle})" else item.title
            Text("Remove \"$subtitle\" (${item.formattedSize}) from device storage? You can download it again later.")
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmDelete()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CinemaCrimson,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("confirm_delete_download_button")
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.White)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineSubtitleSheet(
    tracks: List<OfflineSubtitleTrack>,
    activeTrackId: String?,
    ccEnabled: Boolean,
    fontSizeSp: Float,
    isFetchingOnline: Boolean,
    subtitleOffsetMs: Long = 0L,
    sheetTitle: String = "Subtitles & Sync",
    onToggleCc: (Boolean) -> Unit,
    onSelectTrack: (String?) -> Unit,
    onChangeFontSize: (Float) -> Unit,
    onAdjustOffset: (Long) -> Unit = {},
    onResetOffset: () -> Unit = {},
    onImportSubtitleUri: (Uri, String?) -> Unit,
    onFetchOnlineSubtitles: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveDisplayName(context, uri)
            onImportSubtitleUri(uri, fileName)
        }
    }

    val fontPresets = listOf(
        14f to "Small",
        18f to "Medium",
        22f to "Large",
        26f to "XL"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CinemaSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.ClosedCaption,
                        contentDescription = null,
                        tint = CinemaCrimson
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = sheetTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                }
                Switch(
                    checked = ccEnabled,
                    onCheckedChange = onToggleCc,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = CinemaCrimson
                    ),
                    modifier = Modifier.testTag("offline_cc_switch")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Font Size Selector + Preview
            Text(
                text = "Subtitle Size",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                fontPresets.forEach { (spVal, label) ->
                    val selected = kotlin.math.abs(fontSizeSp - spVal) < 1.5f
                    FilterChip(
                        selected = selected,
                        onClick = { onChangeFontSize(spVal) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinemaCrimson,
                            selectedLabelColor = Color.White,
                            containerColor = CinemaCard,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.testTag("offline_cc_size_${label.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CinemaObsidian)
                    .padding(vertical = 10.dp, horizontal = 12.dp)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "Sample subtitle preview",
                        color = Color.White,
                        fontSize = fontSizeSp.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Subtitle Sync / Timing Offset Controls
            val formattedOffset = formatSubtitleOffset(subtitleOffsetMs)
            val syncDescription = when {
                subtitleOffsetMs == 0L -> "In sync with playback"
                subtitleOffsetMs > 0L -> "Advanced $formattedOffset (appears earlier)"
                else -> "Delayed $formattedOffset (appears later)"
            }
            Surface(
                color = CinemaCard,
                shape = MaterialTheme.shapes.medium,
                border = if (subtitleOffsetMs != 0L) BorderStroke(1.dp, CinemaGold.copy(alpha = 0.45f)) else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = if (subtitleOffsetMs != 0L) CinemaGold else CinemaCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Subtitle Sync / Delay",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = syncDescription,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = CinemaObsidian,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (subtitleOffsetMs != 0L) CinemaGold.copy(alpha = 0.6f)
                                else Color.White.copy(alpha = 0.14f)
                            )
                        ) {
                            Text(
                                text = formattedOffset,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (subtitleOffsetMs != 0L) CinemaGold else CinemaEmerald,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("offline_cc_offset_badge")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val stepButtons = listOf(
                            Triple("-0.5s", -500L, "offline_cc_offset_minus_500"),
                            Triple("-0.1s", -100L, "offline_cc_offset_minus_100")
                        )
                        stepButtons.forEach { (label, delta, tag) ->
                            OutlinedButton(
                                onClick = { onAdjustOffset(delta) },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CinemaObsidian,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag(tag)
                            ) {
                                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }

                        OutlinedButton(
                            onClick = onResetOffset,
                            enabled = subtitleOffsetMs != 0L,
                            border = BorderStroke(
                                1.dp,
                                if (subtitleOffsetMs != 0L) CinemaGold.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.15f)
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (subtitleOffsetMs == 0L) CinemaObsidian.copy(alpha = 0.6f) else CinemaGold.copy(alpha = 0.14f),
                                contentColor = CinemaGold,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("offline_cc_offset_reset")
                        ) {
                            Text("0.0s", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        val forwardButtons = listOf(
                            Triple("+0.1s", 100L, "offline_cc_offset_plus_100"),
                            Triple("+0.5s", 500L, "offline_cc_offset_plus_500")
                        )
                        forwardButtons.forEach { (label, delta, tag) ->
                            OutlinedButton(
                                onClick = { onAdjustOffset(delta) },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CinemaObsidian,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag(tag)
                            ) {
                                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Saved Subtitle Tracks (${tracks.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (tracks.isEmpty()) {
                Surface(
                    color = CinemaCard,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No subtitle track attached yet. Tap Add Subtitle to load a local .srt or .vtt file from device storage, or fetch online subtitles.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = if (!ccEnabled) CinemaCrimson.copy(alpha = 0.16f) else CinemaCard,
                        shape = MaterialTheme.shapes.medium,
                        border = if (!ccEnabled) BorderStroke(1.dp, CinemaCrimson) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable {
                                onSelectTrack(DownloadItem.SUBTITLE_OFF_ID)
                            }
                            .testTag("offline_cc_track_off")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "Off",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            if (!ccEnabled) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Subtitles off",
                                    tint = CinemaCrimson
                                )
                            }
                        }
                    }

                    tracks.forEach { track ->
                        val isSelected = ccEnabled && track.id == activeTrackId
                        Surface(
                            color = if (isSelected) CinemaCrimson.copy(alpha = 0.16f) else CinemaCard,
                            shape = MaterialTheme.shapes.medium,
                            border = if (isSelected) BorderStroke(1.dp, CinemaCrimson) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onSelectTrack(track.id) }
                                .testTag("offline_cc_track_${track.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = track.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        color = CinemaObsidian,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = track.format.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CinemaGold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Selected subtitle track",
                                        tint = CinemaCrimson
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("offline_cc_import_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Subtitle", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = onFetchOnlineSubtitles,
                    enabled = !isFetchingOnline,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CinemaCrimson,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("offline_cc_fetch_button")
                ) {
                    if (isFetchingOnline) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isFetchingOnline) "Fetching..." else "Fetch Subtitles",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }.getOrNull() ?: uri.lastPathSegment
}
