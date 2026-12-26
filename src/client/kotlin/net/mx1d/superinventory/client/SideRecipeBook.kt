package net.mx1d.superinventory.client

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.recipebook.CraftingRecipeBookComponent
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent
import net.mx1d.superinventory.LargeInventoryMenu

private const val TABS_WIDTH = 30
private const val GAP = 4
private const val BOOK_WIDTH = TABS_WIDTH + RecipeBookComponent.IMAGE_WIDTH + GAP

// how far vanilla moves the book to the left of the middle when the screen is wide enough
private const val VANILLA_OFFSET = 86

// vanilla places the book for a window that is 176 wide, this one keeps it left of any window.
// if they do not fit next to each other, the book is shown instead of the window
class SideRecipeBook(menu: LargeInventoryMenu) : CraftingRecipeBookComponent(menu) {
    var windowWidth = 0
    var narrow = false
        private set

    val replacesWindow get() = isVisible && narrow

    private var openWhileNarrow = false
    private var left = 0
    private var top = 0

    override fun init(width: Int, height: Int, minecraft: Minecraft, widthTooNarrow: Boolean) {
        narrow = width < BOOK_WIDTH + windowWidth
        if (!narrow) openWhileNarrow = false
        left = if (narrow) (width - IMAGE_WIDTH) / 2 else windowLeft(width) - GAP - IMAGE_WIDTH
        top = (height - IMAGE_HEIGHT) / 2
        // the book centers itself in the width it gets, so this is the width that puts it at left
        val offset = if (narrow) 0 else VANILLA_OFFSET
        super.init((left + offset) * 2 + IMAGE_WIDTH, height, minecraft, narrow)
    }

    // the inventory should always open with its slots, even if the book was left open somewhere else
    override fun isVisibleAccordingToBookData() = if (narrow) openWhileNarrow else super.isVisibleAccordingToBookData()

    override fun setVisible(visible: Boolean) {
        val book = minecraft.player?.recipeBook
        if (!narrow || book == null) return super.setVisible(visible)

        // vanilla saves this for the crafting table too, so the old setting is put back
        val saved = book.isOpen(menu.recipeBookType)
        openWhileNarrow = visible
        super.setVisible(visible)
        book.setOpen(menu.recipeBookType, saved)
        sendUpdateSettings()
    }

    override fun updateScreenPosition(width: Int, imageWidth: Int): Int =
        if (isVisible && !narrow) windowLeft(width) else (width - imageWidth) / 2

    private fun windowLeft(width: Int) = BOOK_WIDTH + (width - BOOK_WIDTH - windowWidth) / 2

    fun covers(x: Double, y: Double) =
        replacesWindow || isVisible && x >= left - TABS_WIDTH && x < left + IMAGE_WIDTH && y >= top && y < top + IMAGE_HEIGHT
}
