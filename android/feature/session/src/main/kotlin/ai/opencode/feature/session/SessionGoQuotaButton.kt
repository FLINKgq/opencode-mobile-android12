package ai.opencode.feature.session

import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.appFormattingLocale
import ai.opencode.server.model.OpenCodeGoQuota
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

@Composable
internal fun SessionGoQuotaButton(state: GoQuotaState, refresh: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val dark = OpenCodeTheme.colors.isDark
    val accent = if (dark) {
        listOf(Color(0xFFA4BCFF), Color(0xFF66DBC0), Color(0xFFD4AAF2))
    } else {
        listOf(Color(0xFF3659A7), Color(0xFF116A58), Color(0xFF79429C))
    }
    val windows = (state as? GoQuotaState.Available)?.quota?.let { listOf(it.rolling, it.weekly, it.monthly) }
    val title = stringResource(R.string.session_go_quota_title)
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    Box {
        Box(
            modifier = Modifier.size(headerButtonSize).clip(CircleShape)
                .clickable(role = Role.Button) {
                    expanded = true
                    refresh()
                }
                .semantics { contentDescription = title },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(36.dp).padding(2.dp)) {
                val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                accent.forEachIndexed { index, color ->
                    val start = -82f + index * 120f
                    val fill = windows?.get(index)?.remaining?.toFloat() ?: 0f
                    drawArc(track, start, 104f, useCenter = false, style = stroke)
                    if (fill > 0) drawArc(color, start, 104f * fill, useCenter = false, style = stroke)
                }
            }
            Text("%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.clearAndSetSemantics {})
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Column(
                Modifier.widthIn(min = 245.dp, max = 300.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (windows != null) {
                    val periods = listOf(
                        stringResource(R.string.session_go_quota_rolling),
                        stringResource(R.string.session_go_quota_weekly),
                        stringResource(R.string.session_go_quota_monthly),
                    )
                    windows.forEachIndexed { index, window ->
                        if (index > 0) HorizontalDivider()
                        GoQuotaRow(periods[index], window, accent[index])
                    }
                } else {
                    val message = when (state) {
                        GoQuotaState.Loading -> R.string.session_go_quota_loading
                        GoQuotaState.Failed -> R.string.session_go_quota_failed
                        else -> R.string.session_go_quota_unavailable
                    }
                    Text(
                        stringResource(message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun GoQuotaRow(period: String, window: OpenCodeGoQuota.Window, color: Color) {
    val locale = appFormattingLocale()
    val remaining = remember(window.remaining, locale) { NumberFormat.getPercentInstance(locale).format(window.remaining) }
    val reset = remember(window.resetsAt, locale) {
        window.resetsAt.takeIf { it > 0 }?.let {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(it))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(6.dp).background(color, CircleShape))
            Text(period, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Text(
                stringResource(R.string.session_go_quota_remaining, remaining),
                color = color,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        reset?.let {
            Text(
                stringResource(R.string.session_go_quota_resets, it),
                Modifier.padding(start = 14.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
