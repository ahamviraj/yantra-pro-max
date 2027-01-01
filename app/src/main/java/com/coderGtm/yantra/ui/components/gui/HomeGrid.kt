package com.coderGtm.yantra.ui.components.gui

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import com.coderGtm.yantra.gui.desktop.model.AppInfo
import com.coderGtm.yantra.gui.desktop.model.HomeItem
import com.coderGtm.yantra.gui.web.YantraAppResolver
import com.coderGtm.yantra.plugins.widgets.WidgetHostView
import com.coderGtm.yantra.ui.components.gui.interaction.DragSession
import com.coderGtm.yantra.ui.components.gui.interaction.DragSource
import com.coderGtm.yantra.ui.components.gui.interaction.detectLauncherItemGestures
import com.coderGtm.yantra.ui.components.gui.interaction.launchLauncherPackage
import com.coderGtm.yantra.ui.components.gui.interaction.resolveAppInfoForMenu
import com.coderGtm.yantra.ui.screens.gui.NativeGuiState
import com.coderGtm.yantra.ui.screens.main.MainActivityUiRefs

@Composable
fun HomeGrid(
    columns: Int,
    rows: Int,
    items: List<HomeItem>,
    state: NativeGuiState,
    appResolver: YantraAppResolver,
    onDrop: (String, Offset) -> Unit,
    modifier: Modifier = Modifier,
    uiRefs: MainActivityUiRefs? = null
) {
    val context = LocalContext.current

    Layout(
        content = {
            items.forEach { item ->
                key(item.packageName) {
                    var itemPosition by remember(item.packageName) { mutableStateOf(Offset.Zero) }
                    val isDragging = state.draggingPackageName == item.packageName
                    val isWidget = item.itemType == "widget" &&
                        !item.widgetPluginId.isNullOrBlank() &&
                        !item.widgetExtensionId.isNullOrBlank() &&
                        uiRefs?.pluginRegistry != null &&
                        uiRefs.pluginPermissionGate != null

                    val gestureModifier = Modifier
                        .alpha(if (isDragging) 0.4f else 1.0f)
                        .onGloballyPositioned { itemPosition = it.positionInWindow() }
                        .pointerInput(item.packageName) {
                            detectLauncherItemGestures(
                                onTap = {
                                    if (!isWidget) {
                                        launchLauncherPackage(item.packageName, state, appResolver)
                                    }
                                },
                                onLongPressWithoutMove = {
                                    if (isWidget) {
                                        state.selectedAppForMenu = AppInfo(
                                            packageName = item.packageName,
                                            label = "${item.widgetPluginId}:${item.widgetExtensionId}",
                                            icon = null
                                        )
                                    } else {
                                        resolveAppInfoForMenu(context, item.packageName)?.let {
                                            state.selectedAppForMenu = it
                                        }
                                    }
                                },
                                onDragStart = { startPos ->
                                    state.dragSession = DragSession(
                                        itemId = item.packageName,
                                        source = DragSource.HOME,
                                        startPosition = itemPosition + startPos,
                                        currentPosition = itemPosition + startPos
                                    )
                                },
                                onDrag = { dragDelta ->
                                    state.dragOffset += dragDelta
                                },
                                onDrop = {
                                    onDrop(item.packageName, state.dragOffset)
                                    state.dragSession = null
                                },
                                onCancel = {
                                    state.dragSession = null
                                }
                            )
                        }

                    if (isWidget) {
                        WidgetHostView(
                            pluginId = item.widgetPluginId!!,
                            extensionId = item.widgetExtensionId!!,
                            registry = uiRefs!!.pluginRegistry!!,
                            permissionGate = uiRefs.pluginPermissionGate!!,
                            terminalProvider = uiRefs.terminalProvider,
                            onUnlockRequest = { uiRefs.lockscreenHost?.unlock() },
                            modifier = gestureModifier
                        )
                    } else {
                        HomeItemView(
                            packageName = item.packageName,
                            modifier = gestureModifier
                        )
                    }
                }
            }
        },
        modifier = modifier
    ) { measurables, constraints ->
        val cellWidth = constraints.maxWidth / columns
        val cellHeight = constraints.maxHeight / rows
        
        val placeables = measurables.mapIndexed { index, measurable ->
            val item = items[index]
            val spanW = item.colSpan.coerceIn(1, columns)
            val spanH = item.rowSpan.coerceIn(1, rows)
            measurable.measure(Constraints.fixed(cellWidth * spanW, cellHeight * spanH))
        }
        
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { index, placeable ->
                val item = items[index]
                placeable.placeRelative(
                    x = item.column * cellWidth,
                    y = item.row * cellHeight
                )
            }
        }
    }
}
