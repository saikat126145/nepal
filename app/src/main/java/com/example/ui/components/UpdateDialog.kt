package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.RosePrimary
import com.example.ui.theme.RoyalNavy
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceAlt
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.update.RemoteAppVersion
import com.example.update.UpdateDownloadState
import com.example.util.KhataStrings
import java.util.Locale

/**
 * Play Store-style In-App Update dialog displaying app logo, name, version upgrade pill,
 * "What's New" changelog, download progress bar, and Update / Later controls.
 */
@Composable
fun PlayStoreUpdateDialog(
    strings: KhataStrings,
    currentVersionName: String,
    remoteVersion: RemoteAppVersion,
    downloadState: UpdateDownloadState,
    onUpdateClick: () -> Unit,
    onInstallClick: () -> Unit,
    onAllowInstallPermissionClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isBn = strings.langCode != "en"
    val updateAvailableText = if (isBn) "নতুন আপডেট এসেছে" else "Update available"
    val whatsNewTitle = if (isBn) "নতুন কী আছে" else "What's New"
    val laterLabel = if (isBn) "পরে" else "Later"
    val updateLabel = if (isBn) "Update" else "Update"
    val retryLabel = if (isBn) "আবার চেষ্টা" else "Retry"
    val installLabel = if (isBn) "Install" else "Install"
    val allowInstallLabel = if (isBn) "অনুমতি দিন ও Install" else "Allow & Install"
    val permissionHint = if (isBn) {
        "আপডেট ইনস্টল করতে \"Install unknown apps\" অনুমতি চালু করুন। আপনার কোনো হিসাব মুছবে না।"
    } else {
        "Allow \"Install unknown apps\" to complete the in-place update. Your saved ledger data stays safe."
    }
    val downloadingLabel = if (isBn) "আপডেট ডাউনলোড হচ্ছে..." else "Downloading update..."
    val isDownloading = downloadState is UpdateDownloadState.Downloading

    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, SlateBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header: Play Store style Logo + App Name + Version badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SlateSurfaceAlt,
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.size(60.dp),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo),
                            contentDescription = strings.appTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = strings.appTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = RoyalNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.NewReleases,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = updateAvailableText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDark,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = EmeraldSurface,
                            border = BorderStroke(1.dp, EmeraldBorder),
                        ) {
                            Text(
                                text = "v$currentVersionName → v${remoteVersion.versionName}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldDark,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(color = SlateBorder)

                // What's New changelog section
                if (remoteVersion.changelog.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = whatsNewTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = SlateTextPrimary,
                        )
                        remoteVersion.changelog.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldPrimary)
                                )
                                Text(
                                    text = item,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // Dynamic Download / Permission / Error status area
                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = downloadingLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = RoyalNavy,
                                )
                                if (downloadState.progress >= 0f) {
                                    val pct = (downloadState.progress * 100f).toInt().coerceIn(0, 100)
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = EmeraldDark,
                                    )
                                }
                            }
                            if (downloadState.progress >= 0f) {
                                LinearProgressIndicator(
                                    progress = { downloadState.progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .testTag("update_progress_bar"),
                                    color = EmeraldPrimary,
                                    trackColor = EmeraldSurface,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .testTag("update_progress_bar"),
                                    color = EmeraldPrimary,
                                    trackColor = EmeraldSurface,
                                )
                            }
                            val dlMb = downloadState.downloadedBytes / (1024f * 1024f)
                            val sizeText = if (downloadState.totalBytes > 0L) {
                                val totMb = downloadState.totalBytes / (1024f * 1024f)
                                String.format(Locale.US, "%.1f MB / %.1f MB", dlMb, totMb)
                            } else {
                                String.format(Locale.US, "%.1f MB", dlMb)
                            }
                            Text(
                                text = sizeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                            )
                        }
                    }

                    is UpdateDownloadState.PermissionNeeded -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFFBEB),
                            border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                        ) {
                            Text(
                                text = permissionHint,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF92400E),
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    is UpdateDownloadState.Error -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = RosePrimary,
                        )
                    }

                    else -> Unit
                }

                // Actions: Later + Update / Install / Allow & Install
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isDownloading,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("update_later_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SlateBorder),
                    ) {
                        Text(
                            text = laterLabel,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextSecondary,
                            maxLines = 1,
                        )
                    }

                    when (downloadState) {
                        is UpdateDownloadState.ReadyToInstall -> {
                            Button(
                                onClick = onInstallClick,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("update_install_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(text = installLabel, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            }
                        }

                        is UpdateDownloadState.PermissionNeeded -> {
                            Button(
                                onClick = onAllowInstallPermissionClick,
                                modifier = Modifier
                                    .weight(1.5f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("update_permission_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Text(text = allowInstallLabel, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            }
                        }

                        else -> {
                            Button(
                                onClick = onUpdateClick,
                                enabled = !isDownloading,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("update_now_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (downloadState is UpdateDownloadState.Error) retryLabel else updateLabel,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
