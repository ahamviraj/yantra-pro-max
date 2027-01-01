package com.coderGtm.yantra.core.runtime

import com.coderGtm.yantra.core.shell.Shell
import com.coderGtm.yantra.core.shell.ShellManager

object LauncherRuntime {

    lateinit var shellManager: ShellManager

    private val shells = mutableMapOf<String, Shell>()

    var currentShell: Shell? = null
        private set

    fun registerShell(
        name: String,
        shell: Shell
    ) {
        shells[name.lowercase()] = shell
    }

    fun getShell(name: String): Shell? {
        return shells[name.lowercase()]
    }

    fun hasShell(name: String): Boolean {
        return shells.containsKey(name.lowercase())
    }

    fun unregisterShell(name: String): Boolean {
        if (name.equals("cli", true) || name.equals("gui", true)) return false
        val normalized = name.lowercase()
        val removedShell = shells.remove(normalized) ?: return false
        if (::shellManager.isInitialized && shellManager.getCurrentShellName().equals(normalized, true)) {
            val cliShell = shells["cli"]
            if (cliShell != null) {
                shellManager.switchShell("cli", cliShell)
                currentShell = cliShell
            }
        }
        removedShell.destroy()
        return true
    }

    fun destroyAll() {
        shells.values.forEach { runCatching { it.destroy() } }
        shells.clear()
        currentShell = null
    }

    fun listShells(): List<String> =
        shells.keys.sorted()

    fun switchShell(name: String): Boolean {

        val shell = getShell(name) ?: return false

        shellManager.switchShell(
            name,
            shell
        )

        currentShell = shell

        return true
    }


}