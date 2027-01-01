package com.coderGtm.yantra.plugins.manager

import com.coderGtm.yantra.plugins.model.PluginExtensionSpec
import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginManifest
import com.coderGtm.yantra.plugins.model.PluginRuntimeKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PluginValidatorTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun safeZipEntryFile_rejectsZipSlipTraversal() {
        val root = tempFolder.newFolder("dest")
        assertNull(PluginValidator.safeZipEntryFile(root, "../evil.txt"))
        assertNull(PluginValidator.safeZipEntryFile(root, "sub/../../evil.txt"))
        val safe = PluginValidator.safeZipEntryFile(root, "widgets/clock.json")
        assertTrue(safe != null && safe.canonicalPath.startsWith(root.canonicalPath))
    }

    @Test
    fun validateDirectory_rejectsInvalidJsonTemplateAndBadWidgetSpan() {
        val dir = tempFolder.newFolder("plugin")
        File(dir, "w.json").writeText("{not valid json")
        val manifest = PluginManifest(
            id = "test.plugin",
            name = "Test",
            version = "1.0",
            extensions = listOf(
                PluginExtensionSpec(
                    id = "w1",
                    type = PluginExtensionType.WIDGET,
                    title = "W1",
                    runtime = PluginRuntimeKind.COMPOSE_TEMPLATE,
                    entry = "w.json",
                    defaultColSpan = 9,
                    defaultRowSpan = 1
                )
            )
        )

        val errors = PluginValidator.validateDirectory(dir, manifest)
        assertTrue(errors.any { it.contains("Invalid widget span") })
        assertTrue(errors.any { it.contains("Invalid JSON template") })
    }

    @Test
    fun validateDirectory_acceptsValidWidgetAndCommandExtensions() {
        val dir = tempFolder.newFolder("valid")
        File(dir, "w.json").writeText("""{"type":"column","children":[{"type":"text","text":"Hi"}]}""")
        File(dir, "cmd.lua").writeText("""print("hello")""")
        val manifest = PluginManifest(
            id = "valid.plugin",
            name = "Valid",
            version = "1.0",
            extensions = listOf(
                PluginExtensionSpec(
                    id = "w1",
                    type = PluginExtensionType.WIDGET,
                    title = "W1",
                    runtime = PluginRuntimeKind.COMPOSE_TEMPLATE,
                    entry = "w.json",
                    defaultColSpan = 2,
                    defaultRowSpan = 1
                ),
                PluginExtensionSpec(
                    id = "c1",
                    type = PluginExtensionType.COMMAND,
                    title = "C1",
                    runtime = PluginRuntimeKind.LUA,
                    entry = "cmd.lua",
                    slot = "cli",
                    commandName = "mycmd"
                )
            )
        )

        val errors = PluginValidator.validateDirectory(dir, manifest)
        assertFalse(errors.joinToString(), errors.isNotEmpty())
    }
}
