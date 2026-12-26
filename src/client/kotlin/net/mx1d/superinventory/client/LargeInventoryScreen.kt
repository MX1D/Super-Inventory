package net.mx1d.superinventory.client

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.platform.cursor.CursorTypes
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.ImageButton
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.components.WidgetSprites
import net.minecraft.client.gui.navigation.ScreenPosition
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen
import net.minecraft.client.gui.screens.inventory.EffectsInInventory
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.Slot
import net.mx1d.superinventory.ExtendedInventory
import net.mx1d.superinventory.LargeInventoryMenu
import net.mx1d.superinventory.LargeInventoryMenu.ExtendedSlot
import net.mx1d.superinventory.SuperInventory
import kotlin.math.roundToInt

private const val SLOT = 18
private const val PADDING = 7
private const val HEADER = 20
private const val GAP = 5
private const val SCROLLBAR = 14
private const val SCROLLBAR_GAP = 4
private const val SCREEN_MARGIN = 4
private const val SCROLLER_WIDTH = 12
private const val SCROLLER_HEIGHT = 15

private const val MAX_COLUMNS = 20
private const val MIN_COLUMNS = 16
private const val MIN_ROWS = 3

// three rows, the gap above the hotbar and the hotbar
private const val PLAYER_HEIGHT = SLOT * 4 + 4
private const val EXTRA_WIDTH = PADDING * 2 + SCROLLBAR_GAP + SCROLLBAR
private const val EXTRA_HEIGHT = HEADER + GAP + PLAYER_HEIGHT + PADDING

private const val SEARCH_WIDTH = 90
private const val SEARCH_HEIGHT = 12

private const val TITLE_COLOR = 0xFFE6E8EE.toInt()
private const val COUNT_COLOR = 0xFF9AA2B5.toInt()

private val WINDOW = SuperInventory.id("window")
private val FIELD = SuperInventory.id("field")
private val SLOT_SPRITE = SuperInventory.id("slot")
private val SCROLLER = SuperInventory.id("scroller")
private val SCROLLER_DISABLED = SuperInventory.id("scroller_disabled")
private val SEARCH = SuperInventory.id("search")
private val ARROW = SuperInventory.id("arrow")
private val SORT = WidgetSprites(SuperInventory.id("sort"), SuperInventory.id("sort_highlighted"))

class LargeInventoryScreen private constructor(
    menu: LargeInventoryMenu,
    private val recipeBook: SideRecipeBook,
    inventory: Inventory,
    title: Component
) : AbstractRecipeBookScreen<LargeInventoryMenu>(menu, recipeBook, inventory, title) {

    constructor(menu: LargeInventoryMenu, inventory: Inventory, title: Component) : this(menu, SideRecipeBook(menu), inventory, title)

    private val effects = EffectsInInventory(this)
    private lateinit var searchBox: EditBox
    private lateinit var sortButton: ImageButton

    private var columns = MAX_COLUMNS
    private var visibleRows = MIN_ROWS
    private var firstRow = 0
    private var scrolling = false

    private var query = ""
    private var shownSlots = menu.extendedSlots

    private val maxFirstRow get() = maxOf(rowsFor(shownSlots.size) - visibleRows, 0)
    private val storageHeight get() = visibleRows * SLOT
    private val scrollbarX get() = PADDING + columns * SLOT + SCROLLBAR_GAP
    private val playerY get() = HEADER + storageHeight + GAP

    // the preview is the first thing to go when there is no room for all columns
    private val showsPreview get() = columns == MAX_COLUMNS
    private val offhandX get() = if (showsPreview) 78 else 28
    private val inventoryX get() = if (showsPreview) 115 else 50
    private val craftingX get() = if (showsPreview) 299 else 219

    override fun init() {
        columns = ((width - EXTRA_WIDTH) / SLOT).coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        visibleRows = ((height - EXTRA_HEIGHT - SCREEN_MARGIN * 2) / SLOT).coerceIn(MIN_ROWS, rowsFor(ExtendedInventory.SIZE))
        imageWidth = columns * SLOT + EXTRA_WIDTH
        imageHeight = storageHeight + EXTRA_HEIGHT
        recipeBook.windowWidth = imageWidth

        super.init()
        // vanilla only checks if there is room for its own window
        widthTooNarrow = recipeBook.narrow

        searchBox = EditBox(font, 0, 0, SEARCH_WIDTH - SEARCH_HEIGHT, SEARCH_HEIGHT - 3, Component.translatable("container.super_inventory.search")).apply {
            setMaxLength(50)
            isBordered = false
            setTextColor(TITLE_COLOR)
            setHint(Component.translatable("container.super_inventory.search").withStyle(EditBox.SEARCH_HINT_STYLE))
            value = query
            setResponder(::search)
        }
        addRenderableWidget(searchBox)

        val sortLabel = Component.translatable("container.super_inventory.sort")
        sortButton = ImageButton(0, 0, SEARCH_HEIGHT, SEARCH_HEIGHT, SORT, {
            minecraft.gameMode?.handleInventoryButtonClick(menu.containerId, LargeInventoryMenu.SORT_BUTTON)
        }, sortLabel)
        sortButton.setTooltip(Tooltip.create(sortLabel))
        addRenderableWidget(sortButton)

        placeWidgets()
        placePlayerSlots()
        scrollTo(firstRow)
    }

    private fun rowsFor(slots: Int) = (slots + columns - 1) / columns

    private fun placeWidgets() {
        sortButton.setPosition(leftPos + imageWidth - PADDING - SEARCH_HEIGHT, topPos + GAP)
        searchBox.setPosition(sortButton.x - GAP - SEARCH_WIDTH + SEARCH_HEIGHT, topPos + GAP + 2)
    }

    private fun Slot.place(x: Int, y: Int) {
        this.x = x
        this.y = y
    }

    private fun placePlayerSlots() {
        // slot positions are those of the item, the sprite around it starts one pixel earlier
        val top = playerY + 1
        menu.armorSlots.forEachIndexed { i, slot -> slot.place(PADDING + 1, top + 2 + i * SLOT) }
        menu.offhandSlot.place(offhandX, top + 2 + 3 * SLOT)
        menu.inventorySlots.forEachIndexed { i, slot -> slot.place(inventoryX + i % 9 * SLOT, top + i / 9 * SLOT) }
        menu.hotbarSlots.forEachIndexed { i, slot -> slot.place(inventoryX + i * SLOT, top + PLAYER_HEIGHT - SLOT) }
        menu.inputGridSlots.forEachIndexed { i, slot -> slot.place(craftingX + i % 2 * SLOT, top + 2 + i / 2 * SLOT) }
        menu.resultSlot.place(craftingX + 58, top + 2 + SLOT / 2)
    }

    private fun scrollTo(row: Int) {
        firstRow = row.coerceIn(0, maxFirstRow)
        menu.extendedSlots.forEach { it.visible = false }
        shownSlots.drop(firstRow * columns).take(visibleRows * columns).forEachIndexed { i, slot ->
            slot.visible = true
            slot.place(PADDING + 1 + i % columns * SLOT, HEADER + 1 + i / columns * SLOT)
        }
    }

    private fun search(text: String) {
        query = text.trim()
        shownSlots = if (query.isEmpty()) menu.extendedSlots else menu.extendedSlots.filter(::matches)
        scrollTo(0)
    }

    private fun matches(slot: ExtendedSlot) = slot.item.hoverName.string.contains(query, ignoreCase = true) && slot.hasItem()

    override fun containerTick() {
        super.containerTick()
        if (query.isEmpty()) return

        // emptied slots stay until the next search, otherwise everything would move under the mouse
        val found = menu.extendedSlots.filter { matches(it) || !it.hasItem() && it in shownSlots }
        if (found != shownSlots) {
            shownSlots = found
            scrollTo(firstRow)
        }
    }

    override fun getRecipeBookButtonPosition() =
        ScreenPosition(leftPos + craftingX - 1, topPos + playerY + PLAYER_HEIGHT - SLOT - 4)

    override fun onRecipeBookButtonClick() = placeWidgets()

    override fun isBiggerResultSlot() = false

    override fun showsActiveEffects() = effects.canSeeEffects()

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        effects.extractRenderState(graphics, mouseX, mouseY)
        super.extractRenderState(graphics, mouseX, mouseY, delta)
    }

    override fun extractBackground(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        super.extractBackground(graphics, mouseX, mouseY, delta)
        if (recipeBook.replacesWindow) return

        fun sprite(sprite: Identifier, x: Int, y: Int, width: Int, height: Int) =
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, leftPos + x, topPos + y, width, height)

        sprite(WINDOW, 0, 0, imageWidth, imageHeight)

        val searchX = searchBox.x - leftPos - SEARCH_HEIGHT
        sprite(FIELD, searchX, GAP, SEARCH_WIDTH, SEARCH_HEIGHT)
        sprite(SEARCH, searchX + 1, GAP + 1, 10, 10)

        sprite(FIELD, PADDING, HEADER, columns * SLOT, storageHeight)
        menu.slots.filter { it.isActive }.forEach { sprite(SLOT_SPRITE, it.x - 1, it.y - 1, SLOT, SLOT) }

        sprite(FIELD, scrollbarX, HEADER, SCROLLBAR, storageHeight)
        val canScroll = maxFirstRow > 0
        val scrollerY = if (canScroll) (storageHeight - 2 - SCROLLER_HEIGHT) * firstRow / maxFirstRow else 0
        sprite(if (canScroll) SCROLLER else SCROLLER_DISABLED, scrollbarX + 1, HEADER + 1 + scrollerY, SCROLLER_WIDTH, SCROLLER_HEIGHT)
        if (canScroll && isOverScrollbar(mouseX.toDouble(), mouseY.toDouble())) {
            graphics.requestCursor(if (scrolling) CursorTypes.RESIZE_NS else CursorTypes.POINTING_HAND)
        }

        sprite(ARROW, craftingX + 40, playerY + 2 + SLOT - 5, 14, 10)

        if (showsPreview) {
            sprite(FIELD, 27, playerY + 2, 48, SLOT * 4)
            InventoryScreen.extractEntityInInventoryFollowsMouse(
                graphics,
                leftPos + 28, topPos + playerY + 3, leftPos + 74, topPos + playerY + 1 + SLOT * 4,
                30, 0.0625f, mouseX.toFloat(), mouseY.toFloat(), minecraft.player ?: return
            )
        }
    }

    override fun extractLabels(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        val used = menu.extendedSlots.count { it.hasItem() }
        graphics.text(font, title, PADDING + 1, GAP + 2, TITLE_COLOR, false)
        graphics.text(font, "$used/${ExtendedInventory.SIZE}", PADDING + 1 + font.width(title) + GAP, GAP + 2, COUNT_COLOR, false)
    }

    private fun isOverScrollbar(mouseX: Double, mouseY: Double) =
        !recipeBook.covers(mouseX, mouseY) &&
            mouseX - leftPos >= scrollbarX && mouseX - leftPos < scrollbarX + SCROLLBAR &&
            mouseY - topPos >= HEADER && mouseY - topPos < HEADER + storageHeight

    private fun dragScroller(mouseY: Double) {
        val track = storageHeight - 2 - SCROLLER_HEIGHT
        val position = (mouseY - topPos - HEADER - 1 - SCROLLER_HEIGHT / 2.0) / track
        scrollTo((position * maxFirstRow).roundToInt())
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (!searchBox.isMouseOver(event.x(), event.y())) focused = null
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && maxFirstRow > 0 && isOverScrollbar(event.x(), event.y())) {
            scrolling = true
            dragScroller(event.y())
            return true
        }
        return super.mouseClicked(event, doubleClick)
    }

    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        if (!scrolling) return super.mouseDragged(event, dx, dy)
        dragScroller(event.y())
        return true
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        if (!scrolling) return super.mouseReleased(event)
        scrolling = false
        return true
    }

    override fun mouseScrolled(x: Double, y: Double, scrollX: Double, scrollY: Double): Boolean {
        if (super.mouseScrolled(x, y, scrollX, scrollY)) return true
        if (scrollY == 0.0 || recipeBook.covers(x, y)) return false
        scrollTo(firstRow - scrollY.roundToInt().let { if (it == 0) scrollY.compareTo(0.0) else it })
        return true
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        // typing an e or a number must not close the screen or swap items
        if (searchBox.isFocused && !event.isEscape) {
            searchBox.keyPressed(event)
            return true
        }
        return super.keyPressed(event)
    }

    override fun isInputCaptured() = super.isInputCaptured() || searchBox.capturesInput()

    // slots under the recipe book can't be hovered or clicked
    override fun isHovering(left: Int, top: Int, width: Int, height: Int, mouseX: Double, mouseY: Double) =
        !recipeBook.covers(mouseX, mouseY) && super.isHovering(left, top, width, height, mouseX, mouseY)

    override fun hasClickedOutside(mouseX: Double, mouseY: Double, left: Int, top: Int) =
        !recipeBook.covers(mouseX, mouseY) && super.hasClickedOutside(mouseX, mouseY, left, top)
}
