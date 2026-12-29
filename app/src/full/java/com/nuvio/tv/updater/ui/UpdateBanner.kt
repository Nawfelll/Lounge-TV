@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.updater.ui

import android.text.format.Formatter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.ThemeColors
import com.nuvio.tv.ui.theme.accentBrush
import com.nuvio.tv.updater.UpdateUiState
import com.nuvio.tv.updater.model.AppUpdate

private const val AUTO_DISMISS_MS = 20_000

@Composable
private fun isFrench(): Boolean =
    ConfigurationCompat.getLocales(LocalConfiguration.current)[0]?.language == "fr"

@Composable
internal fun releaseNotesLabel(): String =
    if (isFrench()) "Nouveautés" else stringResource(R.string.update_release_notes)

@Composable
private fun updateActionLabel(downloaded: Boolean): String = stringResource(
    when {
        isFrench() -> R.string.update_startup_now
        downloaded -> R.string.update_install
        else -> R.string.update_download
    }
)

@Composable
internal fun UpdateBanner(
    modifier: Modifier,
    bannerRequester: FocusRequester,
    onLeave: () -> Unit,
    state: UpdateUiState,
    update: AppUpdate,
    isInstalledUpdate: Boolean,
    autoDismissPaused: Boolean,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onShowReleaseNotes: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val targetProgress = (if (state.isDownloading) state.downloadProgress ?: 0f else 0f)
        .coerceIn(0f, 1f)
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 180),
        label = "updateBannerProgress"
    )
    val containerColor = NuvioTheme.colors.BackgroundElevated
    // A light accent (White, Graphite, Gold, ...) washes out the light title on a solid fill, and its dark
    // on-accent text is unreadable on the banner until the fill reaches it. Tint instead, as White always did.
    val lightAccent = NuvioTheme.colors.OnSecondary.luminance() < 0.5f
    val progressBrush = ThemeColors.getColorPalette(NuvioTheme.currentTheme).accentBrush()
    val progressAlpha = if (lightAccent) 0.18f else 1f
    val dividerColor = NuvioTheme.colors.Border
    var bannerHasFocus by remember { mutableStateOf(false) }
    var mainFocused by remember { mutableStateOf(false) }
    val notes = remember { FocusRequester() }
    val close = remember { FocusRequester() }
    val activate: () -> Unit = {
        when {
            isInstalledUpdate -> onShowReleaseNotes()
            state.isDownloading || state.isInstalling -> Unit
            state.downloadedApkPath != null -> onInstall()
            else -> onDownload()
        }
    }
    val dismiss: () -> Unit = {
        if (bannerHasFocus) onLeave()
        onDismiss()
    }
    val subtitle = when {
        isInstalledUpdate -> stringResource(R.string.update_installed_automatically)
        state.errorMessage != null -> state.errorMessage
        state.isDownloading && state.downloadProgress != null -> stringResource(
            R.string.update_downloading_progress,
            (state.downloadProgress * 100).toInt().coerceIn(0, 100)
        )
        state.isDownloading -> stringResource(R.string.update_preparing_download)
        state.isInstalling -> stringResource(R.string.update_preparing_install)
        state.downloadedApkPath != null -> stringResource(R.string.update_download_complete)
        else -> stringResource(R.string.update_available)
    }
    val updateLabel = listOfNotNull(
        update.tag,
        update.assetSizeBytes?.takeUnless { isInstalledUpdate }?.let { Formatter.formatShortFileSize(context, it) }
    ).joinToString(separator = " • ")

    Box(
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(bannerRequester)
            .onFocusChanged {
                bannerHasFocus = it.hasFocus
                mainFocused = it.isFocused
            }
            .focusProperties { right = notes }
            .clickable(role = Role.Button, onClick = activate)
            .then(if (mainFocused) Modifier.border(2.dp, NuvioTheme.colors.FocusRing) else Modifier)
            .drawBehind {
                drawRect(containerColor)
                if (progress > 0f) {
                    drawRect(
                        brush = progressBrush,
                        alpha = progressAlpha,
                        size = Size(width = size.width * progress, height = size.height)
                    )
                }
                drawRect(
                    color = dividerColor,
                    topLeft = Offset(0f, size.height - 1.dp.toPx()),
                    size = Size(width = size.width, height = 1.dp.toPx())
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .padding(horizontal = 32.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isInstalledUpdate) {
                // Same success green in every theme, with a white check on top.
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(NuvioTheme.colors.Success, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Default.CloudDownload,
                    contentDescription = null,
                    tint = NuvioTheme.colors.TextPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = updateLabel,
                    style = MaterialTheme.typography.titleMedium.copy(
                        textDirection = TextDirection.Ltr
                    ),
                    color = NuvioTheme.colors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        state.errorMessage != null -> NuvioTheme.colors.Error
                        state.isDownloading && lightAccent -> NuvioTheme.colors.TextPrimary
                        state.isDownloading -> NuvioTheme.colors.OnSecondary
                        else -> NuvioTheme.colors.TextSecondary
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            UpdateBannerIconButton(
                icon = Icons.Default.Info,
                contentDescription = releaseNotesLabel(),
                onClick = onShowReleaseNotes,
                modifier = Modifier.focusRequester(notes).focusProperties {
                    left = bannerRequester
                    right = close
                }
            )

            // An update installed automatically has nothing left to download or install.
            if (!isInstalledUpdate) {
                Button(
                    onClick = activate,
                    modifier = Modifier.focusProperties { canFocus = false },
                    enabled = state.isDownloading ||
                        state.downloadedApkPath != null ||
                        state.isUpdateAvailable,
                    colors = ButtonDefaults.colors(
                        containerColor = NuvioTheme.colors.Secondary,
                        focusedContainerColor = NuvioTheme.colors.SecondaryVariant,
                        contentColor = NuvioTheme.colors.OnSecondary,
                        focusedContentColor = NuvioTheme.colors.OnSecondaryVariant
                    ),
                    shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = when {
                            state.isDownloading -> stringResource(R.string.update_downloading_ellipsis)
                            state.errorMessage != null -> stringResource(R.string.action_retry)
                            else -> updateActionLabel(state.downloadedApkPath != null)
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (isInstalledUpdate) {
                AutoDismissCloseButton(
                    paused = autoDismissPaused || bannerHasFocus,
                    modifier = Modifier.focusRequester(close).focusProperties { left = notes },
                    onDismiss = dismiss
                )
            } else {
                UpdateBannerIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.update_close),
                    modifier = Modifier.focusRequester(close).focusProperties { left = notes },
                    onClick = dismiss
                )
            }
        }
    }
}

// Closes the "updated" banner by itself. A ring around the X empties over the time left; it pauses while the banner has
// focus or the release notes are open, so the banner never closes under the user.
@Composable
private fun AutoDismissCloseButton(modifier: Modifier, paused: Boolean, onDismiss: () -> Unit) {
    val remaining = remember { Animatable(1f) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    var closeFocused by remember { mutableStateOf(false) }
    LaunchedEffect(paused) {
        // Once the time ran out the banner is already leaving, so a late focus change must not dismiss it again.
        if (!paused && remaining.value > 0f) {
            remaining.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = (remaining.value * AUTO_DISMISS_MS).toInt(),
                    easing = LinearEasing
                )
            )
            currentOnDismiss()
        }
    }
    val ringColor = NuvioTheme.colors.TextSecondary
    Box(
        modifier = Modifier
            .size(44.dp)
            .onFocusChanged { closeFocused = it.hasFocus },
        contentAlignment = Alignment.Center
    ) {
        UpdateBannerIconButton(
            icon = Icons.Default.Close,
            contentDescription = stringResource(R.string.update_close),
            modifier = modifier,
            onClick = onDismiss
        )
        // The focused button grows and changes colour, and the timer is paused then, so the ring steps aside.
        if (!closeFocused) Canvas(modifier = Modifier.matchParentSize()) {
            val stroke = 3.dp.toPx()
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * remaining.value,
                useCenter = false,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(this.size.width - stroke, this.size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
private fun UpdateBannerIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(44.dp),
        colors = IconButtonDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundCard,
            focusedContainerColor = NuvioTheme.colors.Secondary,
            contentColor = NuvioTheme.colors.TextPrimary,
            focusedContentColor = NuvioTheme.colors.OnSecondary
        ),
        border = IconButtonDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, NuvioTheme.colors.FocusRing),
                shape = CircleShape
            )
        ),
        shape = IconButtonDefaults.shape(shape = CircleShape)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp)
        )
    }
}
