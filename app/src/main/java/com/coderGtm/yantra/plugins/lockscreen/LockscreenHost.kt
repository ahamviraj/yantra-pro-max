package com.coderGtm.yantra.plugins.lockscreen

import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.coderGtm.yantra.plugins.manager.PluginRegistry
import com.coderGtm.yantra.plugins.model.PluginExtensionSpec
import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginPackage
import com.coderGtm.yantra.services.YantraAccessibilityService

class VolumeBypassDetector(
    private val holdThresholdMs: Long = 2500L,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private var volUpPressed = false
    private var volDownPressed = false
    private var chordStartMs: Long? = null

    fun onKeyEvent(keyCode: Int, action: Int): Boolean {
        val isDown = action == KeyEvent.ACTION_DOWN
        val isUp = action == KeyEvent.ACTION_UP
        if (!isDown && !isUp) return false

        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> volUpPressed = isDown
            KeyEvent.KEYCODE_VOLUME_DOWN -> volDownPressed = isDown
            else -> return false
        }

        if (volUpPressed && volDownPressed) {
            val now = nowProvider()
            val start = chordStartMs
            if (start == null) {
                chordStartMs = now
                return false
            }
            if (now - start >= holdThresholdMs) {
                reset()
                return true
            }
        } else {
            chordStartMs = null
        }
        return false
    }

    fun reset() {
        volUpPressed = false
        volDownPressed = false
        chordStartMs = null
    }
}

class LockscreenHost(
    private val stateStore: LockStateStore,
    private val registry: PluginRegistry,
    private val bypassDetector: VolumeBypassDetector = VolumeBypassDetector()
) {
    var isLocked by mutableStateOf(stateStore.get().isLocked)
        private set

    var activeLockPluginId by mutableStateOf(stateStore.get().activeLockPluginId)
        private set

    var systemScreenOffOnLock by mutableStateOf(stateStore.get().systemScreenOffOnLock)
        private set

    var blockSystemUiWhenLocked by mutableStateOf(stateStore.get().blockSystemUiWhenLocked)
        private set

    init {
        syncAccessibilityFlag()
    }

    fun activeLockExtension(): Pair<PluginPackage, PluginExtensionSpec>? {
        val id = activeLockPluginId ?: return null
        val pkg = registry.get(id) ?: return null
        if (!pkg.enabled) return null
        val ext = pkg.manifest.extensions.firstOrNull { it.type == PluginExtensionType.LOCKSCREEN }
            ?: return null
        return pkg to ext
    }

    fun hasCustomLockscreen(): Boolean = activeLockPluginId != null

    fun lock() {
        val next = stateStore.update { it.copy(isLocked = true) }
        isLocked = next.isLocked
        syncAccessibilityFlag()
    }

    fun unlock() {
        val next = stateStore.update { it.copy(isLocked = false) }
        isLocked = next.isLocked
        bypassDetector.reset()
        syncAccessibilityFlag()
    }

    fun emergencyBypass() {
        val next = stateStore.update {
            it.copy(isLocked = false, activeLockPluginId = null)
        }
        isLocked = next.isLocked
        activeLockPluginId = null
        bypassDetector.reset()
        syncAccessibilityFlag()
    }

    fun setLockPlugin(pluginId: String?) {
        val normalized = pluginId?.trim()?.ifEmpty { null }
        registry.stateStore.setActiveLockscreenPluginId(normalized)
        val next = stateStore.update { it.copy(activeLockPluginId = normalized) }
        activeLockPluginId = next.activeLockPluginId
    }

    fun updateSystemScreenOffOnLock(enabled: Boolean) {
        val next = stateStore.update { it.copy(systemScreenOffOnLock = enabled) }
        systemScreenOffOnLock = next.systemScreenOffOnLock
    }

    fun updateBlockSystemUiWhenLocked(enabled: Boolean) {
        val next = stateStore.update { it.copy(blockSystemUiWhenLocked = enabled) }
        blockSystemUiWhenLocked = next.blockSystemUiWhenLocked
        syncAccessibilityFlag()
    }

    fun onDeviceScreenEvent() {
        if (hasCustomLockscreen()) {
            lock()
        }
    }

    fun handleKeyEvent(keyCode: Int, action: Int): Boolean {
        if (!isLocked) return false
        if (bypassDetector.onKeyEvent(keyCode, action)) {
            emergencyBypass()
            return true
        }
        return keyCode == KeyEvent.KEYCODE_BACK ||
            keyCode == KeyEvent.KEYCODE_HOME ||
            keyCode == KeyEvent.KEYCODE_APP_SWITCH
    }

    private fun syncAccessibilityFlag() {
        YantraAccessibilityService.isDeviceLocked = isLocked && blockSystemUiWhenLocked
    }
}
