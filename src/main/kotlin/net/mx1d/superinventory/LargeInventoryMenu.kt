package net.mx1d.superinventory

import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerLevel
import net.minecraft.util.Prediction
import net.minecraft.world.Container
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractCraftingMenu
import net.minecraft.world.inventory.ArmorSlot
import net.minecraft.world.inventory.CraftingMenu
import net.minecraft.world.inventory.InventoryMenu
import net.minecraft.world.inventory.RecipeBookType
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack

// the first 46 slots are in the same order as in the vanilla inventory menu
class LargeInventoryMenu(
    containerId: Int,
    private val inventory: Inventory,
    private val extendedInventory: ExtendedInventory = ExtendedInventory()
) : AbstractCraftingMenu(SuperInventory.LARGE_INVENTORY_MENU, containerId, 2, 2) {

    val armorSlots: List<Slot>
    val inventorySlots: List<Slot>
    val hotbarSlots: List<Slot>
    val offhandSlot: Slot
    val extendedSlots: List<ExtendedSlot>
    val craftingGrid: Container get() = craftSlots

    // every slot starts at 0, 0 because the screen decides where they go
    init {
        addResultSlot(inventory.player, 0, 0)
        addCraftingGridSlots(0, 0)
        armorSlots = ARMOR.mapIndexed { i, (slot, icon) ->
            addSlot(ArmorSlot(inventory, inventory.player, slot, HELMET_INDEX - i, 0, 0, icon))
        }
        inventorySlots = (9 until Inventory.INVENTORY_SIZE).map { addSlot(Slot(inventory, it, 0, 0)) }
        hotbarSlots = (0 until 9).map { addSlot(Slot(inventory, it, 0, 0)) }
        offhandSlot = addSlot(OffhandSlot(inventory))
        extendedSlots = (0 until ExtendedInventory.SIZE).map { ExtendedSlot(extendedInventory, it).also(::addSlot) }
    }

    override fun slotsChanged(container: Container) {
        val level = inventory.player.level() as? ServerLevel ?: return
        CraftingMenu.slotChangedCraftingGrid(this, level, inventory.player, craftSlots, resultSlots, null)
    }

    override fun removed(player: Player) {
        super.removed(player)
        resultSlots.clearContent()
        if (!player.level().isClientSide) clearContainer(player, craftSlots)
    }

    override fun clickMenuButton(player: Player, buttonId: Int): Boolean {
        if (buttonId != SORT_BUTTON) return false
        extendedInventory.sort()
        // one packet for everything instead of one for every changed slot
        sendAllDataToRemote()
        return true
    }

    override fun quickMoveStack(player: Player, slotIndex: Int): ItemStack {
        val slot = slots[slotIndex]
        if (!slot.hasItem()) return ItemStack.EMPTY

        val stack = slot.item
        val original = stack.copy()
        val moved = when (slot) {
            resultSlot, in inputGridSlots, in armorSlots -> move(stack, inventorySlots, hotbarSlots, extendedSlots)
            in extendedSlots -> move(stack, inventorySlots, hotbarSlots)
            else -> move(stack, equipmentFor(player, original), extendedSlots)
        }
        if (!moved) return ItemStack.EMPTY

        if (slot == resultSlot) slot.onQuickCraft(stack, original)
        if (stack.isEmpty) slot.setByPlayer(ItemStack.EMPTY, original) else slot.setChanged()
        slot.onTake(player, stack)
        if (slot == resultSlot) player.drop(stack, false, Prediction.PREDICTED)
        return original
    }

    // fills the groups one after another, each has to be a range of neighbouring slots
    private fun move(stack: ItemStack, vararg groups: List<Slot>): Boolean = groups.filter { it.isNotEmpty() }
        .count { moveItemStackTo(stack, it.first().index, it.last().index + 1, false) } > 0

    private fun equipmentFor(player: Player, stack: ItemStack): List<Slot> {
        val equipmentSlot = player.getEquipmentSlotForItem(stack)
        val slot = if (equipmentSlot == EquipmentSlot.OFFHAND) offhandSlot
            else armorSlots.getOrNull(ARMOR.indexOfFirst { it.first == equipmentSlot })
        return listOfNotNull(slot?.takeIf { !it.hasItem() })
    }

    override fun canTakeItemForPickAll(carried: ItemStack, target: Slot) =
        target.container !== resultSlots && super.canTakeItemForPickAll(carried, target)

    override fun stillValid(player: Player) = true

    override fun getResultSlot(): Slot = slots[0]

    override fun getInputGridSlots(): List<Slot> = slots.subList(1, 5)

    override fun getRecipeBookType() = RecipeBookType.CRAFTING

    override fun owner(): Player = inventory.player

    class ExtendedSlot(container: Container, index: Int) : Slot(container, index, 0, 0) {
        // only changed by the screen, for rows that are scrolled or filtered away
        var visible = true

        override fun isActive() = visible
    }

    private class OffhandSlot(private val inventory: Inventory) : Slot(inventory, Inventory.SLOT_OFFHAND, 0, 0) {
        override fun setByPlayer(stack: ItemStack, previous: ItemStack) {
            inventory.player.onEquipItem(EquipmentSlot.OFFHAND, previous, stack)
            super.setByPlayer(stack, previous)
        }

        override fun getNoItemIcon(): Identifier = InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD
    }

    companion object {
        const val SORT_BUTTON = 0

        private const val HELMET_INDEX = 39
        private val ARMOR = listOf(
            EquipmentSlot.HEAD to InventoryMenu.EMPTY_ARMOR_SLOT_HELMET,
            EquipmentSlot.CHEST to InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE,
            EquipmentSlot.LEGS to InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS,
            EquipmentSlot.FEET to InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS
        )
    }
}
