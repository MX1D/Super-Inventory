package net.mx1d.superinventory.test

import net.fabricmc.fabric.api.gametest.v1.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.GameType
import net.mx1d.superinventory.ExtendedInventory
import net.mx1d.superinventory.LargeInventoryMenu
import net.mx1d.superinventory.SuperInventory
import kotlin.random.Random

class LargeInventoryMenuTest {

    @GameTest
    fun onlyOpensFromTheNormalInventory(helper: GameTestHelper) {
        val player = helper.join()
        player.setGameMode(GameType.SPECTATOR)
        SuperInventory.openInventory(player)
        helper.assertTrue(player.containerMenu === player.inventoryMenu, "spectators can't open it")

        player.setGameMode(GameType.SURVIVAL)
        val menu = player.openLargeInventory()
        SuperInventory.openInventory(player)
        helper.assertTrue(player.containerMenu === menu, "a second request should do nothing")
        player.leave()
        helper.succeed()
    }

    @GameTest
    fun shiftClickMovesBothWays(helper: GameTestHelper) {
        val player = helper.join()
        player.inventory.setItem(9, ItemStack(Items.DIRT, 64))
        player.inventory.setItem(0, ItemStack(Items.IRON_HELMET))
        player.inventory.setItem(1, ItemStack(Items.SHIELD))
        val menu = player.openLargeInventory()

        menu.shiftClick(player, menu.inventorySlots[0].index)
        helper.assertValueEqual(player.extended.getItem(0).count, 64, "dirt in the extra slots")
        menu.shiftClick(player, menu.extendedSlots[0].index)
        helper.assertValueEqual(player.inventory.getItem(9).count, 64, "dirt in the inventory")

        menu.shiftClick(player, menu.hotbarSlots[0].index)
        menu.shiftClick(player, menu.hotbarSlots[1].index)
        helper.assertTrue(menu.armorSlots[0].item.`is`(Items.IRON_HELMET), "the helmet should be put on")
        helper.assertTrue(menu.offhandSlot.item.`is`(Items.SHIELD), "the shield should be in the offhand")
        player.leave()
        helper.succeed()
    }

    @GameTest
    fun craftingWorksWithAFullInventory(helper: GameTestHelper) {
        val player = helper.join()
        player.fillInventory(Items.DIRT)
        val menu = player.openLargeInventory()
        menu.inputGridSlots[0].set(ItemStack(Items.OAK_LOG, 10))
        helper.assertValueEqual(menu.resultSlot.item.count, 4, "planks in the result slot")

        menu.shiftClick(player, menu.resultSlot.index)
        helper.assertValueEqual(player.extended.countItem(Items.OAK_PLANKS), 40, "crafted planks")

        menu.inputGridSlots[0].set(ItemStack(Items.OAK_LOG, 10))
        player.closeContainer()
        helper.assertValueEqual(player.extended.countItem(Items.OAK_LOG), 10, "logs back from the grid")
        helper.assertTrue(player.drops().isEmpty(), "nothing should drop")
        player.leave()
        helper.succeed()
    }

    @GameTest
    fun sortButtonOnlySortsExtraSlots(helper: GameTestHelper) {
        val player = helper.join()
        player.inventory.setItem(20, ItemStack(Items.DIRT, 5))
        player.extended.setItem(200, ItemStack(Items.DIRT, 5))
        val menu = player.openLargeInventory()

        helper.assertTrue(!menu.clickMenuButton(player, 99), "unknown buttons should be ignored")
        helper.assertTrue(menu.clickMenuButton(player, LargeInventoryMenu.SORT_BUTTON), "sort should be accepted")
        helper.assertValueEqual(player.extended.getItem(0).count, 5, "sorted dirt")
        helper.assertValueEqual(player.inventory.getItem(20).count, 5, "dirt in the inventory")
        player.leave()
        helper.succeed()
    }

    // clicks around like mad, whatever happens the amount of every item has to stay the same
    @GameTest(maxTicks = 200)
    fun randomClicksNeverLoseOrDuplicateItems(helper: GameTestHelper) {
        repeat(20) { seed ->
            val random = Random(seed)
            val player = helper.join()
            val items = listOf(Items.DIRT, Items.APPLE, Items.EGG, Items.ENDER_PEARL)
            repeat(random.nextInt(ExtendedInventory.SIZE + 1)) {
                val item = items.random(random)
                player.extended.setItem(it, ItemStack(item, random.nextInt(item.defaultMaxStackSize) + 1))
            }
            repeat(36) {
                val item = items.random(random)
                if (random.nextInt(4) > 0) player.inventory.setItem(it, ItemStack(item, random.nextInt(item.defaultMaxStackSize) + 1))
            }
            listOf(Items.SHIELD, Items.IRON_HELMET, Items.DIAMOND_BOOTS, Items.CARVED_PUMPKIN).forEachIndexed { i, item ->
                player.inventory.setItem(i, ItemStack(item, minOf(3, item.defaultMaxStackSize)))
            }

            var menu = player.openLargeInventory()
            val before = player.countItems()
            repeat(500) { step ->
                val action = menu.randomClick(player, random)
                if (random.nextInt(50) == 0) {
                    player.closeContainer()
                    menu = player.openLargeInventory()
                }
                helper.assertValueEqual(player.countItems(), before, "items after $action, seed $seed, step $step")
            }
            player.leave()
        }
        helper.succeed()
    }

    private fun LargeInventoryMenu.shiftClick(player: ServerPlayer, slot: Int) =
        clicked(slot, 0, ContainerInput.QUICK_MOVE, player)

    private fun LargeInventoryMenu.randomClick(player: ServerPlayer, random: Random): String {
        // the few normal slots are more interesting than the 300 extra ones
        val slot = if (random.nextBoolean()) random.nextInt(extendedSlots.first().index) else random.nextInt(slots.size)
        val button = random.nextInt(2)
        when (val input = listOf(
            ContainerInput.PICKUP, ContainerInput.PICKUP, ContainerInput.QUICK_MOVE, ContainerInput.SWAP,
            ContainerInput.THROW, ContainerInput.PICKUP_ALL, ContainerInput.QUICK_CRAFT, ContainerInput.CLONE
        ).random(random)) {
            ContainerInput.QUICK_CRAFT -> {
                clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, button), input, player)
                repeat(random.nextInt(1, 6)) { clicked(random.nextInt(slots.size), AbstractContainerMenu.getQuickcraftMask(1, button), input, player) }
                clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, button), input, player)
                return "drag"
            }
            ContainerInput.SWAP -> clicked(slot, (0..8).plus(40).random(random), input, player)
            ContainerInput.PICKUP -> clicked(if (random.nextInt(30) == 0) -999 else slot, button, input, player)
            else -> clicked(slot, button, input, player)
        }
        if (random.nextInt(40) == 0) clickMenuButton(player, LargeInventoryMenu.SORT_BUTTON)
        return "clicking slot $slot"
    }
}
