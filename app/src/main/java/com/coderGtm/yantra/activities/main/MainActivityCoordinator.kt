package com.coderGtm.yantra.activities.main

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.core.view.WindowCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.coderGtm.yantra.misc.requiresLegacyImeResize
import com.coderGtm.yantra.R
import com.coderGtm.yantra.SHARED_PREFS_FILE_NAME
import com.coderGtm.yantra.YantraLauncher
import com.coderGtm.yantra.activities.MainActivity
import com.coderGtm.yantra.commands.termux.handleTermuxResult
import com.coderGtm.yantra.getInit
import com.coderGtm.yantra.informOfProVersionIfOldUser
import com.coderGtm.yantra.isPro
import com.coderGtm.yantra.listeners.TermuxCommandResultReceiver
import com.coderGtm.yantra.requestCmdInputFocusAndShowKeyboard
import com.coderGtm.yantra.requestUpdateIfAvailable
import com.coderGtm.yantra.runInitTasks
import com.coderGtm.yantra.services.TermuxCommandService
import com.coderGtm.yantra.setProStatus
import com.coderGtm.yantra.terminal.Terminal
import com.coderGtm.yantra.ui.screens.main.MainActivityUiRefs
import com.coderGtm.yantra.core.runtime.LauncherRuntime
import com.coderGtm.yantra.core.shell.ShellManager
import com.coderGtm.yantra.cli.shell.TerminalShell
import com.coderGtm.yantra.gui.shell.DesktopShell
import com.coderGtm.yantra.gui.shell.WebGuiShell
import com.coderGtm.yantra.gui.package_manager.GuiRegistry
import com.coderGtm.yantra.gui.package_manager.GuiPackageImporter
import com.coderGtm.yantra.gui.package_manager.GuiPackage
import com.coderGtm.yantra.core.shell.InterfaceStateStore
import com.coderGtm.yantra.gui.desktop.repository.HomeRepository
import com.coderGtm.yantra.plugins.commands.PluginCommandHost
import com.coderGtm.yantra.plugins.lockscreen.LockStateStore
import com.coderGtm.yantra.plugins.lockscreen.LockscreenHost
import com.coderGtm.yantra.plugins.manager.PluginPackageImporter
import com.coderGtm.yantra.plugins.manager.PluginRegistry
import com.coderGtm.yantra.plugins.manager.PluginStateStore
import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginPackage
import com.coderGtm.yantra.plugins.runtime.PluginPermissionGate
import com.coderGtm.yantra.ui.screens.gui.NativeGuiState
import java.util.Timer
import kotlin.concurrent.schedule

internal class MainActivityCoordinator(
    private val activity: MainActivity,
    private val uiRefs: MainActivityUiRefs,
) {
    private val app: YantraLauncher
        get() = activity.application as YantraLauncher

    lateinit var terminal: Terminal
        private set

    private val shellManager = ShellManager()

    val guiRegistry = GuiRegistry(activity)
    private val guiPackageImporter = GuiPackageImporter(activity, guiRegistry)
    private val interfaceStateStore = InterfaceStateStore(activity)
    private val homeRepository = HomeRepository(activity)
    val pluginStateStore = PluginStateStore(activity)
    val pluginRegistry = PluginRegistry(activity, pluginStateStore)
    val pluginPermissionGate = PluginPermissionGate(pluginStateStore)
    val pluginPackageImporter = PluginPackageImporter(activity, pluginRegistry)
    val pluginCommandHost = PluginCommandHost(pluginRegistry, pluginPermissionGate)
    val lockscreenHost = LockscreenHost(LockStateStore(activity), pluginRegistry)

    private val screenLockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF || intent?.action == Intent.ACTION_SCREEN_ON) {
                lockscreenHost.onDeviceScreenEvent()
            }
        }
    }
    
    val guiContainer = FrameLayout(activity).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    /**
     * Utility Activity Launchers
     *
     * Holds reference to utility activity launchers
     * like crop image, send file, pick media, settings, etc.
     */
    val utilActivityLaunchers = MainActivityLaunchers(
        activity = activity,
        uiRefs = uiRefs,
        terminalProvider = { terminal },
        appProvider = { app },
    )

    private val termuxCommandResultReceiver = TermuxCommandResultReceiver { result ->
        handleTermuxResult(result, terminal)
    }

    private val speechCoordinator = MainActivitySpeechCoordinator(activity) { terminal }

    fun onCreate() {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        installLegacyImeResize()

        app.preferenceObject = activity.applicationContext.getSharedPreferences(SHARED_PREFS_FILE_NAME, 0)
        setProStatus(activity, app.preferenceObject)

        terminal = Terminal(
            activity = activity,
            binding = uiRefs,
            preferenceObject = app.preferenceObject,
        )
        terminal.initialize()
        
        uiRefs.guiContainer = guiContainer
        uiRefs.nativeGuiState = NativeGuiState(homeRepository.load())
        uiRefs.pluginRegistry = pluginRegistry
        uiRefs.pluginPermissionGate = pluginPermissionGate
        uiRefs.pluginCommandHost = pluginCommandHost
        uiRefs.lockscreenHost = lockscreenHost
        uiRefs.pluginPackageImporter = pluginPackageImporter
        uiRefs.terminalProvider = { terminal }
        terminal.pluginCommandHost = pluginCommandHost

        // Initialize Shell Platform
        LauncherRuntime.shellManager = shellManager
        
        val terminalShell = TerminalShell(terminal)
        LauncherRuntime.registerShell("cli", terminalShell)

        val desktopShell = DesktopShell(uiRefs)
        LauncherRuntime.registerShell("gui", desktopShell)
        
        // Register already imported legacy GUI shells and plugin desktop extensions
        guiRegistry.all().forEach { pkg ->
            registerImportedGuiShell(pkg)
        }
        pluginRegistry.enabledPlugins().forEach { pkg ->
            registerPluginDesktopShells(pkg)
        }

        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.registerReceiver(screenLockReceiver, screenFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            activity.registerReceiver(screenLockReceiver, screenFilter)
        }

        shellManager.onShellChanged = { name, _ ->
            uiRefs.activeShellName = name
            interfaceStateStore.save(name)
        }

        val savedShell = interfaceStateStore.load()
        if (savedShell != null && LauncherRuntime.hasShell(savedShell)) {
            LauncherRuntime.switchShell(savedShell)
        } else {
            LauncherRuntime.switchShell("cli")
        }

        informOfProVersionIfOldUser(activity)

        LocalBroadcastManager.getInstance(activity).registerReceiver(
            termuxCommandResultReceiver,
            IntentFilter(TermuxCommandService.ACTION_COMMAND_RESULT),
        )

        activity.onBackPressedDispatcher.addCallback(activity, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val currentShell = LauncherRuntime.currentShell
                if (currentShell?.onBackPressed() == true) return
                
                // If not handled by shell, let activity handle it
                // Note: We might need to disable this callback temporarily to call super
                isEnabled = false
                activity.onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            }
        })
    }

    /**
     * On API < 30 the `ime()` window inset type does not exist, so Compose's
     * [androidx.compose.foundation.layout.imePadding] cannot lift content above the keyboard,
     * and under `adjustNothing` the window's visible frame does not change either (so the
     * keyboard cannot be detected by measuring it). Override the manifest's `adjustNothing`
     * with `adjustResize` so the window physically resizes and bottom-anchored content (the
     * suggestion row) rises above the keyboard. API 30+ keeps the insets-based path.
     */
    private fun installLegacyImeResize() {
        if (!requiresLegacyImeResize(Build.VERSION.SDK_INT)) {
            return
        }
        activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    fun onStart() {
        if (MainActivityBehavior.shouldRunInit(terminal.initialized, isPro(activity), terminal.initTasksQueued)) {
            terminal.initTasksQueued = true
            Thread {
                val initList = getInit(app.preferenceObject)
                runInitTasks(initList, app.preferenceObject, terminal)
            }.start()
        }
    }

    fun onStop() {
        terminal.initTasksQueued = false
    }

    fun onRestart() {
        Thread {
            requestUpdateIfAvailable(app.preferenceObject, activity)
        }.start()
    }

    fun onResume() {
        Timer().schedule(250) {
            uiRefs.scrollView.scrollToBottom()
        }
    }

    fun onDestroy() {
        LocalBroadcastManager.getInstance(activity).unregisterReceiver(termuxCommandResultReceiver)
        runCatching { activity.unregisterReceiver(screenLockReceiver) }
        terminal.cancelSuggestionScope()
        LauncherRuntime.destroyAll()
    }

    fun onSingleTap() {
        val shouldOpenKeyboard = app.preferenceObject.getBoolean("oneTapKeyboardActivation", true)
        if (shouldOpenKeyboard) {
            requestCmdInputFocusAndShowKeyboard(uiRefs)
        }
    }

    fun onDoubleTap() {
        val cmdToExecute = app.preferenceObject.getString("doubleTapCommand", "lock")
        if (MainActivityBehavior.shouldHandleCommand(cmdToExecute)) {
            terminal.handleCommand(cmdToExecute!!)
        }
    }

    fun onSwipeRight() {
        val cmdToExecute = app.preferenceObject.getString("swipeRightCommand", activity.getString(R.string.default_right_swipe_text))
        if (MainActivityBehavior.shouldHandleSwipeCommand(isPro(activity), cmdToExecute)) {
            terminal.handleCommand(cmdToExecute!!)
        }
    }

    fun onSwipeLeft() {
        val cmdToExecute = app.preferenceObject.getString("swipeLeftCommand", activity.getString(R.string.default_left_swipe_text))
        if (MainActivityBehavior.shouldHandleSwipeCommand(isPro(activity), cmdToExecute)) {
            terminal.handleCommand(cmdToExecute!!)
        }
    }

    fun onInit(status: Int) {
        speechCoordinator.onInit(status)
    }

    fun handleKeyEvent(event: KeyEvent) {
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP && event.action == KeyEvent.ACTION_UP) {
            terminal.cmdUp()
        } else if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && event.action == KeyEvent.ACTION_UP) {
            terminal.cmdDown()
        } else if (event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP) {
            val inputReceived = uiRefs.cmdInput.text.toString().trim()
            terminal.handleInput(inputReceived)
        }
    }

    fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
            terminal.output(activity.getString(R.string.permission_denied), terminal.theme.errorTextColor, null)
        } else {
            terminal.output(activity.getString(R.string.permission_granted), terminal.theme.successTextColor, null)
        }
    }

    fun getPreferenceObject(): android.content.SharedPreferences = app.preferenceObject

    fun importGuiPackage(callback: (GuiPackageImporter.Result) -> Unit) {
        utilActivityLaunchers.importGui { uri ->
            if (uri == null) {
                callback(GuiPackageImporter.Result(false, errors = listOf("No folder selected.")))
                return@importGui
            }
            Thread {
                val result = guiPackageImporter.import(uri)
                activity.runOnUiThread {
                    callback(result)
                }
            }.start()
        }
    }

    fun registerImportedGuiShell(pkg: GuiPackage) {
        val webShell = WebGuiShell(
            guiContainer = guiContainer,
            guiPackage = pkg,
            terminalProvider = { terminal },
            permissionGate = pluginPermissionGate,
            unlockHandler = { lockscreenHost.unlock() }
        )
        LauncherRuntime.registerShell(pkg.id, webShell)
    }

    fun unregisterImportedGuiShell(name: String) {
        LauncherRuntime.unregisterShell(name)
    }

    fun registerPluginDesktopShells(pkg: PluginPackage) {
        if (!pkg.enabled || pkg.manifest.isLegacyGuiPackage) return
        val desktopExt = pkg.manifest.extensions.firstOrNull { it.type == PluginExtensionType.DESKTOP }
            ?: return
        val adaptedGui = GuiPackage(
            id = pkg.id,
            name = pkg.name,
            version = pkg.version,
            author = pkg.author,
            api = "1",
            entry = desktopExt.entry,
            stylesheet = "",
            script = desktopExt.script ?: "",
            wallpaper = "system",
            rootDir = pkg.rootDir
        )
        registerImportedGuiShell(adaptedGui)
    }

    fun unregisterPluginDesktopShells(pluginId: String) {
        LauncherRuntime.unregisterShell(pluginId)
    }

    fun importPluginFolder(callback: (Boolean, String) -> Unit) {
        utilActivityLaunchers.importGui { uri ->
            if (uri == null) {
                callback(false, "No folder selected.")
                return@importGui
            }
            Thread {
                val res = pluginPackageImporter.importFolderUri(uri)
                val msg = if (res.success && res.plugin != null) {
                    "✓ Imported plugin '${res.plugin.name}' (${res.plugin.id})."
                } else {
                    "✗ Import failed: " + res.errors.joinToString("; ")
                }
                activity.runOnUiThread { callback(res.success, msg) }
            }.start()
        }
    }

    fun importPluginZip(callback: (Boolean, String) -> Unit) {
        utilActivityLaunchers.importZip { uri ->
            if (uri == null) {
                callback(false, "No archive selected.")
                return@importZip
            }
            Thread {
                val res = pluginPackageImporter.importZipUri(uri)
                val msg = if (res.success && res.plugin != null) {
                    "✓ Imported plugin '${res.plugin.name}' (${res.plugin.id})."
                } else {
                    "✗ Import failed: " + res.errors.joinToString("; ")
                }
                activity.runOnUiThread { callback(res.success, msg) }
            }.start()
        }
    }
}
