package ai.opencode.core.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.svg.SvgDecoder
import coil3.svg.css

/** Special filenames win, then the longest matching dotted suffix, then the reported MIME type. */
fun fileTypeIconName(filename: String, mime: String? = null): String {
    val name = filename.substringAfterLast('/').substringAfterLast('\\').lowercase()
    fileIconByName(name)?.let { return it }
    var suffix = name
    while (suffix.isNotEmpty()) {
        val icon = when (suffix) {
            "docm", "dot", "dotx", "odt", "rtf" -> "word"
            "xls", "xlsx", "xlsm", "xlsb", "xlt", "xltx", "ods", "csv", "tsv" -> "local-spreadsheet"
            "pptm", "pps", "ppsx", "odp" -> "powerpoint"
            else -> fileIconByExtension(suffix)
        }
        if (icon != null) return icon
        suffix = suffix.substringAfter('.', "")
    }

    val type = mime?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    return when {
        type == "application/pdf" -> "pdf"
        type in wordMimeTypes || type.startsWith("application/vnd.openxmlformats-officedocument.wordprocessingml.") -> "word"
        type in spreadsheetMimeTypes || type.startsWith("application/vnd.openxmlformats-officedocument.spreadsheetml.") -> "local-spreadsheet"
        type in presentationMimeTypes || type.startsWith("application/vnd.openxmlformats-officedocument.presentationml.") -> "powerpoint"
        type in archiveMimeTypes -> "zip"
        type.startsWith("image/") -> "image"
        type.startsWith("audio/") -> "audio"
        type.startsWith("video/") -> "video"
        else -> "document"
    }
}

private val wordMimeTypes = setOf("application/msword", "application/rtf", "application/vnd.oasis.opendocument.text")
private val spreadsheetMimeTypes = setOf(
    "application/vnd.ms-excel", "application/vnd.oasis.opendocument.spreadsheet", "text/csv", "text/tab-separated-values",
)
private val presentationMimeTypes = setOf("application/vnd.ms-powerpoint", "application/vnd.oasis.opendocument.presentation")
private val archiveMimeTypes = setOf(
    "application/zip", "application/gzip", "application/x-tar", "application/x-7z-compressed", "application/vnd.rar",
)

/** Decorative. The surrounding surface announces the filename and type. */
@Composable
fun FileTypeIcon(
    filename: String,
    modifier: Modifier = Modifier,
    mime: String? = null,
    size: Dp = OpenCodeIconSize.medium,
) {
    val context = LocalContext.current
    val ink = if (OpenCodeTheme.colors.isDark) "white" else "black"
    val icon = remember(filename, mime) { fileTypeIconName(filename, mime) }
    val request = remember(context, icon, ink) {
        ImageRequest.Builder(context)
            .data("file:///android_asset/file-icons/$icon.svg")
            .css("svg { color: $ink; }")
            .decoderFactory(SvgDecoder.Factory())
            .build()
    }
    AsyncImage(request, contentDescription = null, modifier = modifier.size(size))
}
