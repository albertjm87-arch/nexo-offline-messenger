package com.nexo.messenger

import androidx.compose.ui.graphics.Color

data class NexoPalette(
    val background: Color,
    val surface: Color,
    val primary: Color,
    val text: Color,
    val mutedText: Color,
    val glassLine: Color,
    val accent: Color
) {
    companion object {
        val Original = NexoPalette(
            background = Color(0xFF07111F),
            surface = Color(0xFF102947),
            primary = Color(0xFF75D7FF),
            text = Color(0xFFF2F7FF),
            mutedText = Color(0xFF9CB2CC),
            glassLine = Color(0xFF8CCFFF).copy(alpha = 0.22f),
            accent = Color(0xFF287BC5)
        )
    }
}
