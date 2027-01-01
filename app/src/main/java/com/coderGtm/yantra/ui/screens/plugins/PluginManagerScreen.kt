package com.coderGtm.yantra.ui.screens.plugins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.coderGtm.yantra.core.runtime.LauncherRuntime
import com.coderGtm.yantra.gui.desktop.controller.HomeLayoutController
import com.coderGtm.yantra.gui.desktop.repository.HomeRepository
import com.coderGtm.yantra.plugins.lockscreen.LockscreenHost
import com.coderGtm.yantra.plugins.manager.PluginRegistry
import com.coderGtm.yantra.plugins.model.PluginExtensionType
import com.coderGtm.yantra.plugins.model.PluginPackage
import com.coderGtm.yantra.ui.components.containers.SettingsGroup
import com.coderGtm.yantra.ui.components.containers.SettingsScreen
import com.coderGtm.yantra.ui.components.settingsItem.ButtonSetting
import com.coderGtm.yantra.ui.components.settingsItem.ToggleSetting
import com.coderGtm.yantra.ui.screens.gui.NativeGuiState
import com.coderGtm.yantra.ui.theme.YantraSettingsTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginManagerScreen(
    state: NativeGuiState,
    registry: PluginRegistry,
    lockscreenHost: LockscreenHost,
    onImportFolder: ((Boolean, String) -> Unit) -> Unit,
    onImportZip: ((Boolean, String) -> Unit) -> Unit,
    onRegisterDesktop: (PluginPackage) -> Unit,
    onUnregisterDesktop: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val homeRepo = remember { HomeRepository(context) }
    val homeController = remember { HomeLayoutController(homeRepo, state) }

    var refreshNonce by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var pendingPermissionPlugin by remember { mutableStateOf<PluginPackage?>(null) }

    val plugins = remember(refreshNonce) { registry.all() }

    YantraSettingsTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Plugins & Extensions") },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            SettingsScreen(modifier = Modifier.padding(padding)) {
                SettingsGroup(title = "Install Plugin") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onImportFolder { ok, msg ->
                                    statusMessage = msg
                                    if (ok) refreshNonce++
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Import Folder")
                        }
                        OutlinedButton(
                            onClick = {
                                onImportZip { ok, msg ->
                                    statusMessage = msg
                                    if (ok) refreshNonce++
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Import .zip/.ypkg")
                        }
                    }
                    statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }

                SettingsGroup(title = "Lockscreen & SystemUI Blocker") {
                    ToggleSetting(
                        title = "Block SystemUI Shade When Locked",
                        checked = lockscreenHost.blockSystemUiWhenLocked,
                        onCheckedChange = { lockscreenHost.updateBlockSystemUiWhenLocked(it) },
                        description = "Requires Accessibility Service enabled to dismiss control/notification shade"
                    )
                    HorizontalDivider()
                    ToggleSetting(
                        title = "Turn Screen Off on Lock",
                        checked = lockscreenHost.systemScreenOffOnLock,
                        onCheckedChange = { lockscreenHost.updateSystemScreenOffOnLock(it) },
                        description = "Also invoke Android screen-off after engaging custom lockscreen"
                    )
                    HorizontalDivider()
                    ButtonSetting(
                        title = if (lockscreenHost.activeLockPluginId != null) {
                            "Clear Active Lock Plugin (${lockscreenHost.activeLockPluginId})"
                        } else {
                            "Test Built-in Lockscreen Now"
                        },
                        onClick = {
                            if (lockscreenHost.activeLockPluginId != null) {
                                lockscreenHost.setLockPlugin(null)
                                statusMessage = "Cleared active lockscreen plugin."
                            } else {
                                onClose()
                                lockscreenHost.lock()
                            }
                        }
                    )
                }

                SettingsGroup(title = "Installed Plugins (${plugins.size})") {
                    if (plugins.isEmpty()) {
                        Text(
                            text = "No plugins installed yet. Import a folder or .zip/.ypkg package containing yantra-plugin.json (or legacy manifest.json).",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        plugins.forEachIndexed { idx, pkg ->
                            if (idx > 0) HorizontalDivider()
                            PluginCardItem(
                                pkg = pkg,
                                isActiveLock = lockscreenHost.activeLockPluginId.equals(pkg.id, true),
                                onToggleEnabled = { enable ->
                                    if (enable && pkg.manifest.permissions.isNotEmpty() &&
                                        !pkg.grantedPermissions.containsAll(pkg.manifest.permissions)
                                    ) {
                                        pendingPermissionPlugin = pkg
                                    } else {
                                        registry.setEnabled(pkg.id, enable)
                                        if (enable) onRegisterDesktop(pkg) else onUnregisterDesktop(pkg.id)
                                        refreshNonce++
                                    }
                                },
                                onAddWidget = { extId, colSpan, rowSpan ->
                                    val added = homeController.addWidgetToHome(
                                        pluginId = pkg.id,
                                        extensionId = extId,
                                        pageIndex = state.currentPage,
                                        colSpan = colSpan,
                                        rowSpan = rowSpan,
                                        maxColumns = state.gridColumns,
                                        maxRows = state.gridRows
                                    )
                                    statusMessage = if (added) {
                                        "Added widget ${pkg.id}:$extId to Home."
                                    } else {
                                        "No space on current home page for ${colSpan}x${rowSpan} widget."
                                    }
                                },
                                onSetLockscreen = {
                                    if (!pkg.enabled) {
                                        registry.setEnabled(pkg.id, true)
                                    }
                                    lockscreenHost.setLockPlugin(pkg.id)
                                    statusMessage = "Active lockscreen set to '${pkg.name}'."
                                    refreshNonce++
                                },
                                onSwitchDesktop = {
                                    if (!pkg.enabled) registry.setEnabled(pkg.id, true)
                                    onRegisterDesktop(pkg)
                                    LauncherRuntime.switchShell(pkg.id)
                                    onClose()
                                },
                                onRemove = {
                                    if (lockscreenHost.activeLockPluginId.equals(pkg.id, true)) {
                                        lockscreenHost.setLockPlugin(null)
                                    }
                                    onUnregisterDesktop(pkg.id)
                                    registry.remove(pkg.id)
                                    statusMessage = "Removed '${pkg.name}'."
                                    refreshNonce++
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingPermissionPlugin?.let { pkg ->
        AlertDialog(
            onDismissRequest = { pendingPermissionPlugin = null },
            title = { Text("Approve Plugin Permissions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("'${pkg.name}' requests:")
                    pkg.manifest.permissions.forEach { perm ->
                        Text("• ${perm.label} (${perm.key}): ${perm.description}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    registry.grantPermissions(pkg.id, pkg.manifest.permissions)
                    registry.setEnabled(pkg.id, true)
                    onRegisterDesktop(pkg)
                    pendingPermissionPlugin = null
                    refreshNonce++
                }) {
                    Text("Approve & Enable")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPermissionPlugin = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun PluginCardItem(
    pkg: PluginPackage,
    isActiveLock: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onAddWidget: (String, Int, Int) -> Unit,
    onSetLockscreen: () -> Unit,
    onSwitchDesktop: () -> Unit,
    onRemove: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(pkg.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${pkg.id} • v${pkg.version} • by ${pkg.author}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(checked = pkg.enabled, onCheckedChange = onToggleEnabled)
        }

        if (pkg.manifest.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(pkg.manifest.description, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(8.dp))
        val extSummary = pkg.manifest.extensions.joinToString(", ") { "${it.type.key}:${it.id}" }
        Text("Extensions: $extSummary", style = MaterialTheme.typography.labelSmall)

        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pkg.manifest.extensions.firstOrNull { it.type == PluginExtensionType.WIDGET && it.slot == "home" }?.let { w ->
                OutlinedButton(onClick = { onAddWidget(w.id, w.defaultColSpan, w.defaultRowSpan) }) {
                    Text("Add Widget")
                }
            }
            if (pkg.manifest.extensions.any { it.type == PluginExtensionType.LOCKSCREEN }) {
                OutlinedButton(onClick = onSetLockscreen) {
                    Text(if (isActiveLock) "Active Lock ✓" else "Set Lock")
                }
            }
            if (pkg.manifest.extensions.any { it.type == PluginExtensionType.DESKTOP }) {
                OutlinedButton(onClick = onSwitchDesktop) {
                    Text("Use Desktop")
                }
            }
            TextButton(onClick = onRemove) {
                Text("Remove")
            }
        }
    }
}
