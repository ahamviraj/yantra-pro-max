package com.coderGtm.yantra.ui.components.gui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import com.coderGtm.yantra.gui.desktop.controller.HomeLayoutController
import com.coderGtm.yantra.gui.web.YantraAppResolver
import com.coderGtm.yantra.ui.components.gui.interaction.calculateGridDropTarget
import com.coderGtm.yantra.ui.screens.gui.NativeGuiState
import com.coderGtm.yantra.ui.screens.main.MainActivityUiRefs

@Composable
fun HomeScreen(
    state: NativeGuiState,
    controller: HomeLayoutController,
    modifier: Modifier = Modifier,
    uiRefs: MainActivityUiRefs? = null
) {
    val context = LocalContext.current
    val appResolver = remember { YantraAppResolver(context) }
    val pagerState = rememberPagerState(pageCount = { state.layout.pages.size })

    LaunchedEffect(pagerState.currentPage) {
        state.currentPage = pagerState.currentPage
    }
    
    var homeWidth by remember { mutableIntStateOf(0) }
    var homeHeight by remember { mutableIntStateOf(0) }
    var homeOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    
    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned {
                homeWidth = it.size.width
                homeHeight = it.size.height
                homeOriginInWindow = it.positionInWindow()
            }
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { pageIndex ->
            val page = state.layout.pages.getOrNull(pageIndex) ?: return@HorizontalPager
            
            AdaptiveGrid(modifier = Modifier.fillMaxSize()) { gridInfo ->
                SideEffect {
                    state.gridColumns = gridInfo.columns
                    state.gridRows = gridInfo.rows
                }
                HomeGrid(
                    columns = gridInfo.columns,
                    rows = gridInfo.rows,
                    items = page.items,
                    state = state,
                    appResolver = appResolver,
                    onDrop = { pkg, windowOffset ->
                        val localOffset = windowOffset - homeOriginInWindow
                        val target = calculateGridDropTarget(
                            localOffset = localOffset,
                            gridWidth = homeWidth.toFloat(),
                            gridHeight = homeHeight.toFloat(),
                            columns = gridInfo.columns,
                            rows = gridInfo.rows
                        )
                        if (target != null) {
                            controller.moveOnHome(
                                pkg,
                                pageIndex = pageIndex,
                                targetColumn = target.column,
                                targetRow = target.row
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    uiRefs = uiRefs
                )
            }
        }
    }
}
