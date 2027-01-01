package com.coderGtm.yantra.plugins.commands

import com.coderGtm.yantra.plugins.manager.PluginRegistry
import com.coderGtm.yantra.plugins.manager.PluginValidator
import com.coderGtm.yantra.plugins.model.PluginExtensionSpec
import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginPackage
import com.coderGtm.yantra.plugins.runtime.PluginHostBridge
import com.coderGtm.yantra.plugins.runtime.PluginLuaSandbox
import com.coderGtm.yantra.plugins.runtime.PluginPermissionGate
import com.coderGtm.yantra.suggestions.CommandCompletionSpec
import com.coderGtm.yantra.suggestions.CompletionRule

data class PluginCommandEntry(
    val commandName: String,
    val title: String,
    val description: String,
    val plugin: PluginPackage,
    val extension: PluginExtensionSpec
)

class PluginCommandHost(
    private val registry: PluginRegistry,
    private val permissionGate: PluginPermissionGate
) {
    fun listCommands(): List<PluginCommandEntry> {
        return registry.extensionsOf(PluginExtensionType.COMMAND, onlyEnabled = true)
            .mapNotNull { (pkg, ext) ->
                val name = ext.commandName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                PluginCommandEntry(
                    commandName = name,
                    title = ext.title,
                    description = ext.commandDescription.ifBlank { ext.title },
                    plugin = pkg,
                    extension = ext
                )
            }
    }

    fun commandNames(): Set<String> = listCommands().map { it.commandName }.toSet()

    fun getCommand(name: String): PluginCommandEntry? {
        val norm = name.trim().lowercase()
        return listCommands().firstOrNull { it.commandName == norm }
    }

    fun hasCommand(name: String): Boolean = getCommand(name) != null

    fun execute(
        commandName: String,
        rawInput: String,
        hostBridge: PluginHostBridge
    ): Boolean {
        val entry = getCommand(commandName) ?: return false
        val scriptFile = PluginValidator.safeResolve(entry.plugin.rootDir, entry.extension.entry)
            ?: run {
                hostBridge.printOutput(
                    "Plugin command '${entry.commandName}' has an invalid script path.",
                    isError = true
                )
                return true
            }
        if (!scriptFile.isFile) {
            hostBridge.printOutput(
                "Plugin command '${entry.commandName}' script not found.",
                isError = true
            )
            return true
        }

        val tokens = rawInput.trim().split("\\s+".toRegex()).filter { it.isNotBlank() }
        val args = if (tokens.size > 1) tokens.drop(1) else emptyList()
        val sandbox = PluginLuaSandbox(
            pluginId = entry.plugin.id,
            permissionGate = permissionGate,
            stateStore = registry.stateStore,
            hostBridge = hostBridge
        )
        sandbox.execute(scriptFile.readText(Charsets.UTF_8), args = args)
        return true
    }

    fun buildCompletionSpecs(): Map<String, CommandCompletionSpec> {
        val result = linkedMapOf<String, CommandCompletionSpec>()
        listCommands().forEach { entry ->
            val rules = if (entry.extension.commandArgs.isNotEmpty()) {
                listOf(CompletionRule.Choice { entry.extension.commandArgs })
            } else {
                emptyList()
            }
            result[entry.commandName] = CommandCompletionSpec(
                rules = rules,
                autoExecuteAllowed = false
            )
        }
        return result
    }
}
