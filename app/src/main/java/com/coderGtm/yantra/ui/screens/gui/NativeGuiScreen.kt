package com.coderGtm.yantra.ui.screens.gui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.coderGtm.yantra.activities.MainActivity
import com.coderGtm.yantra.gui.desktop.controller.HomeLayoutController
import com.coderGtm.yantra.gui.desktop.repository.HomeRepository
import com.coderGtm.yantra.gui.web.YantraAppResolver
import com.coderGtm.yantra.ui.components.gui.AppDrawer
import com.coderGtm.yantra.ui.components.gui.HomeScreen
import com.coderGtm.yantra.ui.components.gui.AppContextMenu
import com.coderGtm.yantra.ui.components.gui.HomeItemView
import com.coderGtm.yantra.ui.components.gui.LeftDock
import com.coderGtm.yantra.ui.components.gui.interaction.calculateGridDropTarget
import com.coderGtm.yantra.ui.components.gui.interaction.isSystemLauncherPackage
import com.coderGtm.yantra.ui.components.gui.interaction.launchLauncherPackage
import com.coderGtm.yantra.ui.screens.main.MainActivityUiRefs
import com.coderGtm.yantra.ui.screens.plugins.PluginManagerScreen
import kotlin.math.roundToInt

@Composable
internal fun NativeGuiScreen(uiRefs: MainActivityUiRefs) {
    val state = uiRefs.nativeGuiState ?: return
    val context = LocalContext.current
    val repository = remember { HomeRepository(context) }
    val controller = remember { HomeLayoutController(repository, state) }
    val appResolver = remember { YantraAppResolver(context) }
    val density = LocalDensity.current
    
    var screenWidth by remember { mutableIntStateOf(0) }
    var screenHeight by remember { mutableIntStateOf(0) }
    var rootOriginInWindow by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                screenWidth = it.size.width
                screenHeight = it.size.height
                rootOriginInWindow = it.positionInWindow()
            }
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            LeftDock(
                state = state,
                modifier = Modifier.fillMaxHeight()
            )
            
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                HomeScreen(
                    state = state,
                    controller = controller,
                    modifier = Modifier.fillMaxSize(),
                    uiRefs = uiRefs
                )
            }
        }

        AnimatedVisibility(
            visible = state.isDrawerOpen,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            AppDrawer(
                state = state,
                onClose = { state.isDrawerOpen = false },
                onDrop = { pkg, windowOffset ->
                    val localOffset = windowOffset - rootOriginInWindow
                    val dockWidthPx = with(density) { 72.dp.toPx() }
                    
                    if (localOffset.x < dockWidthPx) {
                        controller.addToDock(pkg)
                    } else {
                        val gridTarget = calculateGridDropTarget(
                            localOffset = Offset(localOffset.x - dockWidthPx, localOffset.y),
                            gridWidth = screenWidth - dockWidthPx,
                            gridHeight = screenHeight.toFloat(),
                            columns = state.gridColumns,
                            rows = state.gridRows
                        )
                        if (gridTarget != null) {
                            controller.addOrMoveToHome(
                                pkg,
                                pageIndex = state.currentPage,
                                column = gridTarget.column,
                                row = gridTarget.row,
                                maxColumns = state.gridColumns,
                                maxRows = state.gridRows
                            )
                        }
                    }
                    state.isDrawerOpen = false
                }
            )
        }
        
        state.selectedAppForMenu?.let { app ->
            val isSystemApp = isSystemLauncherPackage(app.packageName)

            AppContextMenu(
                app = app,
                isOnHome = controller.isOnHome(app.packageName),
                isOnDock = controller.isOnDock(app.packageName),
                onDismiss = { state.selectedAppForMenu = null },
                onAction = { action ->
                    when (action) {
                        "open" -> launchLauncherPackage(app.packageName, state, appResolver)
                        "info" -> if (!isSystemApp) appResolver.info(app.packageName)
                        "uninstall" -> if (!isSystemApp) appResolver.uninstall(app.packageName)
                        "add_to_home" -> controller.addToHome(
                            app.packageName,
                            pageIndex = state.currentPage,
                            maxColumns = state.gridColumns,
                            maxRows = state.gridRows
                        )
                        "remove_from_home" -> controller.removeFromHome(app.packageName)
                        "add_to_dock" -> controller.addToDock(app.packageName)
                        "remove_from_dock" -> controller.removeFromDock(app.packageName)
                    }
                }
            )
        }

        if (state.isSettingsOpen) {
            NativeGuiSettingsScreen(
                state = state,
                onClose = { state.isSettingsOpen = false }
            )
        }

        if (state.isPluginManagerOpen) {
            val registry = uiRefs.pluginRegistry
            val lockHost = uiRefs.lockscreenHost
            val activity = context as? MainActivity
            if (registry != null && lockHost != null && activity != null) {
                PluginManagerScreen(
                    state = state,
                    registry = registry,
                    lockscreenHost = lockHost,
                    onImportFolder = { cb -> activity.importPluginFolder(cb) },
                    onImportZip = { cb -> activity.importPluginZip(cb) },
                    onRegisterDesktop = { pkg -> activity.registerPluginDesktopShells(pkg) },
                    onUnregisterDesktop = { id -> activity.unregisterPluginDesktopShells(id) },
                    onClose = { state.isPluginManagerOpen = false }
                )
            }
        }

        state.draggingPackageName?.let { pkg ->
            val previewHalfPx = with(density) { 36.dp.toPx() }
            HomeItemView(
                packageName = pkg,
                modifier = Modifier
                    .offset {
                        val localDrag = state.dragOffset - rootOriginInWindow
                        IntOffset(
                            (localDrag.x - previewHalfPx).roundToInt(),
                            (localDrag.y - previewHalfPx).roundToInt()
                        )
                    }
            )
        }
    }
}
