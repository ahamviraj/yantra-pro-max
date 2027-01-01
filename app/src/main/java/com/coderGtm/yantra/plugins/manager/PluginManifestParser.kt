package com.coderGtm.yantra.plugins.manager

import com.coderGtm.yantra.gui.package_manager.GuiManifestParser
import com.coderGtm.yantra.gui.package_manager.GuiPackageManifest
import com.coderGtm.yantra.plugins.model.PluginExtensionSpec
import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginManifest
import com.coderGtm.yantra.plugins.model.PluginPermission
import com.coderGtm.yantra.plugins.model.PluginRuntimeKind
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object PluginManifestParser {

    const val PLUGIN_MANIFEST_FILE = "yantra-plugin.json"
    const val LEGACY_GUI_MANIFEST_FILE = "manifest.json"

    fun parsePluginManifest(jsonText: String): PluginManifest {
        val json = JSONObject(jsonText)
        val schema = json.optInt("yantra_plugin", -1)
        require(schema == 1) { "Unsupported yantra_plugin version: $schema" }

        val id = json.getString("id").trim()
        val name = json.getString("name").trim()
        val version = json.getString("version").trim()
        val author = json.optString("author", "Unknown").trim().ifEmpty { "Unknown" }
        val description = json.optString("description", "").trim()

        val permissions = parsePermissions(json.optJSONArray("permissions"))
        val extensions = parseExtensions(json.optJSONArray("extensions"))

        return PluginManifest(
            schemaVersion = schema,
            id = id,
            name = name,
            version = version,
            author = author,
            description = description,
            permissions = permissions,
            extensions = extensions,
            isLegacyGuiPackage = false
        )
    }

    fun adaptGuiManifest(gui: GuiPackageManifest): PluginManifest {
        return PluginManifest(
            schemaVersion = 1,
            id = gui.id,
            name = gui.name,
            version = gui.version,
            author = gui.author,
            description = "Legacy Yantra Web GUI desktop package",
            permissions = setOf(
                PluginPermission.APPS_READ,
                PluginPermission.APPS_LAUNCH,
                PluginPermission.LOCK_CONTROL
            ),
            extensions = listOf(
                PluginExtensionSpec(
                    id = "desktop",
                    type = PluginExtensionType.DESKTOP,
                    title = gui.name,
                    runtime = PluginRuntimeKind.WEBVIEW,
                    entry = gui.entry,
                    script = gui.script,
                    slot = "fullscreen"
                )
            ),
            isLegacyGuiPackage = true
        )
    }

    fun parseDirectory(rootDir: File): PluginManifest {
        val pluginFile = File(rootDir, PLUGIN_MANIFEST_FILE)
        if (pluginFile.isFile) {
            return parsePluginManifest(pluginFile.readText(Charsets.UTF_8))
        }
        val legacyFile = File(rootDir, LEGACY_GUI_MANIFEST_FILE)
        if (legacyFile.isFile) {
            val guiManifest = GuiManifestParser.parse(legacyFile.readText(Charsets.UTF_8))
            return adaptGuiManifest(guiManifest)
        }
        error("Neither $PLUGIN_MANIFEST_FILE nor $LEGACY_GUI_MANIFEST_FILE was found.")
    }

    private fun parsePermissions(array: JSONArray?): Set<PluginPermission> {
        if (array == null) return emptySet()
        val result = linkedSetOf<PluginPermission>()
        for (i in 0 until array.length()) {
            val raw = array.optString(i, "").trim()
            if (raw.isEmpty()) continue
            val parsed = PluginPermission.fromKey(raw)
                ?: throw IllegalArgumentException("Unknown permission: $raw")
            result += parsed
        }
        return result
    }

    private fun parseExtensions(array: JSONArray?): List<PluginExtensionSpec> {
        require(array != null && array.length() > 0) {
            "Plugin manifest must declare at least one extension."
        }
        val list = mutableListOf<PluginExtensionSpec>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val rawType = obj.getString("type").trim()
            val type = PluginExtensionType.fromKey(rawType)
                ?: throw IllegalArgumentException("Unsupported extension type: $rawType")

            val rawRuntime = obj.getString("runtime").trim()
            val runtime = PluginRuntimeKind.fromKey(rawRuntime)
                ?: throw IllegalArgumentException("Unsupported runtime: $rawRuntime")

            val id = obj.getString("id").trim()
            val title = obj.optString("title", id).trim().ifEmpty { id }
            val entry = obj.getString("entry").trim()
            val script = obj.optString("script", "").trim().ifEmpty { null }
            val colSpan = obj.optInt("colSpan", 2)
            val rowSpan = obj.optInt("rowSpan", 1)
            val slot = obj.optString("slot", defaultSlotFor(type)).trim().ifEmpty { defaultSlotFor(type) }
            val commandName = obj.optString("commandName", "").trim().ifEmpty { null }
            val commandDesc = obj.optString("commandDescription", "").trim()
            val commandArgs = mutableListOf<String>()
            val argsArray = obj.optJSONArray("commandArgs")
            if (argsArray != null) {
                for (j in 0 until argsArray.length()) {
                    val arg = argsArray.optString(j, "").trim()
                    if (arg.isNotEmpty()) commandArgs += arg
                }
            }
            val refreshMs = obj.optLong("refreshIntervalMs", 0L).coerceAtLeast(0L)

            list += PluginExtensionSpec(
                id = id,
                type = type,
                title = title,
                runtime = runtime,
                entry = entry,
                script = script,
                defaultColSpan = colSpan,
                defaultRowSpan = rowSpan,
                slot = slot,
                commandName = commandName,
                commandDescription = commandDesc,
                commandArgs = commandArgs,
                refreshIntervalMs = refreshMs
            )
        }
        return list
    }

    private fun defaultSlotFor(type: PluginExtensionType): String {
        return when (type) {
            PluginExtensionType.WIDGET -> "home"
            PluginExtensionType.DESKTOP, PluginExtensionType.LOCKSCREEN -> "fullscreen"
            PluginExtensionType.COMMAND -> "cli"
        }
    }
}
