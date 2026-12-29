package com.nuvio.tv.updater.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavController
import com.nuvio.tv.core.player.ExternalPlaybackTracker
import com.nuvio.tv.core.sound.UiSounds
import com.nuvio.tv.updater.UpdatePlayback
import com.nuvio.tv.updater.UpdateUiState
import com.nuvio.tv.updater.blocksUpdates
import kotlinx.coroutines.delay

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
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
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showReleaseNotes by remember { mutableStateOf(false) }
    val banner = remember { FocusRequester() }
    val page = remember { FocusRequester() }
    var route by remember(navController) { mutableStateOf(navController.currentDestination?.route) }
    var tracking by remember { mutableStateOf(externalPlaybackTracker.isTracking) }
    val overlay by externalPlaybackTracker.autoNextOverlay.collectAsState()
    val blocked = blocksUpdates(route, tracking || externalPlaybackTracker.isTracking || overlay != null)

    DisposableEffect(navController, externalPlaybackTracker) {
        UpdatePlayback.tracker = externalPlaybackTracker
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            route = destination.route
            UpdatePlayback.route = route
            tracking = externalPlaybackTracker.isTracking
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose {
            navController.removeOnDestinationChangedListener(listener)
            UpdatePlayback.route = null
        }
    }

    // Some external players finish tracking asynchronously after the activity resumes.
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    LaunchedEffect(tracking, lifecycleState) {
        if (tracking && lifecycleState == Lifecycle.State.RESUMED) {
            while (externalPlaybackTracker.isTracking) delay(500)
            tracking = false
        }
    }

    LaunchedEffect(state.update?.tag, blocked) {
        showReleaseNotes = false
        if (blocked && state.showUnknownSourcesDialog) onDismissUnknownSources()
    }

    LaunchedEffect(state.feedbackMessage, blocked) {
        if (blocked) return@LaunchedEffect
        val message = state.feedbackMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        onFeedbackShown()
    }

    DisposableEffect(lifecycleOwner) {
        // Adding an observer to an already resumed activity replays ON_RESUME.
        var paused = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_RESUME) {
                tracking = externalPlaybackTracker.isTracking
                if (event == Lifecycle.Event.ON_RESUME && paused) onReturn()
                paused = event == Lifecycle.Event.ON_PAUSE
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // A newer release takes the banner; otherwise it can report the release that was just installed automatically.
    val update = state.update ?: state.installedUpdate
    val showBanner = state.showBanner && update != null

    fun returnToPage(): Boolean = page.restoreFocusedChild() || page.requestFocus()

    Column(modifier = Modifier.fillMaxSize()) {
        if (!blocked) AnimatedVisibility(
            visible = showBanner,
            enter = expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = tween(durationMillis = 300)
            ) + fadeIn(animationSpec = tween(durationMillis = 180)),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = tween(durationMillis = 240)
            ) + fadeOut(animationSpec = tween(durationMillis = 150))
        ) {
            update?.let {
                UpdateBanner(
                    modifier = Modifier.onPreviewKeyEvent { event ->
                        event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && returnToPage()
                    },
                    bannerRequester = banner,
                    onLeave = { returnToPage() },
                    state = state,
                    update = it,
                    isInstalledUpdate = state.update == null,
                    autoDismissPaused = showReleaseNotes,
                    onDownload = onDownload,
                    onInstall = onInstall,
                    onShowReleaseNotes = { showReleaseNotes = true },
                    onDismiss = onDismissBanner
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onPreviewKeyEvent { event ->
                    // CinemaScaffold marks the tab row in onFocusChanged and handles Down itself.
                    if (showBanner && !blocked && UiSounds.inTopBar &&
                        event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp
                    ) {
                        page.saveFocusedChild()
                        banner.requestFocus()
                    } else false
                }
                .focusRequester(page)
                .focusGroup()
        ) {
            content()
        }
    }

    if (!blocked && showReleaseNotes && update != null) {
        UpdateReleaseNotesDialog(
            update = update,
            onDismiss = { showReleaseNotes = false }
        )
    }

    if (!blocked && state.showUnknownSourcesDialog) {
        UpdateUnknownSourcesDialog(
            onOpenSettings = onOpenUnknownSources,
            onDismiss = onDismissUnknownSources
        )
    }
}
