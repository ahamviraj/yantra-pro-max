package com.coderGtm.yantra.plugins.widgets

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeclarativeWidgetRendererTest {

    @Test
    fun resolveTemplateText_substitutesKnownKeysAndClearsMissing() {
        val resolved = resolveTemplateText(
            template = "Time: {{ time }} | Note: {{note}} | Missing: {{unknown}}",
            state = mapOf("time" to "14:30", "note" to "Focus")
        )
        assertEquals("Time: 14:30 | Note: Focus | Missing: ", resolved)
    }

    @Test
    fun parseHexColorOrNull_parsesRgbAndArgbAndRejectsInvalid() {
        assertEquals(Color(0xFF112233), parseHexColorOrNull("#112233"))
        assertEquals(Color(0x80112233.toInt()), parseHexColorOrNull("#80112233"))
        assertNull(parseHexColorOrNull("#12345"))
        assertNull(parseHexColorOrNull("not-a-color"))
    }
}
