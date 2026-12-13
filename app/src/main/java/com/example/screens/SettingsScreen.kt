package com.example.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.config.StreamProviders
import com.example.models.PlayerSettings
import com.example.models.StreamQuality
import com.example.services.AppUpdateService
import com.example.services.AuthService
import com.example.services.CinemaViewModel
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaObsidian
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingsScreen(
    viewModel: CinemaViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val networkSnapshot by viewModel.networkSpeedState.collectAsStateWithLifecycle()
    val user = Firebase.auth.currentUser

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .background(CinemaObsidian)
            .statusBarsPadding()
    ) {
        item(key = "title") {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White
            )
        }

        // Account Card
        item(key = "account") {
            Surface(
                color = CinemaCard,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = CinemaCrimson,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = user?.displayName?.takeIf { it.isNotBlank() } ?: "CineVault Member",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = user?.email ?: "Signed in with Google",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { AuthService.signOut(credentialManager, scope) },
                        border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CinemaCrimson),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                }
            }
        }

        // Ad Blocker & Redirect Guard Card
        item(key = "ad_blocker") {
            Surface(
                color = CinemaCard,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = CinemaEmerald
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "AdShield & Redirect Guard",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = if (settings.adBlockerEnabled) "Active • Popups & ad trackers blocked" else "Disabled",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (settings.adBlockerEnabled) CinemaEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.adBlockerEnabled,
                            onCheckedChange = { viewModel.setAdBlockerEnabled(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = CinemaEmerald
                            ),
                            modifier = Modifier.testTag("settings_adblocker_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = CinemaObsidian.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Total blocked ads & redirects",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${settings.totalAdsBlocked}",
                                style = MaterialTheme.typography.labelLarge,
                                color = CinemaEmerald
                            )
                        }
                    }
                }
            }
        }

        // Skip Intro Duration Card
        item(key = "skip_intro") {
            Surface(
                color = CinemaCard,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.FastForward,
                            contentDescription = null,
                            tint = CinemaGold
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Skip Intro Duration",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Customize the floating Skip Intro jump distance for series.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PlayerSettings.SKIP_DURATION_OPTIONS.forEach { seconds ->
                            FilterChip(
                                selected = settings.skipIntroSeconds == seconds,
                                onClick = { viewModel.setSkipIntroSeconds(seconds) },
                                label = { Text("+${seconds}s") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CinemaCrimson,
                                    selectedLabelColor = Color.White,
                                    containerColor = CinemaObsidian,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("skip_duration_$seconds")
                            )
                        }
                    }
                }
            }
        }

        // Default Streaming Quality Card
        item(key = "stream_quality") {
            Surface(
                color = CinemaCard,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.HighQuality,
                            contentDescription = null,
                            tint = CinemaEmerald
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Streaming Quality",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = if (settings.preferredQuality == StreamQuality.AUTO) {
                                    "Auto (${networkSnapshot.recommendedQuality.label}) • ${networkSnapshot.connectionSummary}"
                                } else {
                                    "Locked to ${settings.preferredQuality.label} • ${settings.preferredQuality.subtitle}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StreamQuality.entries.forEach { quality ->
                            FilterChip(
                                selected = settings.preferredQuality == quality,
                                onClick = { viewModel.setPreferredQualityId(quality.id) },
                                label = { Text(quality.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CinemaCrimson,
                                    selectedLabelColor = Color.White,
                                    containerColor = CinemaObsidian,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("settings_quality_${quality.id}")
                            )
                        }
                    }
                }
            }
        }

        // Volume & Dialogue Boost Card
        item(key = "volume_boost") {
            Surface(
                color = CinemaCard,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            tint = if (settings.isVolumeBoosted) CinemaGold else CinemaCrimson
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Volume & Dialogue Boost",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = if (settings.isVolumeBoosted) {
                                    "Boosted to ${settings.volumeBoostPercent}% for clearer dialogue"
                                } else {
                                    "Normal 100% audio output"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PlayerSettings.VOLUME_BOOST_PRESETS.forEach { pct ->
                            FilterChip(
                                selected = settings.volumeBoostPercent == pct,
                                onClick = { viewModel.setVolumeBoostPercent(pct) },
                                label = {
                                    Text(if (pct == 100) "100% Normal" else "$pct%")
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (pct > 100) CinemaGold else CinemaCrimson,
                                    selectedLabelColor = if (pct > 100) CinemaObsidian else Color.White,
                                    containerColor = CinemaObsidian,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("settings_volume_boost_$pct")
                            )
                        }
                    }
                }
            }
        }

        // Streaming Providers & Auto Fallback
        item(key = "servers") {
            Surface(
                color = CinemaCard,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Dns,
                                contentDescription = null,
                                tint = CinemaCrimson
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Auto-Fallback Server",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "Automatically switch to the next server if a stream fails.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.autoFallbackServer,
                            onCheckedChange = { viewModel.setAutoFallbackServer(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = CinemaCrimson
                            ),
                            modifier = Modifier.testTag("settings_autofallback_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Default Streaming Provider",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StreamProviders.providers.forEach { provider ->
                            val isSelected = settings.defaultServerId == provider.id
                            Surface(
                                color = if (isSelected) CinemaCrimson.copy(alpha = 0.16f) else CinemaObsidian,
                                shape = MaterialTheme.shapes.small,
                                border = if (isSelected) BorderStroke(1.dp, CinemaCrimson) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { viewModel.setDefaultServerId(provider.id) }
                                    .testTag("settings_default_server_${provider.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                                ) {
                                    Column {
                                        Text(
                                            text = provider.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "${provider.primaryDomain} • ${provider.qualityLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Default",
                                            tint = CinemaCrimson
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // App Version & Manual Update Check Card
        item(key = "app_version") {
            val installedVersion = remember(context) {
                AppUpdateService.formatDisplayVersion(AppUpdateService.getInstalledVersion(context))
            }
            Surface(
                color = CinemaCard,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            tint = CinemaGold
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "CineVault $installedVersion",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Check GitHub for newer APK releases.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = { viewModel.checkForAppUpdate(context, manual = true) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CinemaCrimson,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("settings_check_updates_button")
                    ) {
                        Text("Check Updates")
                    }
                }
            }
        }
    }
}
