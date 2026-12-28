package ai.opencode.feature.media

import ai.opencode.core.ui.FileTypeIcon
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeShape
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.drawerPanHorizontalScroller
import ai.opencode.core.ui.fileTypeIconName
import ai.opencode.core.ui.openCodeHairline
import ai.opencode.server.model.AgentFileReference
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// `FileAttachmentCard` and `AgentFileCards`. They live here, below the composer and the transcript,
// because media's image gallery shows file cards between its previews; the composer's own chips
// (`ComposerFileChip`, `TranscriptFileChips`) stay in `:feature:composer`.

/**
 * The shared two-line attachment card. Recognized file types tint the surface and icon tile.
 */
@Composable
fun FileAttachmentCard(
    name: String,
    mime: String?,
    shape: Shape,
    surfaceColor: Color,
    modifier: Modifier = Modifier,
    isUnavailable: Boolean = false,
    width: Dp = 280.dp,
    height: Dp = 76.dp,
    compact: Boolean = false,
    detailLines: Int = 1,
    /** A quiet glyph after the text, such as play for media. */
    trailingSymbolName: String? = null,
    detail: @Composable () -> Unit,
) {
    val accent = remember(name, mime, isUnavailable) {
        if (isUnavailable) null else fileCardAccent(fileTypeIconName(name, mime))
    }
    val colors = OpenCodeTheme.colors
    val fill = accent?.copy(alpha = if (colors.isDark) 0.06f else 0.08f)
        ?.compositeOver(if (colors.isDark) colors.canvas else surfaceColor) ?: surfaceColor
    val iconBackground = accent?.copy(alpha = if (colors.isDark) 0.17f else 0.13f)?.compositeOver(fill)
    val iconTileSize = if (compact) 36.dp else 52.dp
    Row(
        modifier
            .width(width)
            .heightIn(min = height)
            .background(fill, shape)
            .openCodeHairline(shape)
            .padding(horizontal = TranscriptMetrics.standard, vertical = if (compact) 10.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
    ) {
        val iconSlot = if (iconBackground != null) {
            Modifier.size(iconTileSize).background(iconBackground, OpenCodeShape.control)
        } else {
            Modifier.width(iconTileSize)
        }
        Box(iconSlot, contentAlignment = Alignment.Center) {
            if (isUnavailable) {
                OpenCodeIcon("exclamationmark.triangle", contentDescription = null, tint = OpenCodeTheme.colors.secondaryText)
            } else {
                FileTypeIcon(name, mime = mime, size = if (compact) 26.dp else 32.dp)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                name,
                style = (if (compact) OpenCodeTextStyles.subheadline else OpenCodeTextStyles.body)
                    .copy(fontWeight = FontWeight.Medium),
                color = OpenCodeTheme.colors.text,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            CompositionLocalProvider(
                LocalContentColor provides OpenCodeTheme.colors.secondaryText,
                LocalTextStyle provides OpenCodeTextStyles.caption1.copy(color = OpenCodeTheme.colors.secondaryText),
                LocalFileAttachmentDetailLines provides detailLines,
            ) { detail() }
        }
        if (trailingSymbolName != null) {
            OpenCodeIcon(trailingSymbolName, contentDescription = null, size = 14.dp, tint = OpenCodeTheme.colors.tertiaryText)
        }
    }
}

private fun fileCardAccent(icon: String): Color? = when (icon) {
    "pdf" -> Color(0xFFEF5350)
    "word" -> Color(0xFF428CE7)
    "local-spreadsheet" -> Color(0xFF37A46E)
    "powerpoint" -> Color(0xFFF17842)
    "zip" -> Color(0xFFAFB42B)
    "image" -> Color(0xFF26A69A)
    "audio" -> Color(0xFFB084E8)
    "video" -> Color(0xFFFF9800)
    else -> null
}

/** How many lines a card's detail may take. */
internal val LocalFileAttachmentDetailLines = compositionLocalOf { 1 }

/** A card's detail text with the card's line limit. */
@Composable
fun FileAttachmentDetail(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Text(
        text,
        modifier = modifier,
        color = color,
        maxLines = LocalFileAttachmentDetailLines.current,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Media and documents the agent pointed at, beneath the paragraph that names them. Each opens in
 * the viewer, which flies from its card, and drags the file out to other apps with
 * [LocalMediaDragContext]'s server.
 */
@Composable
fun AgentFileCards(files: List<AgentFileReference>, onOpen: (AgentFileReference) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(TranscriptMetrics.cardCornerRadius)
    val listState = rememberLazyListState()
    LazyRow(
        modifier.fillMaxWidth().drawerPanHorizontalScroller({ listState.canScrollBackward }, { listState.canScrollForward }),
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(TranscriptMetrics.clustered),
    ) {
        items(files, key = { it.path }) { file ->
            val openDescription = stringResource(R.string.media_file_card_open_description, file.name)
            val cardWidth = if (files.size == 1) {
                Modifier.widthIn(max = 480.dp).fillParentMaxWidth()
            } else {
                Modifier
            }
            FileAttachmentCard(
                name = file.name,
                mime = file.mime,
                shape = shape,
                surfaceColor = OpenCodeTheme.colors.userBubble,
                trailingSymbolName = if (file.kind.isTimeBased) "play.fill" else "chevron.right",
                modifier = cardWidth
                    // Holding drags the file out, served by the row's context; outside the clip and
                    // fill so the lifted card is the card as drawn.
                    .mediaDragSource(MediaDragPayload.AgentFile(file))
                    .clip(shape)
                    .mediaZoomSource(file.zoomSourceID, TranscriptMetrics.cardCornerRadius)
                    .clickable(role = Role.Button) { onOpen(file) }
                    .clearAndSetSemantics {
                        role = Role.Button
                        contentDescription = openDescription
                        stateDescription = file.typeLabel
                        testTag = "agent-file-card"
                        onClick { onOpen(file); true }
                    },
            ) { FileAttachmentDetail(file.typeLabel) }
        }
    }
}
