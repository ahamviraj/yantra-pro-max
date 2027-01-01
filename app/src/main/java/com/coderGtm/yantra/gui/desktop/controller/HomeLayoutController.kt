package com.coderGtm.yantra.gui.desktop.controller

import com.coderGtm.yantra.gui.desktop.model.HomeItem
import com.coderGtm.yantra.gui.desktop.model.HomePage
import com.coderGtm.yantra.gui.desktop.repository.HomeRepository
import com.coderGtm.yantra.ui.screens.gui.NativeGuiState

class HomeLayoutController(
    private val repository: HomeRepository,
    private val state: NativeGuiState
) {
    fun addWidgetToHome(
        pluginId: String,
        extensionId: String,
        pageIndex: Int = 0,
        colSpan: Int = 2,
        rowSpan: Int = 1,
        maxColumns: Int = 4,
        maxRows: Int = 4
    ): Boolean {
        val safeColSpan = colSpan.coerceIn(1, maxColumns.coerceAtLeast(1))
        val safeRowSpan = rowSpan.coerceIn(1, maxRows.coerceAtLeast(1))
        val syntheticKey = "widget:$pluginId:$extensionId"

        val currentLayout = state.layout
        val pages = currentLayout.pages.toMutableList()
        while (pages.size <= pageIndex) {
            pages.add(HomePage(pages.size))
        }
        val currentPage = pages[pageIndex]
        val items = currentPage.items.toMutableList()
        if (items.any { it.packageName == syntheticKey }) return true

        val spot = findFirstEmptySpot(items, maxColumns, maxRows, safeColSpan, safeRowSpan) ?: return false
        items.add(
            HomeItem(
                packageName = syntheticKey,
                column = spot.first,
                row = spot.second,
                itemType = "widget",
                widgetPluginId = pluginId,
                widgetExtensionId = extensionId,
                colSpan = safeColSpan,
                rowSpan = safeRowSpan
            )
        )
        pages[pageIndex] = currentPage.copy(items = items)
        val newLayout = currentLayout.copy(pages = pages)
        state.layout = newLayout
        repository.save(newLayout)
        return true
    }

    fun addOrMoveToHome(
        packageName: String,
        pageIndex: Int = 0,
        column: Int,
        row: Int,
        maxColumns: Int = 4,
        maxRows: Int = 4
    ) {
        val currentLayout = state.layout
        val pages = currentLayout.pages.toMutableList()
        
        // Ensure the page exists
        while (pages.size <= pageIndex) {
            pages.add(HomePage(pages.size))
        }
        
        val existingItem = pages.flatMap { it.items }.firstOrNull { it.packageName == packageName }
        val spanCol = (existingItem?.colSpan ?: 1).coerceIn(1, maxColumns.coerceAtLeast(1))
        val spanRow = (existingItem?.rowSpan ?: 1).coerceIn(1, maxRows.coerceAtLeast(1))

        val clampedCol = column.coerceIn(0, (maxColumns - spanCol).coerceAtLeast(0))
        val clampedRow = row.coerceIn(0, (maxRows - spanRow).coerceAtLeast(0))
        val existingOnTargetPage = pages[pageIndex].items.firstOrNull { it.packageName == packageName }

        // Remove packageName from anywhere in home layout to prevent duplicates
        val cleanedPages = pages.map { page ->
            page.copy(items = page.items.filter { it.packageName != packageName })
        }.toMutableList()
        
        val targetPage = cleanedPages[pageIndex]
        val items = targetPage.items.toMutableList()

        val movedItem = existingItem?.copy(column = clampedCol, row = clampedRow)
            ?: HomeItem(packageName, clampedCol, clampedRow)

        val overlapping = items.filter { itemsOverlap(it, movedItem) }
        if (overlapping.isNotEmpty()) {
            items.removeAll(overlapping)
            if (existingOnTargetPage != null && overlapping.size == 1 &&
                overlapping[0].colSpan == 1 && overlapping[0].rowSpan == 1 &&
                spanCol == 1 && spanRow == 1
            ) {
                items.add(overlapping[0].copy(column = existingOnTargetPage.column, row = existingOnTargetPage.row))
            } else {
                overlapping.forEach { occupant ->
                    val emptySpot = findFirstEmptySpot(
                        items + movedItem,
                        maxColumns,
                        maxRows,
                        occupant.colSpan,
                        occupant.rowSpan
                    )
                    if (emptySpot != null) {
                        items.add(occupant.copy(column = emptySpot.first, row = emptySpot.second))
                    } else {
                        val nextPageIndex = pageIndex + 1
                        while (cleanedPages.size <= nextPageIndex) {
                            cleanedPages.add(HomePage(cleanedPages.size))
                        }
                        val nextPage = cleanedPages[nextPageIndex]
                        val nextItems = nextPage.items.toMutableList()
                        val nextSpot = findFirstEmptySpot(nextItems, maxColumns, maxRows, occupant.colSpan, occupant.rowSpan)
                            ?: Pair(0, 0)
                        nextItems.add(occupant.copy(column = nextSpot.first, row = nextSpot.second))
                        cleanedPages[nextPageIndex] = nextPage.copy(items = nextItems)
                    }
                }
            }
        }
        
        items.add(movedItem)
        cleanedPages[pageIndex] = targetPage.copy(items = items)
        
        val newLayout = currentLayout.copy(pages = cleanedPages)
        state.layout = newLayout
        repository.save(newLayout)
    }

    fun addToHome(
        packageName: String,
        pageIndex: Int = 0,
        column: Int? = null,
        row: Int? = null,
        maxColumns: Int = 4,
        maxRows: Int = 4
    ) {
        val currentLayout = state.layout
        val pages = currentLayout.pages.toMutableList()
        
        // Ensure the page exists
        while (pages.size <= pageIndex) {
            pages.add(HomePage(pages.size))
        }
        
        val currentPage = pages[pageIndex]
        val items = currentPage.items.toMutableList()
        
        if (items.any { it.packageName == packageName }) return
        
        val (finalCol, finalRow) = if (column != null && row != null) {
            val clampedCol = column.coerceIn(0, (maxColumns - 1).coerceAtLeast(0))
            val clampedRow = row.coerceIn(0, (maxRows - 1).coerceAtLeast(0))
            if (items.any { it.column == clampedCol && it.row == clampedRow }) {
                findFirstEmptySpot(items, maxColumns, maxRows) ?: return // No room
            } else {
                Pair(clampedCol, clampedRow)
            }
        } else {
            findFirstEmptySpot(items, maxColumns, maxRows) ?: return
        }
        
        items.add(HomeItem(packageName, finalCol, finalRow))
        pages[pageIndex] = currentPage.copy(items = items)
        
        val newLayout = currentLayout.copy(pages = pages)
        state.layout = newLayout
        repository.save(newLayout)
    }
    
    private fun findFirstEmptySpot(
        items: List<HomeItem>,
        maxColumns: Int = 4,
        maxRows: Int = 4,
        colSpan: Int = 1,
        rowSpan: Int = 1
    ): Pair<Int, Int>? {
        for (r in 0..(maxRows - rowSpan)) {
            for (c in 0..(maxColumns - colSpan)) {
                val candidate = HomeItem("_probe", c, r, colSpan = colSpan, rowSpan = rowSpan)
                if (items.none { itemsOverlap(it, candidate) }) {
                    return Pair(c, r)
                }
            }
        }
        return null
    }

    private fun itemsOverlap(a: HomeItem, b: HomeItem): Boolean {
        val aRight = a.column + a.colSpan.coerceAtLeast(1)
        val aBottom = a.row + a.rowSpan.coerceAtLeast(1)
        val bRight = b.column + b.colSpan.coerceAtLeast(1)
        val bBottom = b.row + b.rowSpan.coerceAtLeast(1)
        return a.column < bRight && aRight > b.column && a.row < bBottom && aBottom > b.row
    }
    
    fun moveOnHome(packageName: String, pageIndex: Int = 0, targetColumn: Int, targetRow: Int) {
        val currentLayout = state.layout
        val pages = currentLayout.pages.toMutableList()
        if (pageIndex !in pages.indices) return
        
        val page = pages[pageIndex]
        val items = page.items.toMutableList()
        
        val itemIndex = items.indexOfFirst { it.packageName == packageName }
        if (itemIndex == -1) return
        
        val oldItem = items[itemIndex]
        if (oldItem.column == targetColumn && oldItem.row == targetRow) return
        
        val occupyingIndex = items.indexOfFirst { it.column == targetColumn && it.row == targetRow }
        
        if (occupyingIndex != -1) {
            val occupyingItem = items[occupyingIndex]
            items[itemIndex] = occupyingItem.copy(column = oldItem.column, row = oldItem.row)
            items[occupyingIndex] = oldItem.copy(column = targetColumn, row = targetRow)
        } else {
            items[itemIndex] = oldItem.copy(column = targetColumn, row = targetRow)
        }
        
        pages[pageIndex] = page.copy(items = items)
        val newLayout = currentLayout.copy(pages = pages)
        state.layout = newLayout
        repository.save(newLayout)
    }

    fun removeFromHome(packageName: String) {
        val currentLayout = state.layout
        val pages = currentLayout.pages.map { page ->
            page.copy(items = page.items.filter { it.packageName != packageName })
        }
        val newLayout = currentLayout.copy(pages = pages)
        state.layout = newLayout
        repository.save(newLayout)
    }
    
    fun isOnHome(packageName: String): Boolean {
        return state.layout.pages.any { page ->
            page.items.any { it.packageName == packageName }
        }
    }

    fun addToDock(packageName: String) {
        val currentLayout = state.layout
        val dock = currentLayout.dockPackages.toMutableList()
        if (dock.contains(packageName)) return
        if (dock.size >= 8) return // Limit dock items

        dock.add(packageName)
        val newLayout = currentLayout.copy(dockPackages = dock)
        state.layout = newLayout
        repository.save(newLayout)
    }

    fun removeFromDock(packageName: String) {
        val currentLayout = state.layout
        val dock = currentLayout.dockPackages.filter { it != packageName }
        val newLayout = currentLayout.copy(dockPackages = dock)
        state.layout = newLayout
        repository.save(newLayout)
    }

    fun isOnDock(packageName: String): Boolean {
        return state.layout.dockPackages.contains(packageName)
    }
}
