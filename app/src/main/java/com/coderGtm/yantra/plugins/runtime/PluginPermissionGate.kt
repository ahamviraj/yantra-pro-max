package com.coderGtm.yantra.plugins.runtime

import com.coderGtm.yantra.plugins.manager.PluginStateStore
import com.coderGtm.yantra.plugins.model.PluginPermission

class PluginPermissionGate(
    private val stateStore: PluginStateStore,
    private val builtInTrustedIds: Set<String> = emptySet()
) {
    fun hasPermission(pluginId: String, permission: PluginPermission): Boolean {
        if (builtInTrustedIds.contains(pluginId.lowercase())) return true
        return stateStore.hasPermission(pluginId, permission)
    }

    fun checkOrThrow(pluginId: String, permission: PluginPermission) {
        if (!hasPermission(pluginId, permission)) {
            throw SecurityException(
                "Plugin '$pluginId' lacks required permission '${permission.key}'."
            )
        }
    }
}
