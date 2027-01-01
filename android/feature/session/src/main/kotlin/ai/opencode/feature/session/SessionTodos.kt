package ai.opencode.feature.session

import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeShape
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.SFSymbol
import ai.opencode.core.ui.openCodeHairline
import ai.opencode.server.model.OpenCodeJSONValue
import ai.opencode.server.model.OpenCodeToolCall
import ai.opencode.server.model.OpenCodeTranscriptItem
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

internal data class SessionTodo(val content: String, val status: String)

// Each write replaces the list. Ignore partial input and failed writes while streaming.
internal fun sessionTodos(items: List<OpenCodeTranscriptItem>): List<SessionTodo> {
    for (item in items.asReversed()) {
        when (item) {
            is OpenCodeTranscriptItem.UserText, is OpenCodeTranscriptItem.UserImages,
            is OpenCodeTranscriptItem.UserFiles -> break
            is OpenCodeTranscriptItem.Tool -> {
                val call = item.call
                if (call.name != "todowrite" || call.status != OpenCodeToolCall.Status.Completed) continue
                val rows = call.metadata["todos"] as? OpenCodeJSONValue.Array
                    ?: call.input.obj?.get("todos") as? OpenCodeJSONValue.Array ?: continue
                val todos = rows.values.mapNotNull { row ->
                    val fields = row.obj ?: return@mapNotNull null
                    val text = fields["content"]?.string?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    SessionTodo(text, fields["status"]?.string ?: "pending")
                }
                return todos.takeIf { list ->
                    list.any { it.status != "completed" && it.status != "cancelled" }
                }.orEmpty()
            }
            else -> Unit
        }
    }
    return emptyList()
}

@Composable
internal fun SessionTodos(todos: List<SessionTodo>, modifier: Modifier) {
    if (todos.isEmpty()) return
    val colors = OpenCodeTheme.colors
    Column(
        modifier.fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(colors.codeBand, OpenCodeShape.sheet)
            .openCodeHairline(OpenCodeShape.sheet)
            .padding(6.dp),
    ) {
        todos.forEachIndexed { index, todo ->
            TodoRow(todo, first = index == 0, last = index == todos.lastIndex)
        }
    }
}

@Composable
private fun TodoRow(todo: SessionTodo, first: Boolean, last: Boolean) {
    val colors = OpenCodeTheme.colors
    val current = todo.status == "in_progress"
    val muted = todo.status == "completed" || todo.status == "cancelled"
    val style = OpenCodeTextStyles.callout
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp().coerceAtLeast(20.dp) }
    val markerWidth = 20.dp
    val inset = 8.dp
    val connector = colors.secondaryText.copy(alpha = 0.25f)
    Row(
        modifier = Modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .then(if (current) Modifier.background(colors.signal.copy(alpha = 0.1f), OpenCodeShape.card) else Modifier)
            .padding(horizontal = 10.dp)
            .drawBehind {
                // Anchor the marker to the first line, extending the stem through wrapped text.
                val center = markerWidth.toPx() / 2
                val x = if (layoutDirection == LayoutDirection.Ltr) center else size.width - center
                val y = inset.toPx() + lineHeight.toPx() / 2
                val gap = center + 2.dp.toPx()
                if (!first) drawLine(connector, Offset(x, 0f), Offset(x, y - gap), 1.dp.toPx())
                if (!last) drawLine(connector, Offset(x, y + gap), Offset(x, size.height), 1.dp.toPx())
            }
            .padding(vertical = inset),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(markerWidth, lineHeight), contentAlignment = Alignment.Center) {
            when (todo.status) {
                "completed" -> OpenCodeIcon(
                    SFSymbol.CheckmarkCircleFill, stringResource(R.string.session_status_done),
                    size = 20.dp, tint = if (colors.isDark) Color(0xFF63D6A0) else Color(0xFF13794B),
                )
                "in_progress" -> OpenCodeIcon(
                    SFSymbol.RecordCircle, stringResource(R.string.session_status_working),
                    size = 20.dp, tint = colors.signal,
                )
                "cancelled" -> OpenCodeIcon(
                    SFSymbol.MinusCircleFill, stringResource(R.string.session_shell_status_interrupted),
                    size = 18.dp, tint = colors.secondaryText,
                )
                else -> OpenCodeIcon(SFSymbol.Circle, null, size = 16.dp, tint = colors.tertiaryText)
            }
        }
        Text(
            todo.content,
            color = if (muted) colors.secondaryText else colors.strongText,
            style = style,
            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
