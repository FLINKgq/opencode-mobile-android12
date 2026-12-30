package ai.opencode.feature.composer.modelpicker

import ai.opencode.core.motion.Motion
import ai.opencode.core.motion.MotionTunables
import ai.opencode.core.motion.rememberReduceMotion
import ai.opencode.core.ui.BrandAssets
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.TemplateAssetImage
import ai.opencode.core.ui.rememberHighContrast
import ai.opencode.server.model.ModelProviderGroup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * One Picker's layout metrics and options at their shipped defaults; its timing is
 * [OnePickerTiming].
 */
object OnePickerTunables {
    /** "Compact height" (320…640). */
    const val COMPACT_HEIGHT = 460.0

    /** "Side inset" (0…24). */
    const val SIDE_INSET = 8.0

    /** "Bottom inset" (0…24). */
    const val BOTTOM_INSET = 8.0

    /** "Search keyboard gap" (0…20). */
    const val KEYBOARD_GAP = 6.0

    /** "Top corners" (16…48). */
    const val TOP_RADIUS = 16.0

    /** "Bottom corners" (16…56). */
    const val BOTTOM_RADIUS = 16.0

    /** "Row height" (44…62). */
    const val ROW_HEIGHT = 50.0

    /** "Recent rows" (0…6). */
    const val RECENTS = 3

    /** "Level dimness" (0.25…0.85). */
    const val LEVEL_ALPHA = 0.50

    /** "Scroll edge fade" (0…40). */
    const val EDGE_FADE = 24.0

    /** "Drag closes past" (32…220). */
    const val DRAG_CLOSES = 88.0

    /** "Throw closes at (pt/s)" (200…2400). */
    const val THROW_CLOSES = 680.0

    /** "Show providers below Recent". */
    const val SHOWS_ALL_MODELS = true

    /** "Provider logo on chip". */
    const val CHIP_SHOWS_LOGO = true

    /** "Arc glyph on chip". */
    const val CHIP_SHOWS_ARC = false

    /** "Arc glyph on rows". */
    const val ROW_SHOWS_ARC = false

    /** "Level word on chip". */
    const val CHIP_SHOWS_LEVEL_WORD = false

    /** "Chevron on chip". */
    const val CHIP_SHOWS_CHEVRON = false
}

/**
 * One Picker's motion, on the shared roles. It grows out of the chip on `Motion.panelOpen` and
 * folds back on `Motion.panelClose`, its bottom edge riding the keyboard on `Motion.keyboard`; a
 * rest changes on `Motion.layout`, and a drag let go settles on `Motion.release`.
 */
object OnePickerTiming {
    /** Narrow to wide, the width gets there first: `panelOpen` quickened by `widthLead`. */
    val widthDuration: Double
        get() = Motion.panelOpen.curve().duration / max(MotionTunables.widthLead.value, 1.0)
}

/**
 * The model family's or provider's monochrome mark (`provider-<id>` in [BrandAssets]), or a
 * filled rounded-square monogram with the bold initial knocked out, for unknown or custom local
 * providers.
 */
object OnePickerProviderMark {
    private val modelFamilyAssets = mapOf(
        "deepseek" to "deepseek",
        "kimi" to "kimi-for-coding",
        "moonshot" to "moonshotai",
        "glm" to "zai",
        "claude" to "anthropic",
        "gpt" to "openai",
        "o1" to "openai",
        "o3" to "openai",
        "o4" to "openai",
        "gemini" to "google",
        "gemma" to "google",
        "grok" to "xai",
        "qwen" to "alibaba",
        "minimax" to "minimax",
        "mistral" to "mistral",
        "devstral" to "mistral",
        "codestral" to "mistral",
        "llama" to "llama",
        "muse" to "llama",
        "longcat" to "longcat",
        "mimo" to "xiaomi",
        "step" to "stepfun",
    )

    private val assetAliases: Map<String, String> = mapOf(
        "ollama" to "ollama-cloud",
        "bedrock" to "amazon-bedrock",
        "vertex" to "google-vertex",
        "copilot" to "github-copilot",
        "moonshot" to "moonshotai",
        "meta" to "llama",
        "meta-llama" to "llama",
        "zhipu" to "zhipuai",
        "siliconflow" to "siliconflow-cn",
        "minimax" to "minimax-cn",
    )

    /**
     * A real asset name, or null when the provider is unknown, so callers draw the filled fallback
     * instead of the stroked `provider-synthetic` sparkles.
     */
    fun resolvedAssetName(
        providerID: String,
        canonical: String?,
        modelID: String? = null,
        exists: (String) -> Boolean = BrandAssets::exists,
    ): String? {
        val familyToken = modelID.orEmpty().substringAfterLast('/').lowercase().takeWhile { it.isLetterOrDigit() }
        val familyAsset = modelFamilyAssets[familyToken] ?: modelFamilyAssets[familyToken.takeWhile { it.isLetter() }]
        familyAsset?.let { asset ->
            val name = "provider-$asset"
            if (exists(name)) return name
        }
        val stripped = if (providerID.startsWith("console-")) providerID.drop(8) else null
        val expanded = buildList {
            for (item in listOfNotNull(providerID, canonical, stripped)) {
                add(item)
                assetAliases[item.lowercase()]?.let(::add)
            }
        }
        return expanded.asSequence()
            .filter { it != "synthetic" }
            .map { "provider-$it" }
            .firstOrNull(exists)
    }

    /** The same theme-aware brand tint for the model mark and the activity orb. */
    fun brandColor(asset: String?, dark: Boolean): Color? = when (asset) {
        "provider-deepseek" -> if (dark) Color(0xFF8DA8FF) else Color(0xFF4059CE)
        "provider-kimi-for-coding", "provider-moonshotai" -> if (dark) Color(0xFF80D6EE) else Color(0xFF21768E)
        "provider-zai" -> if (dark) Color(0xFFBCA3FF) else Color(0xFF6944B3)
        "provider-anthropic", "provider-mistral" -> if (dark) Color(0xFFF5AB82) else Color(0xFFA84B28)
        "provider-openai", "provider-openai-codex", "provider-xai" -> if (dark) Color.White else Color(0xFF202020)
        "provider-google" -> if (dark) Color(0xFF83B5FF) else Color(0xFF235EBE)
        "provider-alibaba" -> if (dark) Color(0xFFA8A1FF) else Color(0xFF5548B1)
        "provider-llama" -> if (dark) Color(0xFF79B5FF) else Color(0xFF176ACB)
        "provider-longcat" -> if (dark) Color(0xFF55E777) else Color(0xFF19873C)
        "provider-minimax", "provider-minimax-cn", "provider-xiaomi" -> if (dark) Color(0xFFFF9C7D) else Color(0xFFAC442B)
        "provider-stepfun" -> if (dark) Color(0xFF67D6CD) else Color(0xFF157D76)
        else -> null
    }

    /** The activity orb's stroke tint: the brand tint, except DeepSeek's leans violet. */
    fun activityColor(asset: String?, dark: Boolean): Color? = when (asset) {
        "provider-deepseek" -> if (dark) Color(0xFFA98CFF) else Color(0xFF6C48D8)
        else -> brandColor(asset, dark)
    }

    /** The uppercase initial for the filled fallback mark. */
    fun fallbackInitial(providerID: String): String {
        val title = ModelProviderGroup.canonicalVendorTitle(providerID).trim()
        val first = title.firstOrNull { it.isLetterOrDigit() } ?: return "M"
        return first.toString().uppercase()
    }
}

/** Decorative, [size] square, in [tint] (or the content colour). */
@Composable
fun OnePickerProviderMark(
    providerID: String,
    modifier: Modifier = Modifier,
    canonical: String? = null,
    size: Dp = 20.dp,
    tint: Color = Color.Unspecified,
    modelID: String? = null,
) {
    val asset = remember(providerID, canonical, modelID) { OnePickerProviderMark.resolvedAssetName(providerID, canonical, modelID) }
    if (asset != null) {
        val color = OnePickerProviderMark.brandColor(asset, OpenCodeTheme.colors.isDark) ?: tint
        TemplateAssetImage(asset, modifier.size(size), color)
        return
    }
    val initial = remember(providerID) { OnePickerProviderMark.fallbackInitial(providerID) }
    val color = if (tint.isSpecified) tint else LocalContentColor.current
    val measurer = rememberTextMeasurer()
    Canvas(
        modifier
            .size(size)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .clearAndSetSemantics {},
    ) {
        val inset = this.size.width * 0.06f
        val side = this.size.width - inset * 2
        drawRoundRect(color, Offset(inset, inset), Size(side, side), CornerRadius(side * 0.28f))
        val text = measurer.measure(
            initial,
            TextStyle(fontSize = (size.value * 0.56f).roundToInt().sp, fontWeight = FontWeight.Bold),
        )
        drawText(
            text,
            color = Color.Black,
            topLeft = Offset((this.size.width - text.size.width) / 2, (this.size.height - text.size.height) / 2),
            blendMode = BlendMode.Clear,
        )
    }
}

/**
 * The level arc sweeping on `Motion.microIn` as the level changes. Off by default
 * (`CHIP_SHOWS_ARC`, `ROW_SHOWS_ARC`).
 */
@Composable
fun AnimatedLevelArc(
    scale: ModelLevelScale,
    level: String?,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
    color: Color = LocalContentColor.current,
) {
    val reduceMotion = rememberReduceMotion()
    val pose = LevelArc.pose(scale.index(level), max(scale.count, 1))
    val fill by animateFloatAsState(pose.fill.toFloat(), Motion.microIn.animation(reduceMotion = reduceMotion), label = "arcFill")
    val lit by animateFloatAsState(min(pose.lit, 1.0).toFloat(), Motion.microIn.animation(reduceMotion = reduceMotion), label = "arcLit")
    val increased = rememberHighContrast()
    val track = if (increased) min(LevelArc.TRACK_OPACITY * 1.7, 0.7) else LevelArc.TRACK_OPACITY
    val span = LevelScrubberTunables.arcSpan
    Canvas(modifier.size(size).clearAndSetSemantics {}) {
        val strokePx = LevelArc.stroke(size.value.toDouble(), needle = false).toFloat() * density
        LevelArc.draw(this, fill = 1.0, span = span, color = color.copy(alpha = color.alpha * track.toFloat()), stroke = strokePx)
        LevelArc.draw(this, fill = fill.toDouble(), span = span, color = color.copy(alpha = color.alpha * lit), stroke = strokePx)
    }
}
