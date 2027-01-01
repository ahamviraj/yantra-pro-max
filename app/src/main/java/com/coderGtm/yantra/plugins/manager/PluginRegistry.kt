package com.coderGtm.yantra.plugins.manager

import android.content.Context
import com.coderGtm.yantra.plugins.model.PluginExtensionSpec
import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginManifest
import com.coderGtm.yantra.plugins.model.PluginPackage
import com.coderGtm.yantra.plugins.model.PluginPermission
import java.io.File

class PluginRegistry(
    private val pluginsRoot: File,
    private val legacyGuiRoot: File?,
    val stateStore: PluginStateStore
) {
    constructor(context: Context, stateStore: PluginStateStore = PluginStateStore(context)) : this(
        pluginsRoot = File(context.filesDir, "yantra/plugins"),
        legacyGuiRoot = File(context.filesDir, "yantra/gui_packages"),
        stateStore = stateStore
    )

    private val plugins = linkedMapOf<String, PluginPackage>()

    init {
        pluginsRoot.mkdirs()
        reload()
    }

    @Synchronized
    fun reload() {
        plugins.clear()
        scanDirectory(pluginsRoot, legacy = false)
        legacyGuiRoot?.takeIf { it.isDirectory }?.let { scanDirectory(it, legacy = true) }
    }

    private fun scanDirectory(root: File, legacy: Boolean) {
        root.listFiles()
            ?.filter { it.isDirectory }
            ?.forEach { dir ->
                runCatching {
                    val manifest = PluginManifestParser.parseDirectory(dir)
                    val errors = PluginValidator.validateDirectory(dir, manifest)
                    if (errors.isEmpty()) {
                        if (legacy && !stateStore.isEnabled(manifest.id)) {
                            stateStore.setEnabled(manifest.id, true)
                            stateStore.setGrantedPermissions(manifest.id, manifest.permissions)
                        }
                        upsert(dir, manifest)
                    }
                }
            }
    }

    @Synchronized
    fun all(): List<PluginPackage> = plugins.values.sortedBy { it.id.lowercase() }

    @Synchronized
    fun enabledPlugins(): List<PluginPackage> = all().filter { it.enabled }

    @Synchronized
    fun get(id: String): PluginPackage? = plugins[id.lowercase()]

    @Synchronized
    fun contains(id: String): Boolean = plugins.containsKey(id.lowercase())

    @Synchronized
    fun extensionsOf(
        type: PluginExtensionType,
        onlyEnabled: Boolean = true
    ): List<Pair<PluginPackage, PluginExtensionSpec>> {
        val source = if (onlyEnabled) enabledPlugins() else all()
        return source.flatMap { pkg ->
            pkg.manifest.extensions
                .filter { it.type == type }
                .map { ext -> pkg to ext }
        }
    }

    @Synchronized
    fun findExtension(
        pluginId: String,
        extensionId: String,
        onlyEnabled: Boolean = true
    ): Pair<PluginPackage, PluginExtensionSpec>? {
        val pkg = get(pluginId) ?: return null
        if (onlyEnabled && !pkg.enabled) return null
        val ext = pkg.manifest.extensions.firstOrNull { it.id.equals(extensionId, ignoreCase = true) }
            ?: return null
        return pkg to ext
    }

    @Synchronized
    fun setEnabled(id: String, enabled: Boolean): Boolean {
        val key = id.lowercase()
        val existing = plugins[key] ?: return false
        stateStore.setEnabled(existing.id, enabled)
        plugins[key] = existing.copy(enabled = enabled)
        return true
    }

    @Synchronized
    fun grantPermissions(id: String, permissions: Set<PluginPermission>): Boolean {
        val key = id.lowercase()
        val existing = plugins[key] ?: return false
        stateStore.setGrantedPermissions(existing.id, permissions)
        plugins[key] = existing.copy(grantedPermissions = permissions)
        return true
    }

    @Synchronized
    fun upsert(rootDir: File, manifest: PluginManifest): PluginPackage {
        val key = manifest.id.lowercase()
        val pkg = PluginPackage(
            manifest = manifest,
            rootDir = rootDir,
            enabled = stateStore.isEnabled(manifest.id),
            grantedPermissions = stateStore.getGrantedPermissions(manifest.id)
        )
        plugins[key] = pkg
        return pkg
    }

    @Synchronized
    fun remove(id: String): Boolean {
        val key = id.lowercase()
        val pkg = plugins.remove(key) ?: return false
        stateStore.clearPlugin(pkg.id)
        return pkg.rootDir.deleteRecursively()
    }

    fun packageRoot(): File = pluginsRoot
}
