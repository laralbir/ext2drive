package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.DriveFolder

/**
 * Stateful, non-destructive breadcrumb navigator for browsing Google Drive folders
 * starting at My Drive ("root").
 */
class DriveFolderNavigator {

    private val stack = mutableListOf(ROOT_FOLDER)

    val breadcrumbs: List<DriveFolder>
        get() = stack.toList()

    val currentFolder: DriveFolder
        get() = stack.last()

    val canNavigateUp: Boolean
        get() = stack.size > 1

    val currentDisplayPath: String
        get() = stack.joinToString("/") { it.name }

    fun enterFolder(folder: DriveFolder) {
        if (currentFolder.id == folder.id) return
        stack.add(folder)
    }

    fun navigateUp(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun navigateToBreadcrumb(index: Int) {
        if (index < 0 || index >= stack.size) return
        while (stack.size - 1 > index) {
            stack.removeAt(stack.lastIndex)
        }
    }

    fun resetToRoot() {
        stack.clear()
        stack.add(ROOT_FOLDER)
    }

    fun displayPathForChild(child: DriveFolder): String = "$currentDisplayPath/${child.name}"

    companion object {
        val ROOT_FOLDER = DriveFolder(id = "root", name = "Mi unidad", parentId = null)
    }
}
