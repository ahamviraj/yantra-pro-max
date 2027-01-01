package com.coderGtm.yantra.plugins.runtime

import com.coderGtm.yantra.plugins.manager.PluginStateStore
import com.coderGtm.yantra.plugins.model.PluginPermission
import org.luaj.vm2.Globals
import org.luaj.vm2.LoadState
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import org.luaj.vm2.compiler.LuaC
import org.luaj.vm2.lib.Bit32Lib
import org.luaj.vm2.lib.CoroutineLib
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.PackageLib
import org.luaj.vm2.lib.StringLib
import org.luaj.vm2.lib.TableLib
import org.luaj.vm2.lib.TwoArgFunction
import org.luaj.vm2.lib.VarArgFunction
import org.luaj.vm2.lib.ZeroArgFunction
import org.luaj.vm2.lib.jse.JseBaseLib
import org.luaj.vm2.lib.jse.JseMathLib

interface PluginHostBridge {
    fun listApps(): List<Pair<String, String>> = emptyList()
    fun launchApp(packageName: String): Boolean = false
    fun execCli(command: String) {}
    fun printOutput(text: String, isError: Boolean = false) {}
    fun httpGet(url: String): String = ""
    fun lockScreen() {}
    fun unlockScreen() {}
    fun onUiStateUpdated(pluginId: String, state: Map<String, String>) {}
}

class PluginLuaSandbox(
    private val pluginId: String,
    private val permissionGate: PluginPermissionGate,
    private val stateStore: PluginStateStore,
    private val hostBridge: PluginHostBridge
) {
    data class ExecutionResult(
        val success: Boolean,
        val error: String? = null
    )

    fun execute(
        luaCode: String,
        args: List<String> = emptyList(),
        actionEvent: String? = null
    ): ExecutionResult {
        return try {
            val globals = createSandboxedGlobals()
            installBindings(globals, args, actionEvent)
            val chunk = globals.load(luaCode, "$pluginId.lua")
            chunk.call()
            ExecutionResult(success = true)
        } catch (t: Throwable) {
            val message = t.message ?: t.javaClass.simpleName
            hostBridge.printOutput("Plugin '$pluginId' error: $message", isError = true)
            ExecutionResult(success = false, error = message)
        }
    }

    private fun createSandboxedGlobals(): Globals {
        // Explicitly omit LuajavaLib, JseOsLib, and JseIoLib so plugins cannot access
        // Java reflection, shell execution, or arbitrary filesystem I/O.
        val globals = Globals()
        globals.load(JseBaseLib())
        globals.load(PackageLib())
        globals.load(Bit32Lib())
        globals.load(TableLib())
        globals.load(StringLib())
        globals.load(JseMathLib())
        globals.load(CoroutineLib())
        LoadState.install(globals)
        LuaC.install(globals)
        return globals
    }

    private fun installBindings(
        globals: Globals,
        args: List<String>,
        actionEvent: String?
    ) {
        globals.set("print", object : VarArgFunction() {
            override fun invoke(varargs: Varargs): Varargs {
                val parts = (1..varargs.narg()).map { varargs.arg(it).tojstring() }
                hostBridge.printOutput(parts.joinToString("\t"), isError = false)
                return LuaValue.NIL
            }
        })

        val argsTable = LuaTable()
        args.forEachIndexed { idx, value ->
            argsTable.set(idx + 1, LuaValue.valueOf(value))
        }
        globals.set("args", argsTable)

        val yantraTable = LuaTable()
        yantraTable.set("args", argsTable)
        if (actionEvent != null) {
            yantraTable.set("event", LuaValue.valueOf(actionEvent))
        }

        // State storage (requires STORAGE)
        val stateTable = LuaTable()
        stateTable.set("get", object : OneArgFunction() {
            override fun call(arg: LuaValue): LuaValue {
                permissionGate.checkOrThrow(pluginId, PluginPermission.STORAGE)
                val value = stateStore.getPluginValue(pluginId, arg.tojstring())
                return if (value == null) LuaValue.NIL else LuaValue.valueOf(value)
            }
        })
        stateTable.set("set", object : TwoArgFunction() {
            override fun call(key: LuaValue, value: LuaValue): LuaValue {
                permissionGate.checkOrThrow(pluginId, PluginPermission.STORAGE)
                val strVal = if (value.isnil()) null else value.tojstring()
                stateStore.setPluginValue(pluginId, key.tojstring(), strVal)
                return LuaValue.NIL
            }
        })
        yantraTable.set("state", stateTable)

        // Declarative UI state updates (always allowed within plugin's own view)
        val uiTable = LuaTable()
        uiTable.set("setState", object : OneArgFunction() {
            override fun call(arg: LuaValue): LuaValue {
                if (!arg.istable()) return LuaValue.NIL
                val table = arg.checktable()
                val map = linkedMapOf<String, String>()
                var k = LuaValue.NIL
                while (true) {
                    val next = table.next(k)
                    k = next.arg1()
                    if (k.isnil()) break
                    val v = next.arg(2)
                    map[k.tojstring()] = if (v.isnil()) "" else v.tojstring()
                }
                hostBridge.onUiStateUpdated(pluginId, map)
                return LuaValue.NIL
            }
        })
        yantraTable.set("ui", uiTable)

        // Apps API (APPS_READ / APPS_LAUNCH)
        val appsTable = LuaTable()
        appsTable.set("list", object : ZeroArgFunction() {
            override fun call(): LuaValue {
                permissionGate.checkOrThrow(pluginId, PluginPermission.APPS_READ)
                val listTable = LuaTable()
                hostBridge.listApps().forEachIndexed { idx, (pkg, label) ->
                    val entry = LuaTable()
                    entry.set("package", LuaValue.valueOf(pkg))
                    entry.set("name", LuaValue.valueOf(label))
                    listTable.set(idx + 1, entry)
                }
                return listTable
            }
        })
        appsTable.set("launch", object : OneArgFunction() {
            override fun call(arg: LuaValue): LuaValue {
                permissionGate.checkOrThrow(pluginId, PluginPermission.APPS_LAUNCH)
                return LuaValue.valueOf(hostBridge.launchApp(arg.tojstring()))
            }
        })
        yantraTable.set("apps", appsTable)

        // CLI API (CLI_EXEC)
        val cliTable = LuaTable()
        cliTable.set("exec", object : OneArgFunction() {
            override fun call(arg: LuaValue): LuaValue {
                permissionGate.checkOrThrow(pluginId, PluginPermission.CLI_EXEC)
                hostBridge.execCli(arg.tojstring())
                return LuaValue.NIL
            }
        })
        cliTable.set("output", object : OneArgFunction() {
            override fun call(arg: LuaValue): LuaValue {
                hostBridge.printOutput(arg.tojstring(), isError = false)
                return LuaValue.NIL
            }
        })
        yantraTable.set("cli", cliTable)

        // HTTP API (NETWORK)
        val httpTable = LuaTable()
        httpTable.set("get", object : OneArgFunction() {
            override fun call(arg: LuaValue): LuaValue {
                permissionGate.checkOrThrow(pluginId, PluginPermission.NETWORK)
                return LuaValue.valueOf(hostBridge.httpGet(arg.tojstring()))
            }
        })
        yantraTable.set("http", httpTable)

        // Lockscreen API (LOCK_CONTROL)
        val lockTable = LuaTable()
        lockTable.set("lock", object : ZeroArgFunction() {
            override fun call(): LuaValue {
                permissionGate.checkOrThrow(pluginId, PluginPermission.LOCK_CONTROL)
                hostBridge.lockScreen()
                return LuaValue.NIL
            }
        })
        lockTable.set("unlock", object : ZeroArgFunction() {
            override fun call(): LuaValue {
                permissionGate.checkOrThrow(pluginId, PluginPermission.LOCK_CONTROL)
                hostBridge.unlockScreen()
                return LuaValue.NIL
            }
        })
        yantraTable.set("lock", lockTable)

        // Safe Time API
        val timeTable = LuaTable()
        timeTable.set("now", object : ZeroArgFunction() {
            override fun call(): LuaValue {
                return LuaValue.valueOf(System.currentTimeMillis().toDouble())
            }
        })
        yantraTable.set("time", timeTable)

        globals.set("yantra", yantraTable)
    }
}
