package com.coderGtm.yantra.commands.plugin

import com.coderGtm.yantra.activities.MainActivity
import com.coderGtm.yantra.blueprints.BaseCommand
import com.coderGtm.yantra.core.runtime.LauncherRuntime
import com.coderGtm.yantra.gui.desktop.controller.HomeLayoutController
import com.coderGtm.yantra.gui.desktop.repository.HomeRepository
import com.coderGtm.yantra.models.CommandMetadata
import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginPermission
import com.coderGtm.yantra.terminal.Terminal

class Command(terminal: Terminal) : BaseCommand(terminal) {

    override val metadata = CommandMetadata(
        name = "plugin",
        helpTitle = "plugin",
        description = "Manage Yantra plugins (widgets, lockscreens, desktops, commands)."
    )

    override fun execute(command: String) {
        val args = command.trim().split("\\s+".toRegex()).filter { it.isNotBlank() }
        if (args.size <= 1) {
            listPlugins()
            return
        }

        when (args[1].lowercase()) {
            "list" -> listPlugins()
            "import" -> {
                val asZip = args.getOrNull(2).equals("-zip", ignoreCase = true)
                importPlugin(asZip)
            }
            "enable" -> args.getOrNull(2)?.let { togglePlugin(it, true) } ?: usage()
            "disable" -> args.getOrNull(2)?.let { togglePlugin(it, false) } ?: usage()
            "info" -> args.getOrNull(2)?.let { showInfo(it) } ?: usage()
            "permissions" -> args.getOrNull(2)?.let { showPermissions(it) } ?: usage()
            "grant" -> {
                val id = args.getOrNull(2)
                val perm = args.getOrNull(3)
                if (id == null || perm == null) usage() else grantPermission(id, perm)
            }
            "remove" -> args.getOrNull(2)?.let { removePlugin(it) } ?: usage()
            "lock" -> handleLockSubcommand(args.drop(2))
            "widget" -> handleWidgetSubcommand(args.drop(2))
            "ui" -> openManagerUi()
            else -> usage()
        }
    }

    private fun listPlugins() {
        val activity = terminal.activity as? MainActivity
        val registry = activity?.uiRefs?.pluginRegistry
        if (registry == null) {
            output("✗ Plugin registry is unavailable.", terminal.theme.errorTextColor)
            return
        }

        val all = registry.all()
        val activeLock = activity.uiRefs.lockscreenHost?.activeLockPluginId
        val sb = StringBuilder("YANTRA PLUGIN MANAGER\n\n")
        if (all.isEmpty()) {
            sb.append("No plugins installed.\n")
        } else {
            all.forEach { pkg ->
                val stateTag = if (pkg.enabled) "✓" else "•"
                val lockTag = if (activeLock.equals(pkg.id, true)) " [LOCK]" else ""
                val exts = pkg.manifest.extensions.joinToString(",") { it.type.key }
                sb.append("$stateTag ${pkg.id} (${pkg.version}) [$exts]$lockTag\n")
            }
        }
        sb.append("\nUsage:\nplugin list | import [-zip] | enable <id> | disable <id>\n")
        sb.append("plugin info <id> | permissions <id> | grant <id> <perm|all>\n")
        sb.append("plugin widget add <pluginId>:<extId> | plugin lock set <id|off> | plugin ui")
        output(sb.toString())
    }

    private fun importPlugin(asZip: Boolean) {
        val activity = terminal.activity as? MainActivity ?: return
        output(if (asZip) "Select a .zip or .ypkg plugin archive..." else "Select a plugin folder...")
        val callback: (Boolean, String) -> Unit = { ok, msg ->
            val color = if (ok) terminal.theme.successTextColor else terminal.theme.errorTextColor
            output(msg, color)
        }
        if (asZip) activity.importPluginZip(callback) else activity.importPluginFolder(callback)
    }

    private fun togglePlugin(id: String, enable: Boolean) {
        val activity = terminal.activity as? MainActivity ?: return
        val registry = activity.uiRefs.pluginRegistry ?: return
        val pkg = registry.get(id)
        if (pkg == null) {
            output("✗ Plugin not found: $id", terminal.theme.errorTextColor)
            return
        }
        if (enable && pkg.manifest.permissions.isNotEmpty() &&
            !pkg.grantedPermissions.containsAll(pkg.manifest.permissions)
        ) {
            output(
                "Note: '${pkg.id}' requests permissions (${pkg.manifest.permissions.joinToString { it.key }}). Run 'plugin grant ${pkg.id} all' to allow them.",
                terminal.theme.warningTextColor
            )
        }
        registry.setEnabled(pkg.id, enable)
        if (enable) activity.registerPluginDesktopShells(pkg) else activity.unregisterPluginDesktopShells(pkg.id)
        output("✓ Plugin '${pkg.id}' ${if (enable) "enabled" else "disabled"}.", terminal.theme.successTextColor)
    }

    private fun grantPermission(id: String, permArg: String) {
        val activity = terminal.activity as? MainActivity ?: return
        val registry = activity.uiRefs.pluginRegistry ?: return
        val pkg = registry.get(id)
        if (pkg == null) {
            output("✗ Plugin not found: $id", terminal.theme.errorTextColor)
            return
        }
        val next = if (permArg.equals("all", true)) {
            pkg.manifest.permissions
        } else {
            val parsed = PluginPermission.fromKey(permArg)
            if (parsed == null) {
                output("✗ Unknown permission: $permArg", terminal.theme.errorTextColor)
                return
            }
            pkg.grantedPermissions + parsed
        }
        registry.grantPermissions(pkg.id, next)
        output("✓ Granted permissions for '${pkg.id}': ${next.joinToString { it.key }}", terminal.theme.successTextColor)
    }

    private fun showPermissions(id: String) {
        val registry = (terminal.activity as? MainActivity)?.uiRefs?.pluginRegistry ?: return
        val pkg = registry.get(id) ?: run {
            output("✗ Plugin not found: $id", terminal.theme.errorTextColor)
            return
        }
        val requested = pkg.manifest.permissions.joinToString { it.key }.ifEmpty { "none" }
        val granted = pkg.grantedPermissions.joinToString { it.key }.ifEmpty { "none" }
        output("Permissions for ${pkg.id}\nRequested: $requested\nGranted  : $granted")
    }

    private fun showInfo(id: String) {
        val registry = (terminal.activity as? MainActivity)?.uiRefs?.pluginRegistry ?: return
        val pkg = registry.get(id) ?: run {
            output("✗ Plugin not found: $id", terminal.theme.errorTextColor)
            return
        }
        val sb = StringBuilder()
        sb.append("Plugin: ${pkg.name} (${pkg.id})\n")
        sb.append("Version: ${pkg.version} | Author: ${pkg.author}\n")
        sb.append("Enabled: ${pkg.enabled}\n")
        sb.append("Extensions:\n")
        pkg.manifest.extensions.forEach { ext ->
            sb.append("• ${ext.id} [${ext.type.key}/${ext.runtime.key}] slot=${ext.slot}\n")
        }
        output(sb.toString())
    }

    private fun removePlugin(id: String) {
        val activity = terminal.activity as? MainActivity ?: return
        val registry = activity.uiRefs.pluginRegistry ?: return
        if (activity.uiRefs.lockscreenHost?.activeLockPluginId.equals(id, true)) {
            activity.uiRefs.lockscreenHost?.setLockPlugin(null)
        }
        activity.unregisterPluginDesktopShells(id)
        if (registry.remove(id)) {
            output("✓ Removed plugin: $id", terminal.theme.successTextColor)
        } else {
            output("✗ Plugin not found: $id", terminal.theme.errorTextColor)
        }
    }

    private fun handleLockSubcommand(rest: List<String>) {
        val lockHost = (terminal.activity as? MainActivity)?.uiRefs?.lockscreenHost ?: return
        val registry = (terminal.activity as? MainActivity)?.uiRefs?.pluginRegistry ?: return
        if (rest.firstOrNull()?.equals("set", true) == true) {
            val target = rest.getOrNull(1)
            if (target == null) {
                usage()
                return
            }
            if (target.equals("off", true)) {
                lockHost.setLockPlugin(null)
                output("✓ Cleared active lockscreen plugin.", terminal.theme.successTextColor)
                return
            }
            val pkg = registry.get(target)
            if (pkg == null || pkg.manifest.extensions.none { it.type == PluginExtensionType.LOCKSCREEN }) {
                output("✗ No lockscreen extension found in '$target'.", terminal.theme.errorTextColor)
                return
            }
            registry.setEnabled(pkg.id, true)
            lockHost.setLockPlugin(pkg.id)
            output("✓ Active lockscreen plugin set to '${pkg.id}'.", terminal.theme.successTextColor)
        } else {
            usage()
        }
    }

    private fun handleWidgetSubcommand(rest: List<String>) {
        val activity = terminal.activity as? MainActivity ?: return
        val registry = activity.uiRefs.pluginRegistry ?: return
        val guiState = activity.uiRefs.nativeGuiState ?: return
        if (rest.firstOrNull()?.equals("add", true) != true) {
            usage()
            return
        }
        val spec = rest.getOrNull(1) ?: return usage()
        val parts = spec.split(":", limit = 2)
        if (parts.size != 2) {
            output("✗ Expected format <pluginId>:<extensionId>", terminal.theme.errorTextColor)
            return
        }
        val pair = registry.findExtension(parts[0], parts[1], onlyEnabled = false)
        if (pair == null || pair.second.type != PluginExtensionType.WIDGET) {
            output("✗ Widget not found: $spec", terminal.theme.errorTextColor)
            return
        }
        registry.setEnabled(pair.first.id, true)
        val controller = HomeLayoutController(HomeRepository(activity), guiState)
        val added = controller.addWidgetToHome(
            pluginId = pair.first.id,
            extensionId = pair.second.id,
            pageIndex = guiState.currentPage,
            colSpan = pair.second.defaultColSpan,
            rowSpan = pair.second.defaultRowSpan,
            maxColumns = guiState.gridColumns,
            maxRows = guiState.gridRows
        )
        if (added) {
            output("✓ Added widget '${pair.first.id}:${pair.second.id}' to Home.", terminal.theme.successTextColor)
        } else {
            output("✗ Not enough space on current Home page.", terminal.theme.errorTextColor)
        }
    }

    private fun openManagerUi() {
        val activity = terminal.activity as? MainActivity ?: return
        activity.uiRefs.nativeGuiState?.isPluginManagerOpen = true
        LauncherRuntime.switchShell("gui")
    }

    private fun usage() {
        output(
            "Usage:\nplugin list\nplugin import [-zip]\nplugin enable <id>\nplugin disable <id>\nplugin grant <id> <perm|all>\nplugin widget add <pluginId>:<extId>\nplugin lock set <id|off>\nplugin ui",
            terminal.theme.errorTextColor
        )
    }
}
