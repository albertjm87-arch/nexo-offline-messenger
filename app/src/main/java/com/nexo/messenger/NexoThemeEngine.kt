package com.nexo.messenger

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

object NexoThemeEngine {

    private val darkBase = Color(0xFF07111F)
    private val white = Color(0xFFF2F7FF)
    private val mutedFallback = Color(0xFFB8C9DC)

    private const val MIN_TEXT_CONTRAST = 4.5f

    fun createAdaptivePalette(
        colors: NexoExtractedColors
    ): NexoPalette {
        val dominant = colors.dominant

        val background = blend(
            dominant,
            darkBase,
            0.88f
        )

        val textColor = bestTextColor(background)

        val surfaceSeed = colors.muted
            ?: colors.darkVibrant
            ?: dominant

        val proposedSurface = blend(
            background,
            surfaceSeed,
            0.18f
        )

        val surface = createReadableSurface(
            proposedSurface,
            textColor
        )

        val accentSeed = colors.vibrant
            ?: colors.lightVibrant
            ?: colors.darkVibrant
            ?: dominant

        val mutedText = createReadableMutedText(
            background = background,
            surface = surface,
            textColor = textColor
        )

        val accent = createReadableAccent(
            seedColor = accentSeed,
            backgrounds = listOf(background, surface)
        )

        return NexoPalette(
            background = background,
            surface = surface,
            primary = accent,
            text = textColor,
            mutedText = mutedText,
            glassLine = accent.copy(alpha = 0.22f),
            accent = accent
        )
    }

    fun bestTextColor(background: Color): Color {
        val whiteContrast = contrastRatio(white, background)
        val darkContrast = contrastRatio(Color.Black, background)

        return if (whiteContrast >= darkContrast) {
            white
        } else {
            Color.Black
        }
    }

    private fun createReadableSurface(
        proposedSurface: Color,
        textColor: Color
    ): Color {
        if (
            contrastRatio(textColor, proposedSurface) >=
            MIN_TEXT_CONTRAST
        ) {
            return proposedSurface
        }

        var low = 0f
        var high = 1f

        repeat(20) {
            val middle = (low + high) / 2f
            val candidate = blend(
                proposedSurface,
                darkBase,
                middle
            )

            if (
                contrastRatio(textColor, candidate) >=
                MIN_TEXT_CONTRAST
            ) {
                high = middle
            } else {
                low = middle
            }
        }

        return blend(proposedSurface, darkBase, high)
    }

    private fun createReadableMutedText(
        background: Color,
        surface: Color,
        textColor: Color
    ): Color {
        val candidate = blend(textColor, background, 0.25f)

        val candidateReadable =
            contrastRatio(candidate, background) >= MIN_TEXT_CONTRAST &&
            contrastRatio(candidate, surface) >= MIN_TEXT_CONTRAST

        if (candidateReadable) {
            return candidate
        }

        val fallbackReadable =
            contrastRatio(mutedFallback, background) >= MIN_TEXT_CONTRAST &&
            contrastRatio(mutedFallback, surface) >= MIN_TEXT_CONTRAST

        return if (fallbackReadable) mutedFallback else textColor
    }

    private fun createReadableAccent(
        seedColor: Color,
        backgrounds: List<Color>
    ): Color {
        fun meetsContrast(color: Color): Boolean {
            return backgrounds.all { background ->
                contrastRatio(color, background) >= MIN_TEXT_CONTRAST
            }
        }

        if (meetsContrast(seedColor)) {
            return seedColor
        }

        var low = 0f
        var high = 1f

        repeat(20) {
            val middle = (low + high) / 2f
            val candidate = blend(seedColor, white, middle)

            if (meetsContrast(candidate)) {
                high = middle
            } else {
                low = middle
            }
        }

        return blend(seedColor, white, high)
    }

    fun contrastRatio(
        foreground: Color,
        background: Color
    ): Float {
        val foregroundLuminance = relativeLuminance(foreground)
        val backgroundLuminance = relativeLuminance(background)

        val lighter = maxOf(foregroundLuminance, backgroundLuminance)
        val darker = minOf(foregroundLuminance, backgroundLuminance)

        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun relativeLuminance(color: Color): Float {
        fun linearize(channel: Float): Float {
            return if (channel <= 0.04045f) {
                channel / 12.92f
            } else {
                ((channel + 0.055f) / 1.055f).pow(2.4f)
            }
        }

        val red = linearize(color.red)
        val green = linearize(color.green)
        val blue = linearize(color.blue)

        return 0.2126f * red +
            0.7152f * green +
            0.0722f * blue
    }

    private fun blend(
        start: Color,
        end: Color,
        amount: Float
    ): Color {
        val fraction = amount.coerceIn(0f, 1f)

        return Color(
            red = start.red + (end.red - start.red) * fraction,
            green = start.green + (end.green - start.green) * fraction,
            blue = start.blue + (end.blue - start.blue) * fraction,
            alpha = 1f
        )
    }
}
