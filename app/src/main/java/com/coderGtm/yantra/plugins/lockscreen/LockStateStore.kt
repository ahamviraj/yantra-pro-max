package com.coderGtm.yantra.plugins.lockscreen

import android.content.Context
import org.json.JSONObject
import java.io.File

data class LockStateSnapshot(
    val isLocked: Boolean = false,
    val activeLockPluginId: String? = null,
    val systemScreenOffOnLock: Boolean = false,
    val blockSystemUiWhenLocked: Boolean = true
)

class LockStateStore(private val stateFile: File) {

    constructor(context: Context) : this(File(context.filesDir, "yantra/lock_state.json"))

    private val lock = Any()
    private var snapshot = loadInternal()

    fun get(): LockStateSnapshot = synchronized(lock) { snapshot }

    fun update(transform: (LockStateSnapshot) -> LockStateSnapshot): LockStateSnapshot = synchronized(lock) {
        snapshot = transform(snapshot)
        saveInternal(snapshot)
        snapshot
    }

    private fun loadInternal(): LockStateSnapshot {
        if (!stateFile.isFile) return LockStateSnapshot()
        return runCatching {
            val json = JSONObject(stateFile.readText(Charsets.UTF_8))
            LockStateSnapshot(
                isLocked = json.optBoolean("isLocked", false),
                activeLockPluginId = json.optString("activeLockPluginId", "").ifEmpty { null },
                systemScreenOffOnLock = json.optBoolean("systemScreenOffOnLock", false),
                blockSystemUiWhenLocked = json.optBoolean("blockSystemUiWhenLocked", true)
            )
        }.getOrDefault(LockStateSnapshot())
    }

    private fun saveInternal(value: LockStateSnapshot) {
        runCatching {
            stateFile.parentFile?.mkdirs()
            val json = JSONObject().apply {
                put("isLocked", value.isLocked)
                put("activeLockPluginId", value.activeLockPluginId ?: "")
                put("systemScreenOffOnLock", value.systemScreenOffOnLock)
                put("blockSystemUiWhenLocked", value.blockSystemUiWhenLocked)
            }
            stateFile.writeText(json.toString(2), Charsets.UTF_8)
        }
    }
}
