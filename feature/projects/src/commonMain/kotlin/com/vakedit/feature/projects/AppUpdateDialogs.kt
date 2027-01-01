package com.vakedit.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDownToLine
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.X
import com.vakedit.core.designsystem.component.VakEditAppIcon
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.AppUpdateReleaseInfo
import com.vakedit.core.domain.model.AppUpdateState
import com.vakedit.core.domain.model.AppUpdateStatus
import com.vakedit.core.domain.model.UpdateDeliveryChannel
import kotlin.math.roundToInt

/**
 * In-App Auto Update dialog matching VakEdit's modal visual system.
 * Supports flexible downloads, Play Store / App Store / Web SW / APK installers,
 * SHA-256 verification status, unknown-sources permission handoff, and mandatory gates.
 */
@Composable
fun AppUpdatePromptDialog(
    state: AppUpdateState,
    onStartUpdate: () -> Unit,
    onCompleteUpdate: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onSkipVersion: () -> Unit,
    onDismissLater: () -> Unit
) {
    if (!state.isModalVisible) return
    val status = state.status
    val release = state.activeRelease
    val isMandatory = state.isMandatoryUpdate
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val spacing = VakEditTheme.spacing
    val typography = VakEditTheme.typography

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.badgeScrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (!isMandatory) onDismissLater() }
            )
            .padding(horizontal = spacing.modalHorizontal, vertical = spacing.lg)
    ) {
        val boundedMaxHeight = (maxHeight - 16.dp).coerceAtLeast(240.dp)
        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .heightIn(max = boundedMaxHeight)
                .clip(shapes.dialog)
                .background(colors.surfaceLightModal)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .verticalScroll(rememberScrollState())
                .padding(spacing.xl)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                VakEditAppIcon(size = 36.dp, cornerRadius = 8.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (status) {
                            is AppUpdateStatus.Downloading -> "Downloading Update"
                            is AppUpdateStatus.ReadyToInstall -> "Ready to Install"
                            is AppUpdateStatus.Installing -> "Installing Update"
                            is AppUpdateStatus.PermissionRequired -> "Permission Needed"
                            is AppUpdateStatus.Failed -> "Update Failed"
                            else -> if (isMandatory) "Required Update" else "Update Available"
                        },
                        style = typography.dialogTitle,
                        color = colors.textOnLight
                    )
                    if (release != null) {
                        Text(
                            text = "v${release.latestVersionName} • ${channelDisplayLabel(release.channel)}" +
                                (release.fileSizeBytes?.takeIf { it > 0L }?.let { " • ${formatByteSize(it)}" } ?: ""),
                            style = typography.microBadge,
                            color = colors.accentPurple
                        )
                    }
                }
                if (isMandatory) {
                    Box(
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(colors.destructiveTint)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "REQUIRED",
                            style = typography.microBadge.copy(fontWeight = FontWeight.Bold),
                            color = colors.destructiveRed
                        )
                    }
                }
            }

            when (status) {
                is AppUpdateStatus.UpdateAvailable -> {
                    Text(
                        text = if (isMandatory) {
                            "A critical VakEdit update is required to keep cloud sync, security, and AI captions working smoothly (installed v${state.currentVersionName})."
                        } else {
                            "A newer version of VakEdit is ready (currently v${state.currentVersionName})."
                        },
                        style = typography.labelRegular,
                        color = colors.textSecondary
                    )
                    UpdateReleaseNotesList(notes = status.release.releaseNotes)
                    VakEditPillButton(
                        text = primaryUpdateCtaLabel(status.release, status.requiresExternalBrowserOnly),
                        leadingIcon = Lucide.ArrowDownToLine,
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Large,
                        onClick = onStartUpdate,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!isMandatory) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            VakEditPillButton(
                                text = "Skip Version",
                                variant = VakEditPillVariant.Outline,
                                size = VakEditPillSize.Compact,
                                onClick = onSkipVersion
                            )
                            VakEditPillButton(
                                text = "Later",
                                variant = VakEditPillVariant.Outline,
                                size = VakEditPillSize.Compact,
                                onClick = onDismissLater
                            )
                        }
                    }
                }

                is AppUpdateStatus.Downloading -> {
                    val pct = (status.progress * 100f).roundToInt().coerceIn(0, 100)
                    Text(
                        text = "Downloading v${status.release.latestVersionName} and verifying integrity...",
                        style = typography.labelRegular,
                        color = colors.textSecondary
                    )
                    if (status.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { status.progress.coerceIn(0f, 1f) },
                            color = colors.accentPurple,
                            trackColor = colors.borderLightMuted.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(shapes.pill)
                        )
                        Text(
                            text = "$pct% • ${formatByteSize(status.downloadedBytes)} / ${formatByteSize(status.totalBytes)}",
                            style = typography.microBadge,
                            color = colors.textMuted
                        )
                    } else {
                        LinearProgressIndicator(
                            color = colors.accentPurple,
                            trackColor = colors.borderLightMuted.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(shapes.pill)
                        )
                    }
                    if (!isMandatory) {
                        Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            VakEditPillButton(
                                text = "Continue in Background",
                                variant = VakEditPillVariant.Outline,
                                size = VakEditPillSize.Compact,
                                onClick = onDismissLater
                            )
                        }
                    }
                }

                is AppUpdateStatus.ReadyToInstall -> {
                    Text(
                        text = if (status.requiresAppRestart) {
                            "Update verified and ready. Restart VakEdit to apply v${status.release.latestVersionName}."
                        } else {
                            "Update package verified cleanly (SHA-256). Tap Install Now to launch the system installer."
                        },
                        style = typography.labelRegular,
                        color = colors.textSecondary
                    )
                    UpdateReleaseNotesList(notes = status.release.releaseNotes)
                    VakEditPillButton(
                        text = if (status.requiresAppRestart) "Restart & Apply Update" else "Install Now",
                        leadingIcon = Lucide.Check,
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Large,
                        onClick = onCompleteUpdate,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!isMandatory) {
                        Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            VakEditPillButton(
                                text = "Later",
                                variant = VakEditPillVariant.Outline,
                                size = VakEditPillSize.Compact,
                                onClick = onDismissLater
                            )
                        }
                    }
                }

                is AppUpdateStatus.Installing -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressIndicator(
                            color = colors.accentPurple,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Preparing installation for v${status.release.latestVersionName}...",
                            style = typography.labelRegular,
                            color = colors.textSecondary
                        )
                    }
                }

                is AppUpdateStatus.PermissionRequired -> {
                    Text(
                        text = status.message,
                        style = typography.labelRegular,
                        color = colors.textSecondary
                    )
                    VakEditPillButton(
                        text = "Allow in Android Settings",
                        leadingIcon = Lucide.ShieldCheck,
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Large,
                        onClick = onOpenPermissionSettings,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (!isMandatory) {
                            VakEditPillButton(
                                text = "Later",
                                variant = VakEditPillVariant.Outline,
                                size = VakEditPillSize.Compact,
                                onClick = onDismissLater
                            )
                        }
                        VakEditPillButton(
                            text = "Retry Install",
                            variant = VakEditPillVariant.Dark,
                            size = VakEditPillSize.Compact,
                            onClick = onCompleteUpdate
                        )
                    }
                }

                is AppUpdateStatus.Failed -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shapes.sm)
                            .background(colors.destructiveTint)
                            .padding(horizontal = spacing.md, vertical = spacing.sm)
                    ) {
                        Text(
                            text = status.message,
                            style = typography.labelMedium,
                            color = colors.destructiveRed
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        VakEditPillButton(
                            text = "Dismiss",
                            variant = VakEditPillVariant.Outline,
                            size = VakEditPillSize.Compact,
                            onClick = onDismissLater
                        )
                        VakEditPillButton(
                            text = "Retry",
                            variant = VakEditPillVariant.Dark,
                            size = VakEditPillSize.Compact,
                            onClick = onStartUpdate
                        )
                    }
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun UpdateReleaseNotesList(notes: List<String>) {
    if (notes.isEmpty()) return
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.sm)
            .background(colors.backgroundPrimary.copy(alpha = 0.05f))
            .padding(12.dp)
    ) {
        Text(
            text = "What's New",
            style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textOnLight
        )
        notes.forEach { bullet ->
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(colors.accentPurple)
                )
                Text(
                    text = bullet,
                    style = typography.labelRegular,
                    color = colors.textSecondary
                )
            }
        }
    }
}

/**
 * Compact dark bar shown above the Bottom Navigation / Rail when a flexible update is
 * downloading, ready to restart/install, or non-blocking available.
 */
@Composable
internal fun FlexibleUpdateBanner(
    state: AppUpdateState,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.isModalVisible || state.isBannerDismissed) return
    val status = state.status
    val showBanner = status is AppUpdateStatus.ReadyToInstall ||
        status is AppUpdateStatus.Downloading ||
        (status is AppUpdateStatus.UpdateAvailable && !status.isMandatory)
    if (!showBanner) return

    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(shapes.md)
            .background(colors.surfaceCard)
            .border(1.dp, colors.accentPurple.copy(alpha = 0.7f), shapes.md)
            .clickable(onClick = onAction)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = when (status) {
                is AppUpdateStatus.ReadyToInstall -> Lucide.Check
                is AppUpdateStatus.Downloading -> Lucide.RefreshCw
                else -> Lucide.Sparkles
            },
            contentDescription = null,
            tint = colors.accentPurple,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when (status) {
                    is AppUpdateStatus.ReadyToInstall ->
                        "VakEdit v${status.release.latestVersionName} ready"
                    is AppUpdateStatus.Downloading -> {
                        val pct = (status.progress * 100f).roundToInt().coerceIn(0, 100)
                        "Downloading v${status.release.latestVersionName} ($pct%)..."
                    }
                    is AppUpdateStatus.UpdateAvailable ->
                        "Update v${status.release.latestVersionName} available"
                    else -> "App Update"
                },
                style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when (status) {
                    is AppUpdateStatus.ReadyToInstall ->
                        if (status.requiresAppRestart) "Tap Restart to finish updating" else "Tap Install to apply update"
                    is AppUpdateStatus.Downloading -> "Downloads cleanly in the background"
                    else -> "Tap to review release notes & install"
                },
                style = typography.microBadge,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        VakEditPillButton(
            text = when (status) {
                is AppUpdateStatus.ReadyToInstall -> if (status.requiresAppRestart) "Restart" else "Install"
                is AppUpdateStatus.Downloading -> "View"
                else -> "Update"
            },
            variant = VakEditPillVariant.Primary,
            size = VakEditPillSize.Compact,
            onClick = onAction
        )
        if (status !is AppUpdateStatus.Downloading && !state.isMandatoryUpdate) {
            Icon(
                imageVector = Lucide.X,
                contentDescription = "Dismiss update banner",
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onDismiss)
            )
        }
    }
}

internal fun formatUpdateStatusSummary(state: AppUpdateState): String = when (val s = state.status) {
    is AppUpdateStatus.Idle -> "Current: v${state.currentVersionName} (${state.platformTarget})"
    is AppUpdateStatus.Checking -> "Checking for updates..."
    is AppUpdateStatus.UpToDate -> "Up to date • v${s.currentVersionName}"
    is AppUpdateStatus.UpdateAvailable -> "New version v${s.release.latestVersionName} ready to download"
    is AppUpdateStatus.Downloading -> {
        val pct = (s.progress * 100f).roundToInt().coerceIn(0, 100)
        "Downloading v${s.release.latestVersionName} ($pct%)..."
    }
    is AppUpdateStatus.ReadyToInstall -> "v${s.release.latestVersionName} downloaded — ready to install"
    is AppUpdateStatus.Installing -> "Installing v${s.release.latestVersionName}..."
    is AppUpdateStatus.PermissionRequired -> "Permission required to install v${s.release.latestVersionName}"
    is AppUpdateStatus.Failed -> s.message
}

internal fun formatUpdateActionBadge(state: AppUpdateState): String = when (state.status) {
    is AppUpdateStatus.Checking -> "..."
    is AppUpdateStatus.UpToDate -> "Up to date"
    is AppUpdateStatus.UpdateAvailable -> "Update"
    is AppUpdateStatus.Downloading -> "Progress"
    is AppUpdateStatus.ReadyToInstall -> "Install"
    is AppUpdateStatus.PermissionRequired -> "Allow"
    else -> "Check"
}

private fun channelDisplayLabel(channel: UpdateDeliveryChannel): String = when (channel) {
    UpdateDeliveryChannel.GOOGLE_PLAY -> "Google Play"
    UpdateDeliveryChannel.DIRECT_APK -> "Direct APK"
    UpdateDeliveryChannel.DESKTOP_RELEASE -> "Desktop Installer"
    UpdateDeliveryChannel.APP_STORE -> "App Store"
    UpdateDeliveryChannel.PWA_SERVICE_WORKER -> "Web Studio"
}

private fun primaryUpdateCtaLabel(release: AppUpdateReleaseInfo, browserOnly: Boolean): String = when {
    release.channel == UpdateDeliveryChannel.GOOGLE_PLAY -> "Update via Google Play"
    release.channel == UpdateDeliveryChannel.APP_STORE -> "Open App Store"
    release.channel == UpdateDeliveryChannel.PWA_SERVICE_WORKER -> "Reload App"
    browserOnly -> "Download Release"
    else -> "Download & Install"
}

internal fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        val rounded = (mb * 10.0).roundToInt() / 10.0
        "$rounded MB"
    } else {
        val kb = (bytes / 1024.0).roundToInt().coerceAtLeast(1)
        "$kb KB"
    }
}
