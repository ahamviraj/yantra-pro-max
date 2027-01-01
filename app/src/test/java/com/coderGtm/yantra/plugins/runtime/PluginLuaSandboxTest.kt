package com.coderGtm.yantra.plugins.runtime

import com.coderGtm.yantra.plugins.manager.PluginStateStore
import com.coderGtm.yantra.plugins.model.PluginPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PluginLuaSandboxTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun execute_blocksLuajavaOsIoAndEnforcesCapabilityPermissions() {
        val stateStore = PluginStateStore(File(tempFolder.root, "state.json"))
        val gate = PluginPermissionGate(stateStore)

        val printed = mutableListOf<String>()
        val executedCli = mutableListOf<String>()
        var unlocked = false

        val bridge = object : PluginHostBridge {
            override fun printOutput(text: String, isError: Boolean) {
                printed += text
            }

            override fun execCli(command: String) {
                executedCli += command
            }

            override fun unlockScreen() {
                unlocked = true
            }
        }

        val sandbox = PluginLuaSandbox("com.test.lua", gate, stateStore, bridge)

        // Verify dangerous globals are omitted.
        val sandboxCheck = sandbox.execute(
            """
            assert(luajava == nil, "luajava must be nil")
            assert(os == nil, "os must be nil")
            assert(io == nil, "io must be nil")
            print("safe")
            """.trimIndent()
        )
        assertTrue(sandboxCheck.error ?: "", sandboxCheck.success)
        assertEquals(listOf("safe"), printed)

        // Verify CLI_EXEC is denied without permission.
        val deniedCli = sandbox.execute("""yantra.cli.exec("help")""")
        assertFalse(deniedCli.success)
        assertTrue(deniedCli.error!!.contains("cli.exec"))
        assertTrue(executedCli.isEmpty())

        // Grant CLI_EXEC and LOCK_CONTROL, verify both succeed.
        stateStore.setGrantedPermissions(
            "com.test.lua",
            setOf(PluginPermission.CLI_EXEC, PluginPermission.LOCK_CONTROL, PluginPermission.STORAGE)
        )
        val allowed = sandbox.execute(
            """
            yantra.state.set("greeting", "hi")
            assert(yantra.state.get("greeting") == "hi")
            yantra.cli.exec("help")
            yantra.lock.unlock()
            """.trimIndent()
        )
        assertTrue(allowed.error ?: "", allowed.success)
        assertEquals(listOf("help"), executedCli)
        assertTrue(unlocked)
        assertEquals("hi", stateStore.getPluginValue("com.test.lua", "greeting"))
    }
}
