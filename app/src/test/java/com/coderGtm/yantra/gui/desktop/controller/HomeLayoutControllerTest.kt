package com.coderGtm.yantra.gui.desktop.controller

import com.coderGtm.yantra.gui.desktop.model.HomeItem
import com.coderGtm.yantra.gui.desktop.model.HomeLayout
import com.coderGtm.yantra.gui.desktop.model.HomePage
import com.coderGtm.yantra.gui.desktop.repository.HomeRepository
import com.coderGtm.yantra.ui.screens.gui.NativeGuiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock

class HomeLayoutControllerTest {

    private val repository: HomeRepository = mock()

    @Test
    fun addToHome_respectsGridBoundsAndStopsWhenFull() {
        val items = (0 until 4).flatMap { r ->
            (0 until 4).map { c -> HomeItem("pkg.$r.$c", c, r) }
        }
        val state = NativeGuiState(HomeLayout(pages = listOf(HomePage(0, items))))
        val controller = HomeLayoutController(repository, state)

        controller.addToHome("pkg.extra", pageIndex = 0, maxColumns = 4, maxRows = 4)

        assertEquals(16, state.layout.pages[0].items.size)
        assertFalse(controller.isOnHome("pkg.extra"))
    }

    @Test
    fun addOrMoveToHome_swapsItemsOnSamePageAndRemovesCrossPageDuplicates() {
        val page0 = HomePage(0, listOf(HomeItem("pkg.a", 0, 0), HomeItem("pkg.b", 1, 0)))
        val page1 = HomePage(1, listOf(HomeItem("pkg.c", 0, 0)))
        val state = NativeGuiState(HomeLayout(pages = listOf(page0, page1)))
        val controller = HomeLayoutController(repository, state)

        controller.addOrMoveToHome("pkg.a", pageIndex = 0, column = 1, row = 0, maxColumns = 4, maxRows = 4)

        val updatedPage0 = state.layout.pages[0].items
        assertEquals(HomeItem("pkg.a", 1, 0), updatedPage0.first { it.packageName == "pkg.a" })
        assertEquals(HomeItem("pkg.b", 0, 0), updatedPage0.first { it.packageName == "pkg.b" })

        controller.addOrMoveToHome("pkg.c", pageIndex = 0, column = 1, row = 0, maxColumns = 4, maxRows = 4)
        assertFalse(state.layout.pages[1].items.any { it.packageName == "pkg.c" })
        assertEquals(HomeItem("pkg.c", 1, 0), state.layout.pages[0].items.first { it.packageName == "pkg.c" })
        assertTrue(state.layout.pages[0].items.any { it.packageName == "pkg.a" && it.column in 0..3 && it.row in 0..3 })
    }

    @Test
    fun addOrMoveToHome_overflowsDisplacedOccupantToNextPageWhenCurrentPageFull() {
        val items = (0 until 4).flatMap { r ->
            (0 until 4).map { c -> HomeItem("pkg.$r.$c", c, r) }
        }
        val state = NativeGuiState(HomeLayout(pages = listOf(HomePage(0, items))))
        val controller = HomeLayoutController(repository, state)

        controller.addOrMoveToHome("pkg.new", pageIndex = 0, column = 0, row = 0, maxColumns = 4, maxRows = 4)

        assertEquals(16, state.layout.pages[0].items.size)
        assertEquals(HomeItem("pkg.new", 0, 0), state.layout.pages[0].items.first { it.packageName == "pkg.new" })
        assertEquals(listOf(HomeItem("pkg.0.0", 0, 0)), state.layout.pages[1].items)
    }

    @Test
    fun addToDock_respectsMaxCapacityAndRemoveWorks() {
        val state = NativeGuiState(HomeLayout())
        val controller = HomeLayoutController(repository, state)

        for (i in 1..10) {
            controller.addToDock("pkg.$i")
        }
        assertEquals(8, state.layout.dockPackages.size)
        assertTrue(controller.isOnDock("pkg.8"))
        assertFalse(controller.isOnDock("pkg.9"))

        controller.removeFromDock("pkg.1")
        assertFalse(controller.isOnDock("pkg.1"))
    }

    @Test
    fun addWidgetToHome_findsNonOverlappingMultiCellSpot() {
        val page0 = HomePage(0, listOf(HomeItem("pkg.a", 0, 0), HomeItem("pkg.b", 1, 0)))
        val state = NativeGuiState(HomeLayout(pages = listOf(page0)))
        val controller = HomeLayoutController(repository, state)

        val added = controller.addWidgetToHome(
            pluginId = "clock.pack",
            extensionId = "clock",
            pageIndex = 0,
            colSpan = 2,
            rowSpan = 1,
            maxColumns = 4,
            maxRows = 4
        )
        assertTrue(added)
        val widget = state.layout.pages[0].items.first { it.itemType == "widget" }
        assertEquals(2, widget.column)
        assertEquals(0, widget.row)
        assertEquals(2, widget.colSpan)
        assertEquals(1, widget.rowSpan)
    }
}
