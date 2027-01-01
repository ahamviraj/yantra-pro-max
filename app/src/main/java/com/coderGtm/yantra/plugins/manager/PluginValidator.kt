package com.coderGtm.yantra.plugins.manager

import com.coderGtm.yantra.gui.package_manager.GuiManifestParser
import com.coderGtm.yantra.gui.package_manager.GuiValidator
import com.coderGtm.yantra.plugins.model.PluginExtensionSpec
import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginManifest
import com.coderGtm.yantra.plugins.model.PluginRuntimeKind
import org.json.JSONObject
import java.io.File

object PluginValidator {

    private val safeId = Regex("^[A-Za-z0-9._-]+$")
    private val safeCommandName = Regex("^[a-z][a-z0-9_-]*$")
    private val validSlots = setOf("home", "dock", "cli_header", "cli_footer", "fullscreen", "cli")

    fun validateDirectory(rootDir: File, manifest: PluginManifest): List<String> {
        if (manifest.isLegacyGuiPackage) {
            val legacyFile = File(rootDir, PluginManifestParser.LEGACY_GUI_MANIFEST_FILE)
            if (!legacyFile.isFile) return listOf("Missing ${PluginManifestParser.LEGACY_GUI_MANIFEST_FILE}")
            val guiManifest = GuiManifestParser.parse(legacyFile.readText(Charsets.UTF_8))
            return GuiValidator.validate(rootDir, guiManifest)
        }

        val errors = mutableListOf<String>()

        if (!safeId.matches(manifest.id)) {
            errors += "Invalid plugin id: ${manifest.id}"
        }
        if (manifest.name.isBlank()) errors += "Manifest field 'name' is empty."
        if (manifest.version.isBlank()) errors += "Manifest field 'version' is empty."
        if (manifest.extensions.isEmpty()) errors += "Plugin must declare at least one extension."

        val seenExtIds = hashSetOf<String>()
        manifest.extensions.forEach { ext ->
            if (!safeId.matches(ext.id)) {
                errors += "Invalid extension id: ${ext.id}"
            } else if (!seenExtIds.add(ext.id.lowercase())) {
                errors += "Duplicate extension id: ${ext.id}"
            }
            validateExtension(rootDir, ext, errors)
        }

        return errors
    }

    private fun validateExtension(
        rootDir: File,
        ext: PluginExtensionSpec,
        errors: MutableList<String>
    ) {
        if (!isValidRelativePath(ext.entry)) {
            errors += "Invalid entry path for extension '${ext.id}': ${ext.entry}"
            return
        }

        val entryFile = safeResolve(rootDir, ext.entry)
        if (entryFile == null || !entryFile.isFile) {
            errors += "Entry file not found for extension '${ext.id}': ${ext.entry}"
            return
        }

        val entryText = entryFile.readText(Charsets.UTF_8)
        if (entryText.isBlank()) {
            errors += "Entry file is empty for extension '${ext.id}': ${ext.entry}"
        }

        ext.script?.let { scriptPath ->
            if (!isValidRelativePath(scriptPath)) {
                errors += "Invalid script path for extension '${ext.id}': $scriptPath"
            } else {
                val scriptFile = safeResolve(rootDir, scriptPath)
                if (scriptFile == null || !scriptFile.isFile) {
                    errors += "Script file not found for extension '${ext.id}': $scriptPath"
                }
            }
        }

        if (ext.slot !in validSlots) {
            errors += "Unsupported slot '${ext.slot}' for extension '${ext.id}'."
        }

        if (ext.type == PluginExtensionType.WIDGET) {
            if (ext.defaultColSpan !in 1..6 || ext.defaultRowSpan !in 1..7) {
                errors += "Invalid widget span ${ext.defaultColSpan}x${ext.defaultRowSpan} for '${ext.id}'."
            }
        }

        if (ext.type == PluginExtensionType.COMMAND) {
            if (ext.runtime != PluginRuntimeKind.LUA) {
                errors += "Command extension '${ext.id}' must use 'lua' runtime."
            }
            val cmdName = ext.commandName
            if (cmdName.isNullOrBlank() || !safeCommandName.matches(cmdName)) {
                errors += "Invalid commandName '$cmdName' for extension '${ext.id}'."
            }
        }

        if (ext.runtime == PluginRuntimeKind.COMPOSE_TEMPLATE && entryText.isNotBlank()) {
            runCatching { JSONObject(entryText) }.onFailure {
                errors += "Invalid JSON template in '${ext.entry}' for extension '${ext.id}': ${it.message}"
            }
        }

        if (ext.runtime == PluginRuntimeKind.WEBVIEW) {
            if (!entryText.contains("<html", ignoreCase = true) ||
                !entryText.contains("</html>", ignoreCase = true)
            ) {
                errors += "WebView entry '${ext.entry}' is missing <html> structure."
            }
        }
    }

    fun isValidRelativePath(path: String): Boolean {
        val normalized = path.replace('\\', '/').trim()
        if (normalized.isBlank() || normalized.startsWith("/")) return false
        val segments = normalized.split('/')
        return segments.none { it == ".." || it == "." || it.isEmpty() }
    }

    fun safeResolve(root: File, relativePath: String): File? {
        if (!isValidRelativePath(relativePath)) return null
        val candidate = File(root, relativePath.replace('\\', '/'))
        val rootCanonical = root.canonicalFile
        val candidateCanonical = candidate.canonicalFile
        return if (candidateCanonical.path == rootCanonical.path ||
            candidateCanonical.path.startsWith(rootCanonical.path + File.separator)
        ) {
            candidateCanonical
        } else {
            null
        }
    }

    fun safeZipEntryFile(targetDir: File, entryName: String): File? {
        val normalized = entryName.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty()) return null
        val segments = normalized.split('/')
        if (segments.any { it == ".." || it == "." || it.isEmpty() }) return null
        val target = File(targetDir, normalized)
        val rootCanonical = targetDir.canonicalFile
        val targetCanonical = target.canonicalFile
        return if (targetCanonical.path.startsWith(rootCanonical.path + File.separator)) {
            targetCanonical
        } else {
            null
        }
    }
}
