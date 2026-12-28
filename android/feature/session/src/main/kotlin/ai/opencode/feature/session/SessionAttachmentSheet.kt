package ai.opencode.feature.session

import ai.opencode.core.R as CoreR
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeIconButton
import ai.opencode.core.ui.OpenCodeIconButtonStyle
import ai.opencode.core.ui.OpenCodeShape
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.SFSymbol
import ai.opencode.core.ui.openCodeHairline
import ai.opencode.feature.composer.AttachmentMenuItem
import ai.opencode.feature.composer.OpenCodeBottomSheet
import ai.opencode.feature.composer.R as ComposerR
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionAttachmentSheet(
    items: List<AttachmentMenuItem>,
    onChoose: (AttachmentMenuItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val colors = OpenCodeTheme.colors
    val (pickers, extras) = items.partition { it in attachmentPickers }
    OpenCodeBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, modifier = Modifier.testTag("attachment-menu")) {
        Column(
            Modifier.align(Alignment.CenterHorizontally)
                .widthIn(max = 480.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(ComposerR.string.composer_plus_add_attachment_description),
                    Modifier.weight(1f),
                    style = OpenCodeTextStyles.body,
                    color = colors.text,
                )
                OpenCodeIconButton(
                    SFSymbol.Xmark,
                    stringResource(CoreR.string.common_close),
                    onClick = {
                        scope.launch {
                            sheet.hide()
                            if (!sheet.isVisible) onDismiss()
                        }
                    },
                    style = OpenCodeIconButtonStyle.Standard,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (item in pickers) {
                    Column(
                        Modifier.weight(1f)
                            .heightIn(min = 88.dp)
                            .clip(OpenCodeShape.control)
                            .background(colors.userBubble)
                            .openCodeHairline(OpenCodeShape.control)
                            .testTag(item.testTag)
                            .clickable(role = Role.Button) { onChoose(item) }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    ) {
                        OpenCodeIcon(item.systemImage, contentDescription = null, size = 24.dp, tint = colors.accent)
                        Text(item.title, style = OpenCodeTextStyles.subheadline, color = colors.text, textAlign = TextAlign.Center)
                    }
                }
            }
            if (extras.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().clip(OpenCodeShape.control).background(colors.userBubble)) {
                    for (item in extras) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag(item.testTag)
                                .clickable(role = Role.Button) { onChoose(item) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OpenCodeIcon(item.systemImage, contentDescription = null, size = 20.dp, tint = colors.secondaryText)
                            Text(item.title, style = OpenCodeTextStyles.subheadline, color = colors.text)
                        }
                    }
                }
            }
        }
    }
}

private val attachmentPickers = setOf(AttachmentMenuItem.Camera, AttachmentMenuItem.Photos, AttachmentMenuItem.Files)
private val AttachmentMenuItem.testTag: String get() = "attachment-menu-${name.lowercase()}"
