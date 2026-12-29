package com.nuvio.tv.updater.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.nuvio.tv.core.player.ExternalPlaybackTracker
import com.nuvio.tv.updater.UpdateUiState

@Composable
fun UpdateBannerHost(
    state: UpdateUiState,
    navController: NavController,
    externalPlaybackTracker: ExternalPlaybackTracker,
    onReturn: () -> Unit,
    onDismissBanner: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismissUnknownSources: () -> Unit,
    onOpenUnknownSources: () -> Unit,
    onFeedbackShown: () -> Unit,
    content: @Composable () -> Unit
) {
    content()
}
