package com.coderGtm.yantra.gui.desktop.controller

import com.coderGtm.yantra.gui.desktop.model.HomeItem
import com.coderGtm.yantra.gui.desktop.model.HomePage
import com.coderGtm.yantra.gui.desktop.repository.HomeRepository
import com.coderGtm.yantra.ui.screens.gui.NativeGuiState

class HomeLayoutController(
    private val repository: HomeRepository,
    private val state: NativeGuiState
) {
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
        
        val clampedCol = column.coerceIn(0, (maxColumns - 1).coerceAtLeast(0))
        val clampedRow = row.coerceIn(0, (maxRows - 1).coerceAtLeast(0))
        val existingOnTargetPage = pages[pageIndex].items.firstOrNull { it.packageName == packageName }

        // Remove packageName from anywhere in home layout to prevent duplicates
        val cleanedPages = pages.map { page ->
            page.copy(items = page.items.filter { it.packageName != packageName })
        }.toMutableList()
        
        val targetPage = cleanedPages[pageIndex]
        val items = targetPage.items.toMutableList()
        
        // Handle occupied target cell (swap if already on this page, else relocate to empty spot)
        val occupyingIndex = items.indexOfFirst { it.column == clampedCol && it.row == clampedRow }
        if (occupyingIndex != -1) {
            val occupant = items[occupyingIndex]
            val emptySpot = if (existingOnTargetPage == null) {
                findFirstEmptySpot(items, maxColumns, maxRows)
            } else {
                null
            }
            items.removeAt(occupyingIndex)
            if (existingOnTargetPage != null) {
                items.add(HomeItem(occupant.packageName, existingOnTargetPage.column, existingOnTargetPage.row))
            } else if (emptySpot != null) {
                items.add(HomeItem(occupant.packageName, emptySpot.first, emptySpot.second))
            } else {
                val nextPageIndex = pageIndex + 1
                while (cleanedPages.size <= nextPageIndex) {
                    cleanedPages.add(HomePage(cleanedPages.size))
                }
                val nextPage = cleanedPages[nextPageIndex]
                val nextItems = nextPage.items.toMutableList()
                val nextSpot = findFirstEmptySpot(nextItems, maxColumns, maxRows) ?: Pair(0, 0)
                nextItems.add(HomeItem(occupant.packageName, nextSpot.first, nextSpot.second))
                cleanedPages[nextPageIndex] = nextPage.copy(items = nextItems)
            }
        }
        
        items.add(HomeItem(packageName, clampedCol, clampedRow))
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
        maxRows: Int = 4
    ): Pair<Int, Int>? {
        for (r in 0 until maxRows) {
            for (c in 0 until maxColumns) {
                if (items.none { it.column == c && it.row == r }) {
                    return Pair(c, r)
                }
            }
        }
        return null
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
