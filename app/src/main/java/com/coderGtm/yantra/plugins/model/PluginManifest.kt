package com.coderGtm.yantra.plugins.model

import java.io.File

enum class PluginPermission(val key: String, val label: String, val description: String) {
    APPS_READ("apps.read", "Read Installed Apps", "List installed apps and query package availability"),
    APPS_LAUNCH("apps.launch", "Launch & Manage Apps", "Launch apps, open app info, or request uninstall"),
    CLI_EXEC("cli.exec", "Execute CLI Commands", "Run Yantra terminal commands and print output"),
    NETWORK("network", "Network Access", "Make HTTP requests from plugin scripts"),
    LOCK_CONTROL("lock.control", "Control Lockscreen", "Trigger lock or unlock on the Yantra lockscreen"),
    STORAGE("storage", "Plugin Storage", "Persist plugin key-value state locally");

    companion object {
        fun fromKey(key: String): PluginPermission? {
            return entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
        }
    }
}

enum class PluginExtensionType(val key: String) {
    DESKTOP("desktop"),
    WIDGET("widget"),
    LOCKSCREEN("lockscreen"),
    COMMAND("command");

    companion object {
        fun fromKey(key: String): PluginExtensionType? {
            return entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
        }
    }
}

enum class PluginRuntimeKind(val key: String) {
    COMPOSE_TEMPLATE("compose_template"),
    WEBVIEW("webview"),
    LUA("lua");

    companion object {
        fun fromKey(key: String): PluginRuntimeKind? {
            return entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
        }
    }
}

data class PluginExtensionSpec(
    val id: String,
    val type: PluginExtensionType,
    val title: String,
    val runtime: PluginRuntimeKind,
    val entry: String,
    val script: String? = null,
    val defaultColSpan: Int = 2,
    val defaultRowSpan: Int = 1,
    val slot: String = "home",
    val commandName: String? = null,
    val commandDescription: String = "",
    val commandArgs: List<String> = emptyList(),
    val refreshIntervalMs: Long = 0L
)

data class PluginManifest(
    val schemaVersion: Int = 1,
    val id: String,
    val name: String,
    val version: String,
    val author: String = "Unknown",
    val description: String = "",
    val permissions: Set<PluginPermission> = emptySet(),
    val extensions: List<PluginExtensionSpec> = emptyList(),
    val isLegacyGuiPackage: Boolean = false
)

data class PluginPackage(
    val manifest: PluginManifest,
    val rootDir: File,
    val enabled: Boolean = false,
    val grantedPermissions: Set<PluginPermission> = emptySet()
) {
    val id: String get() = manifest.id
    val name: String get() = manifest.name
    val version: String get() = manifest.version
    val author: String get() = manifest.author
}
