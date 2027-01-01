package com.coderGtm.yantra.core.runtime

import com.coderGtm.yantra.core.shell.Shell
import com.coderGtm.yantra.core.shell.ShellManager
import com.coderGtm.yantra.gui.desktop.model.AppInfo
import com.coderGtm.yantra.gui.shell.DesktopShell
import com.coderGtm.yantra.ui.screens.gui.NativeGuiState
import com.coderGtm.yantra.ui.screens.main.MainActivityUiRefs
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class LauncherRuntimeAndShellTest {

    @After
    fun tearDown() {
        LauncherRuntime.destroyAll()
    }

    @Test
    fun unregisterShell_destroysCustomShellAndProtectsBuiltIns() {
        LauncherRuntime.shellManager = ShellManager()
        val cliShell: Shell = mock()
        val guiShell: Shell = mock()
        val customShell: Shell = mock()

        LauncherRuntime.registerShell("cli", cliShell)
        LauncherRuntime.registerShell("gui", guiShell)
        LauncherRuntime.registerShell("custom", customShell)

        assertFalse(LauncherRuntime.unregisterShell("cli"))
        assertFalse(LauncherRuntime.unregisterShell("gui"))

        assertTrue(LauncherRuntime.switchShell("custom"))
        assertTrue(LauncherRuntime.unregisterShell("custom"))

        verify(customShell).destroy()
        assertFalse(LauncherRuntime.hasShell("custom"))
        assertTrue(LauncherRuntime.currentShell === cliShell)
    }

    @Test
    fun desktopShell_onBackPressed_closesOverlaysInPriorityOrder() {
        val state = NativeGuiState().apply {
            selectedAppForMenu = AppInfo("com.example.app", "App", null)
            isSettingsOpen = true
            isDrawerOpen = true
        }
        val uiRefs: MainActivityUiRefs = mock()
        org.mockito.kotlin.whenever(uiRefs.nativeGuiState).thenReturn(state)
        val shell = DesktopShell(uiRefs)

        assertTrue(shell.onBackPressed())
        assertNull(state.selectedAppForMenu)
        assertTrue(state.isSettingsOpen)
        assertTrue(state.isDrawerOpen)

        assertTrue(shell.onBackPressed())
        assertFalse(state.isSettingsOpen)
        assertTrue(state.isDrawerOpen)

        assertTrue(shell.onBackPressed())
        assertFalse(state.isDrawerOpen)
    }
}
