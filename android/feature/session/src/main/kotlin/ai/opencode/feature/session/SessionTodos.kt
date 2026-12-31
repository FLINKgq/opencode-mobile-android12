package ai.opencode.feature.session

import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.server.model.OpenCodeJSONValue
import ai.opencode.server.model.OpenCodeToolCall
import ai.opencode.server.model.OpenCodeTranscriptItem
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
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
                return rows.values.mapNotNull { row ->
                    val fields = row.obj ?: return@mapNotNull null
                    val text = fields["content"]?.string?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    SessionTodo(text, fields["status"]?.string ?: "pending")
                }
            }
            else -> Unit
        }
    }
    return emptyList()
}

@Composable
internal fun SessionTodos(todos: List<SessionTodo>, modifier: Modifier) {
    val colors = OpenCodeTheme.colors
    val height = (LocalConfiguration.current.screenHeightDp / 5).coerceAtMost(164)
    val scroll = rememberScrollState()
    Column(
        modifier.fillMaxWidth().heightIn(max = height.dp).verticalScroll(scroll)
            .padding(horizontal = 10.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        todos.forEach { todo ->
            val done = todo.status == "completed"
            val current = todo.status == "in_progress"
            val cancelled = todo.status == "cancelled"
            val mark = when {
                done -> "✓"
                current -> "●"
                cancelled -> "–"
                else -> "○"
            }
            val tint = when {
                done -> if (colors.isDark) Color(0xFF63D6A0) else Color(0xFF13794B)
                current -> if (colors.isDark) Color(0xFF86B5FF) else Color(0xFF245DC0)
                else -> colors.secondaryText
            }
            Row(verticalAlignment = Alignment.Top) {
                Text(mark, Modifier.width(24.dp), color = tint, style = OpenCodeTextStyles.subheadline)
                Text(
                    todo.content,
                    color = if (done || cancelled) colors.secondaryText else colors.text,
                    style = OpenCodeTextStyles.subheadline,
                )
            }
        }
    }
}
