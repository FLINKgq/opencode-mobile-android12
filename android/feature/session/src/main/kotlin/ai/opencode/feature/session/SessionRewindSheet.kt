package ai.opencode.feature.session

import ai.opencode.core.R as CoreR
import ai.opencode.core.store.StoreOf
import ai.opencode.core.store.observe
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeIconButton
import ai.opencode.core.ui.OpenCodeIconButtonStyle
import ai.opencode.core.ui.OpenCodeSearchField
import ai.opencode.core.ui.OpenCodeShape
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.SFSymbol
import ai.opencode.feature.composer.OpenCodeBottomSheet
import ai.opencode.feature.session.SessionFeature.Action
import ai.opencode.feature.session.SessionFeature.State
import ai.opencode.feature.transcript.R as TranscriptR
import ai.opencode.feature.transcript.TranscriptEntry
import ai.opencode.feature.transcript.user.TranscriptUserMessage
import ai.opencode.server.model.OpenCodeTranscriptItem
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal data class RewindChoice(val id: String, val text: String, val attachments: String)

/** Share the transcript's grouping so a multipart prompt appears once, even without text. */
internal fun rewindChoices(items: List<OpenCodeTranscriptItem>): List<RewindChoice> =
    TranscriptEntry.build(items).asReversed().mapNotNull { entry ->
        if (entry !is TranscriptEntry.UserGroup) return@mapNotNull null
        val message = TranscriptUserMessage.from(entry)?.takeIf { it.canRewind } ?: return@mapNotNull null
        RewindChoice(
            message.id,
            message.displayText.trim(),
            (message.files.map { it.name } + message.images.mapNotNull { it.name }).joinToString(" · "),
        )
    }.distinctBy { it.id }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionRewindSheet(store: StoreOf<State, Action>, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = OpenCodeTheme.colors
    val visible by store.observe { it.visibleItems }
    val hasEarlier by store.observe { it.hasEarlierItems }
    val loading by store.observe { it.isLoadingEarlier }
    val earlierFailed by store.observe { it.earlierHistoryError != null }
    val prompts = remember(visible) { rewindChoices(visible) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, prompts) {
        val term = query.trim()
        if (term.isEmpty()) prompts else prompts.filter {
            it.text.contains(term, ignoreCase = true) || it.attachments.contains(term, ignoreCase = true)
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(query) { list.scrollToItem(0) }
    OpenCodeBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, modifier = Modifier.testTag("rewind-chat")) {
        Column(
            Modifier.align(Alignment.CenterHorizontally)
                .widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.session_rewind_chat), Modifier.weight(1f),
                    style = OpenCodeTextStyles.headline, color = colors.text,
                )
                OpenCodeIconButton(
                    SFSymbol.Xmark, stringResource(CoreR.string.common_close), onClick = onDismiss,
                    style = OpenCodeIconButtonStyle.Standard,
                )
            }
            OpenCodeSearchField(
                value = query, onValueChange = { query = it },
                placeholder = stringResource(android.R.string.search_go), modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(TranscriptR.string.transcript_undone_undo_hint),
                style = OpenCodeTextStyles.footnote, color = colors.secondaryText,
            )
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false).padding(bottom = 12.dp),
                state = list, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (filtered.isEmpty() && !loading) {
                    item {
                        Text(
                            if (query.isBlank()) stringResource(TranscriptR.string.transcript_empty_title)
                            else stringResource(R.string.session_folder_search_empty_title, query.trim()),
                            Modifier.padding(vertical = 16.dp), color = colors.secondaryText, style = OpenCodeTextStyles.body,
                        )
                    }
                }
                items(filtered, key = { it.id }) { prompt ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(OpenCodeShape.control)
                            .background(colors.userBubble)
                            .clickable(role = Role.Button, onClickLabel = stringResource(TranscriptR.string.transcript_message_revert_to_here)) {
                                onDismiss()
                                store.send(Action.RevertToHereTapped(prompt.id, messagesOnly = true))
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            if (prompt.text.isNotEmpty()) {
                                Text(prompt.text, color = colors.text, style = OpenCodeTextStyles.body, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            if (prompt.attachments.isNotEmpty() || prompt.text.isEmpty()) {
                                val fallback = stringResource(CoreR.string.core_attachment_file_label)
                                Text(
                                    prompt.attachments.ifEmpty { fallback }, color = colors.secondaryText,
                                    style = OpenCodeTextStyles.footnote, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        OpenCodeIcon(SFSymbol.ArrowUturnBackward, contentDescription = null, size = 19.dp, tint = colors.secondaryText)
                    }
                }
                if (earlierFailed) item { Text(stringResource(R.string.session_load_earlier_failed), color = colors.secondaryText) }
                if (hasEarlier || loading) {
                    item {
                        TextButton(
                            onClick = { store.send(Action.ShowEarlierTapped) }, enabled = !loading, modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(if (loading) R.string.session_media_loading_earlier else R.string.session_media_load_earlier))
                        }
                    }
                }
            }
        }
    }
}
