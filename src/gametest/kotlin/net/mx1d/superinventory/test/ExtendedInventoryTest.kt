package net.mx1d.superinventory.test

import com.mojang.serialization.JsonOps
import net.fabricmc.fabric.api.gametest.v1.GameTest
import net.minecraft.core.registries.Registries
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.util.ProblemReporter
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.enchantment.Enchantments
import net.minecraft.world.level.Level
import net.minecraft.world.level.gamerules.GameRules
import net.minecraft.world.level.portal.TeleportTransition
import net.minecraft.world.level.storage.TagValueInput
import net.minecraft.world.phys.Vec3
import net.mx1d.superinventory.ExtendedInventory

class ExtendedInventoryTest {

    @GameTest
    fun everySlotSurvivesARelog(helper: GameTestHelper) {
        val player = helper.join()
        for (slot in 0 until ExtendedInventory.SIZE) player.extended.setItem(slot, ItemStack(Items.DIRT, slot % 64 + 1))
        player.leave()

        val server = helper.level.server
        val saved = server.playerList.loadPlayerData(player.nameAndId()).orElseThrow()
        val rejoined = helper.join(player.gameProfile)
        rejoined.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), saved))

        for (slot in 0 until ExtendedInventory.SIZE) {
            helper.assertValueEqual(rejoined.extended.getItem(slot).count, slot % 64 + 1, "count in slot $slot")
        }
        rejoined.leave()
        helper.succeed()
    }

    @GameTest
    fun unknownItemOnlyLosesItsOwnSlot(helper: GameTestHelper) {
        val ops = helper.level.registryAccess().createSerializationContext(JsonOps.INSTANCE)
        val inventory = ExtendedInventory().apply {
            setItem(0, ItemStack(Items.DIRT, 3))
            setItem(1, ItemStack(Items.APPLE))
            setItem(299, ItemStack(Items.EGG, 16))
        }
        val json = ExtendedInventory.CODEC.encodeStart(ops, inventory).orThrow
        json.asJsonArray[1].asJsonObject["item"].asJsonObject.addProperty("id", "removed_mod:item")

        val loaded = ExtendedInventory.CODEC.parse(ops, json).orThrow
        helper.assertValueEqual(loaded.getItem(0).count, 3, "dirt")
        helper.assertTrue(loaded.getItem(1).isEmpty, "the unknown item should be gone")
        helper.assertValueEqual(loaded.getItem(299).count, 16, "eggs")
        helper.succeed()
    }

    @GameTest
    fun unsaveableItemOnlyLosesItsOwnSlot(helper: GameTestHelper) {
        val ops = helper.level.registryAccess().createSerializationContext(JsonOps.INSTANCE)
        val inventory = ExtendedInventory().apply {
            setItem(0, ItemStack(Items.DIRT, 3))
            // more than the item codec allows
            items[1] = ItemStack(Items.APPLE, 1000)
            setItem(299, ItemStack(Items.EGG, 16))
        }
        val loaded = ExtendedInventory.CODEC.parse(ops, ExtendedInventory.CODEC.encodeStart(ops, inventory).orThrow).orThrow
        helper.assertValueEqual(loaded.getItem(0).count, 3, "dirt")
        helper.assertTrue(loaded.getItem(1).isEmpty, "the oversized stack should be gone")
        helper.assertValueEqual(loaded.getItem(299).count, 16, "eggs")
        helper.succeed()
    }

    @GameTest
    fun pickupOverflowsIntoExtraSlots(helper: GameTestHelper) {
        val player = helper.join()
        player.fillInventory(Items.DIRT)
        val item = ItemEntity(helper.level, player.x, player.y, player.z, ItemStack(Items.APPLE, 40)).apply { setNoPickUpDelay() }
        helper.level.addFreshEntity(item)
        item.playerTouch(player)

        helper.assertTrue(item.isRemoved, "the item should be picked up")
        helper.assertValueEqual(player.extended.getItem(0).count, 40, "apples")

        // a partial fit has to return false, otherwise the caller throws the rest away
        for (slot in 1 until ExtendedInventory.SIZE) player.extended.setItem(slot, ItemStack(Items.DIRT, 64))
        val reward = ItemStack(Items.APPLE, 40)
        helper.assertTrue(!player.inventory.add(reward), "a partial fit should return false")
        helper.assertValueEqual(reward.count, 16, "apples that did not fit")
        player.extended.setItem(0, ItemStack(Items.APPLE, 40))

        // full everywhere, the rest stays on the ground
        val second = ItemEntity(helper.level, player.x, player.y, player.z, ItemStack(Items.APPLE, 40)).apply { setNoPickUpDelay() }
        helper.level.addFreshEntity(second)
        second.playerTouch(player)
        helper.assertTrue(!player.inventory.add(ItemStack(Items.APPLE, 40)), "a full inventory should not accept more")
        helper.assertValueEqual(player.extended.getItem(0).count, 64, "apples in a full inventory")
        helper.assertValueEqual(second.item.count, 16, "apples on the ground")
        player.leave()
        helper.succeed()
    }

    @GameTest
    fun deathDropsEverythingOnce(helper: GameTestHelper) {
        val player = helper.join()
        player.fillInventory(Items.DIRT)
        for (slot in 0 until ExtendedInventory.SIZE) player.extended.setItem(slot, ItemStack(Items.COBBLESTONE, 64))
        val vanishing = helper.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.VANISHING_CURSE)
        player.extended.setItem(7, ItemStack(Items.DIAMOND_SWORD).apply { enchant(vanishing, 1) })
        val menu = player.openLargeInventory()
        menu.inputGridSlots[0].set(ItemStack(Items.APPLE, 5))
        menu.carried = ItemStack(Items.EGG, 9)

        val before = player.countItems()
        player.kill(helper.level)
        helper.assertTrue(player.extended.isEmpty, "the extra slots should be empty after dying")
        helper.assertValueEqual(player.countItems(), before - Items.DIAMOND_SWORD, "items after dying")

        val respawned = helper.level.server.playerList.respawn(player, false, Entity.RemovalReason.KILLED)
        helper.assertTrue(respawned.extended.isEmpty, "nothing should come back after respawning")
        player.drops().forEach { it.discard() }
        respawned.leave()
        helper.succeed()
    }

    @GameTest
    fun keepInventoryKeepsEverything(helper: GameTestHelper) {
        val player = helper.join()
        player.extended.setItem(299, ItemStack(Items.DIAMOND, 12))
        val menu = player.openLargeInventory()
        menu.carried = ItemStack(Items.EGG, 9)

        val server = helper.level.server
        val rules = helper.level.gameRules
        rules.set(GameRules.KEEP_INVENTORY, true, server)
        val respawned = try {
            player.kill(helper.level)
            helper.assertTrue(player.drops().isEmpty(), "nothing should drop")
            server.playerList.respawn(player, false, Entity.RemovalReason.KILLED)
        } finally {
            rules.set(GameRules.KEEP_INVENTORY, false, server)
        }
        helper.assertValueEqual(respawned.extended.getItem(299).count, 12, "diamonds")
        helper.assertValueEqual(respawned.inventory.countItem(Items.EGG), 9, "eggs from the cursor")
        respawned.leave()
        helper.succeed()
    }

    @GameTest
    fun changingDimensionKeepsEverything(helper: GameTestHelper) {
        val player = helper.join()
        val server = helper.level.server
        val nether = server.getLevel(Level.NETHER) ?: return helper.fail("the test server has no nether")
        player.fillInventory(Items.DIRT)
        player.extended.setItem(250, ItemStack(Items.DIAMOND, 12))
        player.openLargeInventory().carried = ItemStack(Items.EGG, 9)

        // leaving the end creates a new player, a portal moves the old one
        val returned = server.playerList.respawn(player, true, Entity.RemovalReason.CHANGED_DIMENSION)
        helper.assertValueEqual(returned.extended.getItem(250).count, 12, "diamonds after the end")
        helper.assertValueEqual(returned.extended.countItem(Items.EGG), 9, "eggs from the cursor")

        val moved = returned.teleport(TeleportTransition(nether, Vec3(0.5, 100.0, 0.5), Vec3.ZERO, 0f, 0f, TeleportTransition.DO_NOTHING))
            ?: return helper.fail("the player should be in the nether")
        helper.assertValueEqual(moved.extended.getItem(250).count, 12, "diamonds in the nether")
        moved.leave()
        helper.succeed()
    }

    @GameTest
    fun sortingMergesStacks(helper: GameTestHelper) {
        val inventory = ExtendedInventory().apply {
            setItem(5, ItemStack(Items.EGG, 10))
            setItem(90, ItemStack(Items.DIRT, 40))
            setItem(120, ItemStack(Items.EGG, 10))
            setItem(200, ItemStack(Items.DIRT, 40))
        }
        inventory.sort()
        val stacks = inventory.items.takeWhile { !it.isEmpty }.map { it.item to it.count }
        helper.assertValueEqual(stacks, listOf(Items.DIRT to 64, Items.DIRT to 16, Items.EGG to 16, Items.EGG to 4), "sorted stacks")
        helper.succeed()
    }

    @GameTest
    fun clearReachesExtraSlots(helper: GameTestHelper) {
        val player = helper.join()
        val menu = player.openLargeInventory()
        menu.inputGridSlots[2].set(ItemStack(Items.EGG, 7))
        player.inventory.setItem(0, ItemStack(Items.DIRT, 10))
        player.extended.setItem(3, ItemStack(Items.DIRT, 30))
        player.extended.setItem(4, ItemStack(Items.APPLE, 5))
        val grid = player.inventoryMenu.craftSlots

        val dirt = { stack: ItemStack -> stack.`is`(Items.DIRT) }
        helper.assertValueEqual(player.inventory.clearOrCountMatchingItems(dirt, true, 0, grid), 40, "counted dirt")
        helper.assertValueEqual(player.inventory.clearOrCountMatchingItems(dirt, false, 25, grid), 25, "removed dirt")
        helper.assertValueEqual(player.extended.getItem(3).count, 15, "dirt left")
        helper.assertValueEqual(player.inventory.clearOrCountMatchingItems({ true }, false, -1, grid), 27, "removed items")
        helper.assertTrue(player.extended.isEmpty, "everything should be cleared")
        helper.assertTrue(menu.craftingGrid.isEmpty, "the crafting grid should be cleared")
        player.leave()
        helper.succeed()
    }

    @GameTest
    fun vanillaSlotsStayTheSame(helper: GameTestHelper) {
        val player = helper.join()
        player.inventory.add(ItemStack(Items.APPLE, 70))
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack(Items.IRON_HELMET))

        helper.assertValueEqual(player.inventory.getItem(0).count, 64, "first stack")
        helper.assertValueEqual(player.inventory.getItem(1).count, 6, "second stack")
        helper.assertTrue(player.inventory.getItem(39).`is`(Items.IRON_HELMET), "the helmet should be in slot 39")
        helper.assertTrue(player.extended.isEmpty, "the extra slots should not be used yet")
        player.leave()
        helper.succeed()
    }
}
