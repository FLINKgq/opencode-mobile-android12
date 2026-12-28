package ai.opencode.feature.media

import ai.opencode.core.R as CoreR
import ai.opencode.core.dependencies.dependency
import ai.opencode.core.files.AttachmentFileType
import ai.opencode.core.ui.FileTypeIcon
import ai.opencode.core.ui.OpenCodeAlertDialog
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeIconButton
import ai.opencode.core.ui.OpenCodeIconButtonStyle
import ai.opencode.core.ui.OpenCodeShape
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.SFSymbol
import ai.opencode.core.ui.drawerPanHorizontalScroller
import ai.opencode.core.ui.fileTypeIconName
import ai.opencode.core.ui.openCodeHairline
import ai.opencode.server.OpenCodeServer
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// `FileAttachmentCard` and `AgentFileCards`. They live here, below the composer and the transcript,
// because media's image gallery shows file cards between its previews; the composer's own chips
// (`ComposerFileChip`, `TranscriptFileChips`) stay in `:feature:composer`.

/**
 * The shared two-line attachment card with a tint for recognized file types.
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
    trailingAction: (@Composable () -> Unit)? = null,
    detail: @Composable () -> Unit,
) {
    val type = remember(name, mime) { fileTypeIconName(name, mime) }
    val accent = if (isUnavailable) null else fileCardAccent(type)
    val colors = OpenCodeTheme.colors
    val fill = accent?.copy(alpha = if (colors.isDark) 0.06f else 0.08f)
        ?.compositeOver(if (colors.isDark) colors.canvas else surfaceColor) ?: surfaceColor
    val iconColor = accent ?: colors.secondaryText
    val iconFill = iconColor.copy(alpha = if (colors.isDark) 0.19f else 0.14f).compositeOver(fill)
    val contentPadding = if (compact) 10.dp else 12.dp
    Row(
        modifier
            .width(width)
            .heightIn(min = height)
            .background(fill, shape)
            .openCodeHairline(shape)
            .padding(horizontal = TranscriptMetrics.standard),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
    ) {
        val iconSlot = if (compact) {
            Modifier.size(36.dp).background(iconFill, OpenCodeShape.control)
        } else {
            Modifier.align(Alignment.Bottom)
                .size(width = 52.dp, height = 56.dp)
                .background(iconFill, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
        }
        Box(iconSlot, contentAlignment = Alignment.Center) {
            when {
                isUnavailable -> OpenCodeIcon("exclamationmark.triangle", contentDescription = null, tint = colors.secondaryText)
                compact -> FileTypeIcon(name, mime = mime, size = 26.dp)
                else -> AttachmentTypeMark(type, name, mime, iconColor)
            }
        }
        Column(
            Modifier.weight(1f).padding(vertical = contentPadding),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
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
        if (trailingAction != null) {
            trailingAction()
        } else if (trailingSymbolName != null) {
            OpenCodeIcon(trailingSymbolName, contentDescription = null, size = 14.dp, tint = OpenCodeTheme.colors.tertiaryText)
        }
    }
}

@Composable
private fun AttachmentTypeMark(type: String, name: String, mime: String?, tint: Color) {
    val symbol = when (type) {
        "local-spreadsheet" -> "tablecells"
        "powerpoint" -> "play.rectangle.on.rectangle"
        "html", "json" -> "chevron.left.forwardslash.chevron.right"
        "image", "svg" -> "photo"
        "audio" -> "waveform"
        "video" -> "film"
        "zip" -> "archivebox"
        else -> null
    }
    if (symbol == null) {
        FileTypeIcon(name, mime = mime, size = 23.dp)
    } else {
        OpenCodeIcon(symbol, contentDescription = null, size = 21.dp, tint = tint)
    }
}

private fun fileCardAccent(icon: String): Color? = when (icon) {
    "pdf" -> Color(0xFFEF5350)
    "word", "markdown", "document" -> Color(0xFF428CE7)
    "local-spreadsheet" -> Color(0xFF37A46E)
    "powerpoint" -> Color(0xFFF17842)
    "zip" -> Color(0xFFAFB42B)
    "image", "svg" -> Color(0xFF26A69A)
    "html", "json" -> Color(0xFFE7A046)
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
    val dragContext = LocalMediaDragContext.current
    val listState = rememberLazyListState()
    LazyRow(
        modifier.fillMaxWidth().drawerPanHorizontalScroller({ listState.canScrollBackward }, { listState.canScrollForward }),
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(TranscriptMetrics.clustered),
    ) {
        items(files, key = { it.path }) { file ->
            val openDescription = stringResource(R.string.media_file_card_open_description, file.name)
            val size = (file.media?.byteCount ?: file.byteCount)?.takeIf { it >= 0 }?.let(AttachmentFileType::byteCount)
                ?: file.reportedSize
            val detail = if (size == null) file.typeLabel else stringResource(CoreR.string.core_attachment_subtitle, file.typeLabel, size)
            val cardWidth = if (files.size == 1) {
                Modifier.widthIn(max = 480.dp).fillParentMaxWidth()
            } else {
                Modifier
            }
            val server = dragContext.server
            val shareAction: (@Composable () -> Unit)? = if (server != null && !file.kind.isTimeBased) {
                { ShareFileCardButton(file, server, dragContext.directory) }
            } else {
                null
            }
            FileAttachmentCard(
                name = file.name,
                mime = file.mime,
                shape = shape,
                surfaceColor = OpenCodeTheme.colors.userBubble,
                trailingSymbolName = if (file.kind.isTimeBased) "play.fill" else "chevron.right",
                trailingAction = shareAction,
                modifier = cardWidth
                    // Holding drags the file out, served by the row's context; outside the clip and
                    // fill so the lifted card is the card as drawn.
                    .mediaDragSource(MediaDragPayload.AgentFile(file))
                    .clip(shape)
                    .mediaZoomSource(file.zoomSourceID, TranscriptMetrics.cardCornerRadius)
                    .clickable(role = Role.Button) { onOpen(file) }
                    .semantics {
                        contentDescription = openDescription
                        stateDescription = detail
                        testTag = "agent-file-card"
                    },
            ) { FileAttachmentDetail(detail) }
        }
    }
}

@Composable
private fun ShareFileCardButton(reference: AgentFileReference, server: OpenCodeServer, directory: String?) {
    val scope = rememberCoroutineScope()
    val share = remember { dependency(AgentFileShareClient) }
    var sharing by remember(reference, server, directory) { mutableStateOf(false) }
    var error by remember(reference, server, directory) { mutableStateOf<AgentFileError?>(null) }
    if (sharing) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
    } else {
        OpenCodeIconButton(
            SFSymbol.SquareAndArrowUp,
            stringResource(CoreR.string.common_share),
            onClick = {
                sharing = true
                scope.launch {
                    try {
                        val original = AgentFileLoader.original(server, reference, directory) ?: throw AgentFileError.Unreadable
                        val destination = AgentFileLoader.cacheURL(server, original.cacheKey, reference.name)
                        val file = AgentFileLoader.download(
                            original.request,
                            destination,
                            server,
                            maxBytes = AgentFileLoader.confirmationBytes,
                        ) { _, _ -> }
                        if (!share.share(file, reference.mime)) error = AgentFileError.Unreadable
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = failure as? AgentFileError ?: AgentFileError.network(failure)
                    } finally {
                        sharing = false
                    }
                }
            },
            modifier = Modifier.testTag("agent-file-share"),
            style = OpenCodeIconButtonStyle.Standard,
            iconSize = 21.dp,
        )
    }

    error?.let { failure ->
        val dismiss = { error = null }
        OpenCodeAlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.media_file_share_failed_title)) },
            text = { Text(failure.detail) },
            confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(CoreR.string.common_ok)) } },
        )
    }
}
