package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.DriveFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveFolderNavigatorTest {

    @Test
    fun `starts at root Mi unidad with cannot navigate up`() {
        val nav = DriveFolderNavigator()

        assertEquals(DriveFolderNavigator.ROOT_FOLDER, nav.currentFolder)
        assertFalse(nav.canNavigateUp)
        assertEquals("Mi unidad", nav.currentDisplayPath)
        assertEquals(listOf(DriveFolderNavigator.ROOT_FOLDER), nav.breadcrumbs)
    }

    @Test
    fun `entering nested folders builds breadcrumbs and full display path`() {
        val nav = DriveFolderNavigator()
        val fotos = DriveFolder("f_fotos", "Fotos", "root")
        val y2026 = DriveFolder("f_2026", "2026", "f_fotos")

        nav.enterFolder(fotos)
        assertEquals(fotos, nav.currentFolder)
        assertTrue(nav.canNavigateUp)
        assertEquals("Mi unidad/Fotos", nav.currentDisplayPath)

        nav.enterFolder(y2026)
        assertEquals(y2026, nav.currentFolder)
        assertEquals("Mi unidad/Fotos/2026", nav.currentDisplayPath)
        assertEquals(3, nav.breadcrumbs.size)

        // Consecutive duplicate enter is a safe no-op
        nav.enterFolder(y2026)
        assertEquals(3, nav.breadcrumbs.size)
    }

    @Test
    fun `navigateUp and navigateToBreadcrumb rewind path cleanly without removing root`() {
        val nav = DriveFolderNavigator()
        val fotos = DriveFolder("f_fotos", "Fotos", "root")
        val y2026 = DriveFolder("f_2026", "2026", "f_fotos")
        val nikon = DriveFolder("f_nikon", "Nikon", "f_2026")

        nav.enterFolder(fotos)
        nav.enterFolder(y2026)
        nav.enterFolder(nikon)

        assertTrue(nav.navigateUp())
        assertEquals(y2026, nav.currentFolder)
        assertEquals("Mi unidad/Fotos/2026", nav.currentDisplayPath)

        nav.navigateToBreadcrumb(1)
        assertEquals(fotos, nav.currentFolder)
        assertEquals("Mi unidad/Fotos", nav.currentDisplayPath)

        assertTrue(nav.navigateUp())
        assertEquals(DriveFolderNavigator.ROOT_FOLDER, nav.currentFolder)
        assertFalse(nav.canNavigateUp)

        // Extra navigateUp at root is a no-op
        assertFalse(nav.navigateUp())
        assertEquals("Mi unidad", nav.currentDisplayPath)
    }

    @Test
    fun `displayPathForChild formats child path and resetToRoot restores initial state`() {
        val nav = DriveFolderNavigator()
        val viajes = DriveFolder("f_viajes", "Viajes", "root")
        assertEquals("Mi unidad/Viajes", nav.displayPathForChild(viajes))

        val fotos = DriveFolder("f_fotos", "Fotos", "root")
        nav.enterFolder(fotos)
        val raw = DriveFolder("f_raw", "RAW", "f_fotos")
        assertEquals("Mi unidad/Fotos/RAW", nav.displayPathForChild(raw))

        nav.resetToRoot()
        assertEquals(listOf(DriveFolderNavigator.ROOT_FOLDER), nav.breadcrumbs)
        assertEquals("Mi unidad", nav.currentDisplayPath)
    }
}
