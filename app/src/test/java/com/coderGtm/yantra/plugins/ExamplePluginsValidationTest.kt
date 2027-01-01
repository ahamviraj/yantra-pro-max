package com.coderGtm.yantra.plugins

import com.coderGtm.yantra.plugins.manager.PluginPackageImporter
import com.coderGtm.yantra.plugins.manager.PluginRegistry
import com.coderGtm.yantra.plugins.manager.PluginStateStore
import com.coderGtm.yantra.plugins.manager.PluginValidator
import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginPermission
import com.coderGtm.yantra.plugins.model.PluginRuntimeKind
import com.coderGtm.yantra.plugins.runtime.PluginHostBridge
import com.coderGtm.yantra.plugins.runtime.PluginLuaSandbox
import com.coderGtm.yantra.plugins.runtime.PluginPermissionGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ExamplePluginsValidationTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun exampleLockscreenAndDesktopPlugins_importValidateAndExecuteLockFlow() {
        val examplesDir = resolveExamplesDir()
        val lockZip = File(examplesDir, "cyber-lockscreen.zip")
        val desktopZip = File(examplesDir, "cyber-desktop.zip")
        assertTrue("Missing ${lockZip.absolutePath}", lockZip.isFile)
        assertTrue("Missing ${desktopZip.absolutePath}", desktopZip.isFile)

        val stateStore = PluginStateStore(File(tempFolder.root, "plugin_state.json"))
        val registry = PluginRegistry(
            pluginsRoot = tempFolder.newFolder("plugins"),
            legacyGuiRoot = null,
            stateStore = stateStore
        )
        val importer = PluginPackageImporter(
            context = null,
            registry = registry,
            cacheRoot = tempFolder.newFolder("cache")
        )

        val lockImport = lockZip.inputStream().use { importer.importFromZipStream(it) }
        assertTrue(lockImport.errors.joinToString(), lockImport.success)
        val lockPlugin = lockImport.plugin
        assertNotNull(lockPlugin)
        assertTrue(
            PluginValidator.validateDirectory(lockPlugin!!.rootDir, lockPlugin.manifest).isEmpty()
        )
        val lockExt = lockPlugin.manifest.extensions.single()
        assertEquals(PluginExtensionType.LOCKSCREEN, lockExt.type)
        assertEquals(PluginRuntimeKind.COMPOSE_TEMPLATE, lockExt.runtime)

        val desktopImport = desktopZip.inputStream().use { importer.importFromZipStream(it) }
        assertTrue(desktopImport.errors.joinToString(), desktopImport.success)
        val desktopPlugin = desktopImport.plugin
        assertNotNull(desktopPlugin)
        assertTrue(
            PluginValidator.validateDirectory(desktopPlugin!!.rootDir, desktopPlugin.manifest).isEmpty()
        )
        val desktopExt = desktopPlugin.manifest.extensions.single()
        assertEquals(PluginExtensionType.DESKTOP, desktopExt.type)
        assertEquals(PluginRuntimeKind.WEBVIEW, desktopExt.runtime)

        // Verify Lua lockscreen script flow (wrong PIN -> clear -> 1234 -> unlock).
        assertTrue(
            registry.grantPermissions(
                lockPlugin.manifest.id,
                setOf(PluginPermission.LOCK_CONTROL, PluginPermission.STORAGE)
            )
        )
        val gate = PluginPermissionGate(stateStore)
        var unlocked = false
        var latestUiState: Map<String, String> = emptyMap()
        val sandbox = PluginLuaSandbox(
            pluginId = lockPlugin.manifest.id,
            permissionGate = gate,
            stateStore = stateStore,
            hostBridge = object : PluginHostBridge {
                override fun unlockScreen() {
                    unlocked = true
                }

                override fun onUiStateUpdated(pluginId: String, state: Map<String, String>) {
                    latestUiState = state
                }
            }
        )

        val script = File(lockPlugin.rootDir, lockExt.script!!).readText()

        assertTrue(sandbox.execute(script, actionEvent = "tick").success)
        assertEquals("_ _ _ _", latestUiState["pinDisplay"])
        assertFalse(unlocked)

        assertTrue(sandbox.execute(script, actionEvent = "digit_1").success)
        assertEquals("*", latestUiState["pinDisplay"])
        assertTrue(sandbox.execute(script, actionEvent = "submit").success)
        assertFalse(unlocked)
        assertEquals("Invalid PIN - try 1234", latestUiState["statusText"])

        assertTrue(sandbox.execute(script, actionEvent = "clear").success)
        assertEquals("_ _ _ _", latestUiState["pinDisplay"])

        listOf("digit_1", "digit_2", "digit_3", "digit_4").forEach { evt ->
            val res = sandbox.execute(script, actionEvent = evt)
            assertTrue(res.error ?: "", res.success)
        }
        assertEquals("* * * *", latestUiState["pinDisplay"])

        val unlockRes = sandbox.execute(script, actionEvent = "submit")
        assertTrue(unlockRes.error ?: "", unlockRes.success)
        assertTrue("Expected PIN 1234 submit to unlock screen", unlocked)
        assertEquals("Unlocked", latestUiState["statusText"])
    }

    private fun resolveExamplesDir(): File {
        var dir: File? = File(".").canonicalFile
        while (dir != null) {
            val candidate = File(dir, "examples/plugins")
            if (candidate.isDirectory) {
                return candidate
            }
            dir = dir.parentFile
        }
        error("Could not locate examples/plugins directory from ${File(".").canonicalPath}")
    }
}
