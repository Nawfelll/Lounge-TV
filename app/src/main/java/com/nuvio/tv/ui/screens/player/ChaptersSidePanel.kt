@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.animatedFillMaxWidth
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay

/**
 * The file's chapters, from the right edge like the episodes panel. Focus opens on the chapter
 * playing, so the next and previous ones are one key away; selecting one seeks to its start.
 */
@Composable
internal fun ChaptersSidePanel(
    chapters: List<PlayerChapter>,
    timeline: State<PlaybackTimelineState>,
    focusRequester: FocusRequester,
    onChapterSelected: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val durationMs by remember(timeline) { derivedStateOf { timeline.value.duration } }
    val currentIndex by remember(chapters, timeline) {
        derivedStateOf { PlayerChapters.indexAt(chapters, timeline.value.currentPosition) }
    }
    // Fixed while the panel is open: it marks where focus starts, not a live highlight.
    val openedAtIndex = remember(chapters) { currentIndex.coerceAtLeast(0) }

    LaunchedEffect(chapters) {
        runCatching {
            listState.scrollToItem((openedAtIndex - 2).coerceAtLeast(0))
            delay(32)
            focusRequester.requestFocus()
        }
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(520.dp)
            .clip(RoundedCornerShape(topStart = NuvioTheme.spacing.lg, bottomStart = NuvioTheme.spacing.lg))
            .background(NuvioTheme.colors.BackgroundElevated)
    ) {
        Column(modifier = Modifier.padding(NuvioTheme.spacing.xl)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.player_chapters_title, chapters.size),
                    style = MaterialTheme.typography.headlineSmall,
                    color = NuvioTheme.colors.TextPrimary
                )
                DialogButton(
                    text = stringResource(R.string.episodes_panel_close),
                    onClick = onClose,
                    isPrimary = false
                )
            }

            Spacer(modifier = Modifier.height(NuvioTheme.spacing.lg))

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
                contentPadding = PaddingValues(vertical = NuvioTheme.spacing.xs),
                modifier = Modifier.fillMaxHeight()
            ) {
                itemsIndexed(chapters, key = { _, chapter -> chapter.startMs }) { index, chapter ->
                    ChapterItem(
                        number = index + 1,
                        chapter = chapter,
                        isCurrent = index == currentIndex,
                        endMs = chapters.getOrNull(index + 1)?.startMs ?: durationMs,
                        timeline = timeline,
                        modifier = if (index == openedAtIndex) Modifier.focusRequester(focusRequester) else Modifier,
                        onClick = { onChapterSelected(index) }
                    )
                }
            }
        }
    }
}

internal fun chapterRemainingSeconds(endMs: Long, positionMs: Long): Long =
    (endMs - positionMs).coerceAtLeast(0L) / 1_000L

@Composable
private fun ChapterItem(
    number: Int,
    chapter: PlayerChapter,
    isCurrent: Boolean,
    endMs: Long,
    timeline: State<PlaybackTimelineState>,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundCard,
            focusedContainerColor = NuvioTheme.colors.FocusBackground
        ),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs),
                shape = RoundedCornerShape(NuvioTheme.radii.xl)
            )
        ),
        scale = CardDefaults.scale(focusedScale = 1.01f),
        shape = CardDefaults.shape(shape = RoundedCornerShape(NuvioTheme.radii.xl))
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                    if (isCurrent) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.cd_current),
                            tint = NuvioTheme.colors.Primary,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text(
                            text = number.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = NuvioTheme.extendedColors.textTertiary
                        )
                    }
                }
                Text(
                    text = chapter.title ?: stringResource(R.string.player_chapter_number, number),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isCurrent) NuvioTheme.colors.Primary else NuvioTheme.colors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatTime(chapter.startMs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.extendedColors.textSecondary
                )
            }
            if (isCurrent && endMs > chapter.startMs) {
                val remainingSeconds by remember(timeline, endMs) {
                    derivedStateOf { chapterRemainingSeconds(endMs, timeline.value.currentPosition) }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(start = 40.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .animatedFillMaxWidth {
                                    val positionMs = timeline.value.currentPosition
                                    ((positionMs - chapter.startMs).toFloat() / (endMs - chapter.startMs)).coerceIn(0f, 1f)
                                }
                                .background(NuvioTheme.colors.Primary)
                        )
                    }
                    Text(
                        text = stringResource(R.string.player_chapter_remaining, formatTime(remainingSeconds * 1_000L)),
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvioTheme.extendedColors.textTertiary
                    )
                }
            }
        }
    }
}
