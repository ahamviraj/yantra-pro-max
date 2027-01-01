package com.coderGtm.yantra.ui.components.gui.interaction

import androidx.compose.ui.geometry.Offset
import com.coderGtm.yantra.SYSTEM_PKG_CLI
import com.coderGtm.yantra.SYSTEM_PKG_SETTINGS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DragSessionTest {

    @Test
    fun testDragSessionProperties() {
        val session = DragSession(
            itemId = "com.example.test",
            source = DragSource.DRAWER,
            startPosition = Offset(10f, 20f),
            currentPosition = Offset(10f, 20f),
            hasMoved = false
        )

        assertEquals("com.example.test", session.itemId)
        assertEquals(DragSource.DRAWER, session.source)
        assertFalse(session.hasMoved)

        val updated = session.copy(currentPosition = Offset(50f, 60f), hasMoved = true)
        assertTrue(updated.hasMoved)
        assertEquals(Offset(50f, 60f), updated.currentPosition)
    }

    @Test
    fun calculateGridDropTarget_mapsColumnsWithoutDoubleDockOffset() {
        // 4 columns across 400px -> 100px per column; 4 rows across 800px -> 200px per row.
        val target = calculateGridDropTarget(
            localOffset = Offset(250f, 500f),
            gridWidth = 400f,
            gridHeight = 800f,
            columns = 4,
            rows = 4
        )
        assertEquals(GridDropTarget(column = 2, row = 2), target)
    }

    @Test
    fun calculateGridDropTarget_returnsNullWhenOverDockOrInvalidGrid() {
        assertNull(
            calculateGridDropTarget(
                localOffset = Offset(-10f, 100f),
                gridWidth = 400f,
                gridHeight = 800f,
                columns = 4,
                rows = 4
            )
        )
        assertNull(
            calculateGridDropTarget(
                localOffset = Offset(10f, 10f),
                gridWidth = 0f,
                gridHeight = 800f,
                columns = 4,
                rows = 4
            )
        )
    }

    @Test
    fun calculateGridDropTarget_clampsEdgesInsideGrid() {
        val target = calculateGridDropTarget(
            localOffset = Offset(500f, -20f),
            gridWidth = 400f,
            gridHeight = 800f,
            columns = 4,
            rows = 4
        )
        assertEquals(GridDropTarget(column = 3, row = 0), target)
    }

    @Test
    fun isSystemLauncherPackage_identifiesCliAndSettingsOnly() {
        assertTrue(isSystemLauncherPackage(SYSTEM_PKG_CLI))
        assertTrue(isSystemLauncherPackage(SYSTEM_PKG_SETTINGS))
        assertFalse(isSystemLauncherPackage("com.android.chrome"))
    }
}
