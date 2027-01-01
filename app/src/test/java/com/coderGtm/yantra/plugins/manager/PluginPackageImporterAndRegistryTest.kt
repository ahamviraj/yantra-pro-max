package com.coderGtm.yantra.plugins.manager

import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PluginPackageImporterAndRegistryTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun importFromZipStream_unwrapsSingleNestedFolderAndPersistsRegistryState() {
        val pluginsDir = tempFolder.newFolder("plugins")
        val cacheDir = tempFolder.newFolder("cache")
        val stateFile = File(tempFolder.root, "plugin_state.json")

        val stateStore = PluginStateStore(stateFile)
        val registry = PluginRegistry(pluginsDir, legacyGuiRoot = null, stateStore = stateStore)
        val importer = PluginPackageImporter(context = null, registry = registry, cacheRoot = cacheDir)

        val zipBytes = createZipBytes(
            mapOf(
                "clock-plugin/yantra-plugin.json" to """
                    {
                      "yantra_plugin": 1,
                      "id": "clock.widget",
                      "name": "Clock Widget",
                      "version": "1.0.0",
                      "permissions": ["storage"],
                      "extensions": [
                        {
                          "id": "clock",
                          "type": "widget",
                          "title": "Clock",
                          "runtime": "compose_template",
                          "entry": "clock.json"
                        }
                      ]
                    }
                """.trimIndent(),
                "clock-plugin/clock.json" to """{"type":"text","text":"{{time}}"}"""
            )
        )

        val result = importer.importFromZipStream(ByteArrayInputStream(zipBytes))
        assertTrue(result.errors.joinToString(), result.success)
        assertNotNull(result.plugin)

        assertTrue(registry.setEnabled("clock.widget", true))
        assertTrue(registry.grantPermissions("clock.widget", setOf(PluginPermission.STORAGE)))

        val reloadedState = PluginStateStore(stateFile)
        val reloadedRegistry = PluginRegistry(pluginsDir, legacyGuiRoot = null, stateStore = reloadedState)
        val loaded = reloadedRegistry.get("clock.widget")
        assertNotNull(loaded)
        assertTrue(loaded!!.enabled)
        assertEquals(setOf(PluginPermission.STORAGE), loaded.grantedPermissions)
        assertEquals(1, reloadedRegistry.extensionsOf(PluginExtensionType.WIDGET).size)

        assertTrue(reloadedRegistry.remove("clock.widget"))
        assertFalse(reloadedRegistry.contains("clock.widget"))
    }

    @Test
    fun importFromZipStream_rejectsZipSlipEntries() {
        val pluginsDir = tempFolder.newFolder("plugins2")
        val cacheDir = tempFolder.newFolder("cache2")
        val stateStore = PluginStateStore(File(tempFolder.root, "state2.json"))
        val registry = PluginRegistry(pluginsDir, legacyGuiRoot = null, stateStore = stateStore)
        val importer = PluginPackageImporter(context = null, registry = registry, cacheRoot = cacheDir)

        val zipBytes = createZipBytes(mapOf("../escape.txt" to "evil"))
        val result = importer.importFromZipStream(ByteArrayInputStream(zipBytes))
        assertFalse(result.success)
        assertTrue(result.errors.any { it.contains("Unsafe zip entry") })
    }

    private fun createZipBytes(entries: Map<String, String>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return bos.toByteArray()
    }
}
