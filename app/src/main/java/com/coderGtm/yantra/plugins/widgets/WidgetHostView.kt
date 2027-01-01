package com.coderGtm.yantra.plugins.widgets

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.coderGtm.yantra.core.runtime.LauncherRuntime
import com.coderGtm.yantra.gui.package_manager.GuiPackage
import com.coderGtm.yantra.gui.web.YantraAppResolver
import com.coderGtm.yantra.gui.web.YantraDomProcessor
import com.coderGtm.yantra.gui.web.YantraWebBridge
import com.coderGtm.yantra.plugins.manager.PluginRegistry
import com.coderGtm.yantra.plugins.manager.PluginValidator
import com.coderGtm.yantra.plugins.model.PluginExtensionSpec
import com.coderGtm.yantra.plugins.model.PluginPackage
import com.coderGtm.yantra.plugins.model.PluginPermission
import com.coderGtm.yantra.plugins.model.PluginRuntimeKind
import com.coderGtm.yantra.plugins.runtime.PluginHostBridge
import com.coderGtm.yantra.plugins.runtime.PluginLuaSandbox
import com.coderGtm.yantra.plugins.runtime.PluginPermissionGate
import com.coderGtm.yantra.terminal.Terminal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WidgetHostView(
    pluginId: String,
    extensionId: String,
    registry: PluginRegistry,
    permissionGate: PluginPermissionGate,
    terminalProvider: () -> Terminal?,
    onUnlockRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pair = remember(pluginId, extensionId) {
        registry.findExtension(pluginId, extensionId, onlyEnabled = true)
    }

    if (pair == null) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Widget unavailable ($pluginId)",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 11.sp
            )
        }
        return
    }

    val (pkg, ext) = pair
    when (ext.runtime) {
        PluginRuntimeKind.COMPOSE_TEMPLATE, PluginRuntimeKind.LUA -> {
            ComposeTemplateWidgetHost(
                pkg = pkg,
                ext = ext,
                registry = registry,
                permissionGate = permissionGate,
                terminalProvider = terminalProvider,
                onUnlockRequest = onUnlockRequest,
                modifier = modifier
            )
        }
        PluginRuntimeKind.WEBVIEW -> {
            WebViewWidgetHost(
                pkg = pkg,
                ext = ext,
                permissionGate = permissionGate,
                terminalProvider = terminalProvider,
                onUnlockRequest = onUnlockRequest,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun ComposeTemplateWidgetHost(
    pkg: PluginPackage,
    ext: PluginExtensionSpec,
    registry: PluginRegistry,
    permissionGate: PluginPermissionGate,
    terminalProvider: () -> Terminal?,
    onUnlockRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appResolver = remember { YantraAppResolver(context) }
    val templateText = remember(pkg.rootDir, ext.entry) {
        PluginValidator.safeResolve(pkg.rootDir, ext.entry)
            ?.takeIf { it.isFile }
            ?.readText(Charsets.UTF_8)
            ?: """{"type":"text","text":"Missing widget template"}"""
    }
    val scriptText = remember(pkg.rootDir, ext.script) {
        ext.script?.let { path ->
            PluginValidator.safeResolve(pkg.rootDir, path)
                ?.takeIf { it.isFile }
                ?.readText(Charsets.UTF_8)
        }
    }

    val uiState = remember(pkg.id, ext.id) {
        mutableStateMapOf<String, String>().apply {
            putAll(registry.stateStore.getPluginStateSnapshot(pkg.id))
            refreshClockDefaults(this)
        }
    }

    val hostBridge = remember(pkg.id, ext.id) {
        object : PluginHostBridge {
            override fun listApps(): List<Pair<String, String>> =
                appResolver.list().map { it.packageName to it.label }

            override fun launchApp(packageName: String): Boolean =
                appResolver.launch(packageName)

            override fun execCli(command: String) {
                terminalProvider()?.handleCommand(command)
            }

            override fun printOutput(text: String, isError: Boolean) {
                val term = terminalProvider() ?: return
                val color = if (isError) term.theme.errorTextColor else term.theme.resultTextColor
                term.output(text, color, null)
            }

            override fun lockScreen() {
                terminalProvider()?.handleCommand("lock")
            }

            override fun unlockScreen() {
                onUnlockRequest()
            }

            override fun onUiStateUpdated(pluginId: String, state: Map<String, String>) {
                uiState.putAll(state)
            }
        }
    }

    val sandbox = remember(pkg.id, ext.id) {
        PluginLuaSandbox(pkg.id, permissionGate, registry.stateStore, hostBridge)
    }

    LaunchedEffect(pkg.id, ext.id, ext.refreshIntervalMs, scriptText) {
        while (true) {
            refreshClockDefaults(uiState)
            if (scriptText != null) {
                withContext(Dispatchers.Default) {
                    sandbox.execute(scriptText, actionEvent = "tick")
                }
            }
            val interval = ext.refreshIntervalMs
            if (interval <= 0L) break
            delay(interval.coerceAtLeast(250L))
        }
    }

    DeclarativeWidgetRenderer(
        templateJson = templateText,
        state = uiState,
        onAction = { action ->
            when {
                action == "cli" -> LauncherRuntime.switchShell("cli")
                action == "gui" -> LauncherRuntime.switchShell("gui")
                action == "unlock" -> if (permissionGate.hasPermission(pkg.id, PluginPermission.LOCK_CONTROL)) {
                    onUnlockRequest()
                }
                action.startsWith("launch:") -> {
                    if (permissionGate.hasPermission(pkg.id, PluginPermission.APPS_LAUNCH)) {
                        appResolver.launch(action.removePrefix("launch:"))
                    }
                }
                action.startsWith("lua:") && scriptText != null -> {
                    val evt = action.removePrefix("lua:")
                    sandbox.execute(scriptText, actionEvent = evt)
                }
            }
        },
        modifier = modifier
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebViewWidgetHost(
    pkg: PluginPackage,
    ext: PluginExtensionSpec,
    permissionGate: PluginPermissionGate,
    terminalProvider: () -> Terminal?,
    onUnlockRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val webView = remember(pkg.id, ext.id) {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            webChromeClient = WebChromeClient()
        }
    }

    DisposableEffect(pkg.id, ext.id) {
        val term = terminalProvider()
        val legacyPkg = GuiPackage(
            id = pkg.id,
            name = pkg.name,
            version = pkg.version,
            author = pkg.author,
            api = "1",
            entry = ext.entry,
            stylesheet = "",
            script = ext.script ?: "",
            wallpaper = "system",
            rootDir = pkg.rootDir
        )
        if (term != null) {
            val bridge = YantraWebBridge(
                context = context,
                guiPackage = legacyPkg,
                terminalProvider = { term },
                webViewProvider = { webView },
                permissionGate = permissionGate,
                unlockHandler = onUnlockRequest
            )
            webView.addJavascriptInterface(bridge, "YantraAndroid")
        }
        val entryFile = PluginValidator.safeResolve(pkg.rootDir, ext.entry)
        if (entryFile != null && entryFile.isFile) {
            val html = YantraDomProcessor.inject(entryFile.readText(Charsets.UTF_8))
            webView.loadDataWithBaseURL(
                pkg.rootDir.toURI().toString(),
                html,
                "text/html",
                "UTF-8",
                null
            )
        }
        onDispose {
            webView.apply {
                loadUrl("about:blank")
                removeJavascriptInterface("YantraAndroid")
                stopLoading()
                (parent as? ViewGroup)?.removeView(this)
                destroy()
            }
        }
    }

    AndroidView(
        factory = { webView },
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
    )
}

private fun refreshClockDefaults(state: MutableMap<String, String>) {
    val now = Date()
    state["time"] = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
    state["seconds"] = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now)
    state["date"] = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now)
}
