package com.coderGtm.yantra.plugins.manager

import com.coderGtm.yantra.gui.package_manager.GuiPackageManifest
import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginPermission
import com.coderGtm.yantra.plugins.model.PluginRuntimeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginManifestParserTest {

    @Test
    fun parsePluginManifest_parsesMultiExtensionManifestAndPermissions() {
        val json = """
            {
              "yantra_plugin": 1,
              "id": "com.example.pack",
              "name": "Example Pack",
              "version": "1.2.0",
              "author": "Tester",
              "description": "Widgets and lock",
              "permissions": ["apps.read", "lock.control", "storage"],
              "extensions": [
                {
                  "id": "clock_widget",
                  "type": "widget",
                  "title": "Clock",
                  "runtime": "compose_template",
                  "entry": "widgets/clock.json",
                  "script": "widgets/clock.lua",
                  "colSpan": 3,
                  "rowSpan": 1,
                  "slot": "home",
                  "refreshIntervalMs": 1000
                },
                {
                  "id": "pin_lock",
                  "type": "lockscreen",
                  "title": "PIN Lock",
                  "runtime": "compose_template",
                  "entry": "lock/pin.json",
                  "script": "lock/pin.lua"
                },
                {
                  "id": "hello_cmd",
                  "type": "command",
                  "title": "Hello",
                  "runtime": "lua",
                  "entry": "commands/hello.lua",
                  "commandName": "hello",
                  "commandDescription": "Says hi",
                  "commandArgs": ["--loud", "--name"]
                }
              ]
            }
        """.trimIndent()

        val manifest = PluginManifestParser.parsePluginManifest(json)

        assertEquals("com.example.pack", manifest.id)
        assertEquals("Example Pack", manifest.name)
        assertFalse(manifest.isLegacyGuiPackage)
        assertEquals(
            setOf(PluginPermission.APPS_READ, PluginPermission.LOCK_CONTROL, PluginPermission.STORAGE),
            manifest.permissions
        )
        assertEquals(3, manifest.extensions.size)

        val widget = manifest.extensions[0]
        assertEquals(PluginExtensionType.WIDGET, widget.type)
        assertEquals(PluginRuntimeKind.COMPOSE_TEMPLATE, widget.runtime)
        assertEquals(3, widget.defaultColSpan)
        assertEquals(1, widget.defaultRowSpan)
        assertEquals(1000L, widget.refreshIntervalMs)

        val cmd = manifest.extensions[2]
        assertEquals(PluginExtensionType.COMMAND, cmd.type)
        assertEquals("hello", cmd.commandName)
        assertEquals(listOf("--loud", "--name"), cmd.commandArgs)
    }

    @Test
    fun adaptGuiManifest_adaptsLegacyWebGuiAsDesktopPlugin() {
        val gui = GuiPackageManifest(
            id = "retro-gui",
            name = "Retro GUI",
            version = "1.0",
            author = "Coder",
            api = "1",
            entry = "index.html",
            stylesheet = "style.css",
            script = "app.js",
            wallpaper = "system"
        )

        val adapted = PluginManifestParser.adaptGuiManifest(gui)

        assertTrue(adapted.isLegacyGuiPackage)
        assertEquals("retro-gui", adapted.id)
        assertEquals(1, adapted.extensions.size)
        assertEquals(PluginExtensionType.DESKTOP, adapted.extensions[0].type)
        assertEquals(PluginRuntimeKind.WEBVIEW, adapted.extensions[0].runtime)
        assertEquals("index.html", adapted.extensions[0].entry)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parsePluginManifest_rejectsUnknownPermission() {
        val json = """
            {
              "yantra_plugin": 1,
              "id": "bad.perm",
              "name": "Bad",
              "version": "1.0",
              "permissions": ["root.everything"],
              "extensions": [
                { "id": "w", "type": "widget", "runtime": "compose_template", "entry": "w.json" }
              ]
            }
        """.trimIndent()
        PluginManifestParser.parsePluginManifest(json)
    }
}
