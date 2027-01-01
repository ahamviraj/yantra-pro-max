package com.coderGtm.yantra.plugins.manager

import android.content.Context
import com.coderGtm.yantra.plugins.model.PluginPermission
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class PluginStateStore(private val stateFile: File) {

    constructor(context: Context) : this(File(context.filesDir, "yantra/plugin_state.json"))

    private val lock = Any()

    private val enabledPlugins = linkedSetOf<String>()
    private val grantedPermissions = linkedMapOf<String, MutableSet<String>>()
    private val pluginData = linkedMapOf<String, JSONObject>()
    private var activeLockscreenId: String? = null
    private var activeDesktopId: String? = null

    init {
        load()
    }

    fun isEnabled(pluginId: String): Boolean = synchronized(lock) {
        enabledPlugins.contains(pluginId.lowercase())
    }

    fun setEnabled(pluginId: String, enabled: Boolean) = synchronized(lock) {
        val key = pluginId.lowercase()
        if (enabled) enabledPlugins.add(key) else enabledPlugins.remove(key)
        save()
    }

    fun getGrantedPermissions(pluginId: String): Set<PluginPermission> = synchronized(lock) {
        grantedPermissions[pluginId.lowercase()]
            ?.mapNotNull { PluginPermission.fromKey(it) }
            ?.toSet()
            ?: emptySet()
    }

    fun setGrantedPermissions(pluginId: String, permissions: Set<PluginPermission>) = synchronized(lock) {
        grantedPermissions[pluginId.lowercase()] = permissions.map { it.key }.toMutableSet()
        save()
    }

    fun hasPermission(pluginId: String, permission: PluginPermission): Boolean = synchronized(lock) {
        grantedPermissions[pluginId.lowercase()]?.contains(permission.key) == true
    }

    fun getActiveLockscreenPluginId(): String? = synchronized(lock) { activeLockscreenId }

    fun setActiveLockscreenPluginId(pluginId: String?) = synchronized(lock) {
        activeLockscreenId = pluginId?.lowercase()
        save()
    }

    fun getActiveDesktopPluginId(): String? = synchronized(lock) { activeDesktopId }

    fun setActiveDesktopPluginId(pluginId: String?) = synchronized(lock) {
        activeDesktopId = pluginId?.lowercase()
        save()
    }

    fun getPluginValue(pluginId: String, key: String): String? = synchronized(lock) {
        val obj = pluginData[pluginId.lowercase()] ?: return@synchronized null
        if (obj.has(key) && !obj.isNull(key)) obj.optString(key, "") else null
    }

    fun setPluginValue(pluginId: String, key: String, value: String?) = synchronized(lock) {
        val norm = pluginId.lowercase()
        val obj = pluginData.getOrPut(norm) { JSONObject() }
        if (value == null) obj.remove(key) else obj.put(key, value)
        save()
    }

    fun getPluginStateSnapshot(pluginId: String): Map<String, String> = synchronized(lock) {
        val obj = pluginData[pluginId.lowercase()] ?: return@synchronized emptyMap()
        val map = linkedMapOf<String, String>()
        obj.keys().forEach { k ->
            if (!obj.isNull(k)) {
                map[k] = obj.optString(k, "")
            }
        }
        map
    }

    fun clearPlugin(pluginId: String) = synchronized(lock) {
        val key = pluginId.lowercase()
        enabledPlugins.remove(key)
        grantedPermissions.remove(key)
        pluginData.remove(key)
        if (activeLockscreenId == key) activeLockscreenId = null
        if (activeDesktopId == key) activeDesktopId = null
        save()
    }

    private fun load() {
        synchronized(lock) {
            if (!stateFile.isFile) return
            runCatching {
            val root = JSONObject(stateFile.readText(Charsets.UTF_8))
            enabledPlugins.clear()
            root.optJSONArray("enabled")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i, "").trim().lowercase().takeIf { it.isNotEmpty() }?.let {
                        enabledPlugins.add(it)
                    }
                }
            }

            grantedPermissions.clear()
            root.optJSONObject("permissions")?.let { permsObj ->
                permsObj.keys().forEach { id ->
                    val arr = permsObj.optJSONArray(id) ?: return@forEach
                    val set = linkedSetOf<String>()
                    for (i in 0 until arr.length()) {
                        arr.optString(i, "").trim().takeIf { it.isNotEmpty() }?.let { set.add(it) }
                    }
                    grantedPermissions[id.lowercase()] = set
                }
            }

            pluginData.clear()
            root.optJSONObject("data")?.let { dataObj ->
                dataObj.keys().forEach { id ->
                    dataObj.optJSONObject(id)?.let { pluginData[id.lowercase()] = it }
                }
            }

            activeLockscreenId = root.optString("activeLockscreenId", "").ifEmpty { null }
            activeDesktopId = root.optString("activeDesktopId", "").ifEmpty { null }
            }
        }
    }

    private fun save() {
        runCatching {
            stateFile.parentFile?.mkdirs()
            val root = JSONObject()
            root.put("enabled", JSONArray(enabledPlugins.toList()))

            val permsObj = JSONObject()
            grantedPermissions.forEach { (id, set) ->
                permsObj.put(id, JSONArray(set.toList()))
            }
            root.put("permissions", permsObj)

            val dataObj = JSONObject()
            pluginData.forEach { (id, obj) ->
                dataObj.put(id, obj)
            }
            root.put("data", dataObj)

            activeLockscreenId?.let { root.put("activeLockscreenId", it) }
            activeDesktopId?.let { root.put("activeDesktopId", it) }
            stateFile.writeText(root.toString(2), Charsets.UTF_8)
        }
    }
}
