package com.coderGtm.yantra.plugins.lockscreen

import android.view.KeyEvent
import com.coderGtm.yantra.plugins.manager.PluginRegistry
import com.coderGtm.yantra.plugins.manager.PluginStateStore
import com.coderGtm.yantra.services.YantraAccessibilityService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LockscreenHostTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        YantraAccessibilityService.isDeviceLocked = false
    }

    @Test
    fun lockAndUnlock_persistsStateAndSyncsAccessibilityFlag() {
        val lockFile = File(tempFolder.root, "lock_state.json")
        val stateStore = PluginStateStore(File(tempFolder.root, "plugin_state.json"))
        val registry = PluginRegistry(tempFolder.newFolder("plugins"), null, stateStore)

        val host = LockscreenHost(LockStateStore(lockFile), registry)
        host.setLockPlugin("custom.lock")
        host.lock()

        assertTrue(host.isLocked)
        assertTrue(YantraAccessibilityService.isDeviceLocked)

        val reloaded = LockscreenHost(LockStateStore(lockFile), registry)
        assertTrue(reloaded.isLocked)
        assertEquals("custom.lock", reloaded.activeLockPluginId)

        reloaded.unlock()
        assertFalse(reloaded.isLocked)
        assertFalse(YantraAccessibilityService.isDeviceLocked)
    }

    @Test
    fun volumeBypassChord_emergencyUnlocksAndClearsActivePlugin() {
        var now = 1000L
        val detector = VolumeBypassDetector(holdThresholdMs = 2500L) { now }
        val lockFile = File(tempFolder.root, "lock_state2.json")
        val stateStore = PluginStateStore(File(tempFolder.root, "plugin_state2.json"))
        val registry = PluginRegistry(tempFolder.newFolder("plugins2"), null, stateStore)

        val host = LockscreenHost(LockStateStore(lockFile), registry, detector)
        host.setLockPlugin("broken.lock")
        host.lock()

        // Press Vol+ then Vol- at t=1000ms -> not yet elapsed.
        assertFalse(host.handleKeyEvent(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_DOWN))
        assertFalse(host.handleKeyEvent(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.ACTION_DOWN))
        assertTrue(host.isLocked)

        // Hold beyond 2500ms -> emergency bypass triggers.
        now = 3600L
        assertTrue(host.handleKeyEvent(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_DOWN))
        assertFalse(host.isLocked)
        assertNull(host.activeLockPluginId)
        assertFalse(YantraAccessibilityService.isDeviceLocked)
    }
}
