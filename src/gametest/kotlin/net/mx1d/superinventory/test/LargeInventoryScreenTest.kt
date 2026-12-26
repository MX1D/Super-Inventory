package net.mx1d.superinventory.test

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.ImageButton
import net.minecraft.client.gui.screens.inventory.CraftingScreen
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.SimpleMenuProvider
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.inventory.CraftingMenu
import net.minecraft.world.inventory.RecipeBookType
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.GameType
import net.mx1d.superinventory.LargeInventoryMenu
import net.mx1d.superinventory.client.LargeInventoryScreen
import kotlin.random.Random

@Suppress("UnstableApiUsage")
class LargeInventoryScreenTest : FabricClientGameTest {

    override fun runTest(context: ClientGameTestContext) {
        val singleplayer = context.worldBuilder().create()
        val save = singleplayer.worldSave
        var before = emptyList<String>()
        singleplayer.use { world ->
            world.connection.waitForChunksRender()
            world.server.runOnServer<RuntimeException> { fill(it.playerList.players.first()) }
            context.waitTicks(5)

            // 1440p and 1080p with different gui scales, then the smallest window the game supports
            val sizes = (2..5).map { Triple(2560, 1440, it) } + listOf(0, 3, 2).map { Triple(1920, 1080, it) } + Triple(854, 480, 0) + Triple(640, 480, 2)
            for ((width, height, scale) in sizes) {
                resize(context, width, height, scale)
                open(context)
                context.waitTicks(3)
                screenshot(context, "inventory_${width}x${height}_scale_$scale")
                check(context.computeOnClient<Boolean, RuntimeException> { fits(it) }) { "the window does not fit into ${width}x$height at scale $scale" }

                toggleRecipeBook(context)
                screenshot(context, "recipe_book_${width}x${height}_scale_$scale")
                check(context.computeOnClient<Boolean, RuntimeException> { screen(it).widthTooNarrow || windowPosition(it).first >= 181 }) {
                    "the recipe book covers slots in ${width}x$height at scale $scale"
                }
                // like in vanilla, a book without room next to the window replaces it and closes with escape
                if (context.computeOnClient<Boolean, RuntimeException> { screen(it).widthTooNarrow }) {
                    check(!slotsWork(context)) { "hidden slots should not be clickable" }
                    context.input.pressKey(InputConstants.KEY_ESCAPE)
                } else {
                    toggleRecipeBook(context)
                }
                context.waitTicks(2)
                check(context.computeOnClient<Boolean, RuntimeException> { fits(it) }) { "the window should move back after closing the recipe book" }
                context.input.pressKey { it.keyInventory }
                context.waitFor { it.gui.screen() == null }
            }

            keepBookSetting(context, world)

            resize(context, 1920, 1080, 3)
            open(context)
            scroll(context)
            search(context)
            shiftClick(context)
            sort(context)
            context.input.pressKey { it.keyInventory }
            context.waitFor { it.gui.screen() == null }
            check(world.server.computeOnServer<Boolean, RuntimeException> { server ->
                server.playerList.players.first().let { it.containerMenu === it.inventoryMenu }
            }) { "the server should have closed the menu too" }

            // spectators can't open the large one and still get the vanilla screen
            world.server.runOnServer<RuntimeException> { it.playerList.players.first().setGameMode(GameType.SPECTATOR) }
            context.waitTicks(5)
            context.input.pressKey { it.keyInventory }
            context.waitForScreen(InventoryScreen::class.java)
            context.setScreen { null }

            // creative keeps its own screen
            world.server.runOnServer<RuntimeException> { it.playerList.players.first().setGameMode(GameType.CREATIVE) }
            context.waitTicks(5)
            context.input.pressKey { it.keyInventory }
            context.waitForScreen(CreativeModeInventoryScreen::class.java)
            context.setScreen { null }
            before = world.server.computeOnServer<List<String>, RuntimeException> { contents(it.playerList.players.first()) }
        }

        save.open().use { world ->
            world.connection.waitForChunksRender()
            val after = world.server.computeOnServer<List<String>, RuntimeException> { contents(it.playerList.players.first()) }
            check(after == before) { "the extra slots changed after reopening the world" }
        }
    }

    // the crafting table shares the setting for an open book, a narrow inventory must neither follow nor change it
    private fun keepBookSetting(context: ClientGameTestContext, world: TestSingleplayerContext) {
        fun isSaved() = context.computeOnClient<Boolean, RuntimeException> { it.player!!.recipeBook.isOpen(RecipeBookType.CRAFTING) } &&
            world.server.computeOnServer<Boolean, RuntimeException> { it.playerList.players.first().recipeBook.isOpen(RecipeBookType.CRAFTING) }

        resize(context, 1920, 1080, 0)
        world.server.runOnServer<RuntimeException> {
            it.playerList.players.first().openMenu(SimpleMenuProvider({ id, inventory, _ -> CraftingMenu(id, inventory) }, Component.literal("Crafting")))
        }
        context.waitForScreen(CraftingScreen::class.java)
        context.waitTicks(2)
        click(context) { client -> client.gui.screen()!!.children().filterIsInstance<ImageButton>().first { it.width == 20 } }
        context.waitTicks(5)
        check(isSaved()) { "the crafting table should save the open book" }
        context.input.pressKey { it.keyInventory }
        context.waitFor { it.gui.screen() == null }

        open(context)
        context.waitTicks(5)
        screenshot(context, "book_left_open_1920x1080_scale_0")
        check(slotsWork(context)) { "the slots should be visible when the book was left open" }

        toggleRecipeBook(context)
        check(!slotsWork(context)) { "the button should open the book" }
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        context.waitTicks(5)
        check(slotsWork(context)) { "escape should go back to the inventory" }

        toggleRecipeBook(context)
        // the first recipe of the centered book
        val (x, y) = context.computeOnClient<Pair<Int, Int>, RuntimeException> { (screen(it).width - 147) / 2 + 23 to (screen(it).height - 166) / 2 + 43 }
        click(context, x, y)
        context.waitTicks(5)
        check(slotsWork(context)) { "picking a recipe should go back to the inventory" }
        check(isSaved()) { "the book should stay open at the crafting table" }

        // wide enough for both, and back
        resize(context, 1920, 1080, 3)
        context.waitTicks(5)
        check(context.computeOnClient<Boolean, RuntimeException> { windowPosition(it).first >= 181 }) { "the open book should be next to a wide inventory" }
        resize(context, 1920, 1080, 0)
        context.waitTicks(5)
        check(slotsWork(context)) { "a window that gets narrow should show the slots" }
        check(isSaved()) { "resizing should not change the setting" }

        resize(context, 1920, 1080, 3)
        context.waitTicks(2)
        toggleRecipeBook(context)
        check(!isSaved()) { "a wide inventory should save the setting like vanilla" }
        context.input.pressKey { it.keyInventory }
        context.waitFor { it.gui.screen() == null }
    }

    private fun resize(context: ClientGameTestContext, width: Int, height: Int, scale: Int) {
        context.input.resizeWindow(width, height)
        context.runOnClient<RuntimeException> {
            it.options.guiScale().set(scale)
            it.resizeGui()
        }
    }

    // picks an item up and puts it back
    private fun slotsWork(context: ClientGameTestContext): Boolean {
        fun carried() = context.computeOnClient<Boolean, RuntimeException> { !screen(it).menu.carried.isEmpty }
        fun clickSlot() {
            moveTo(context) { menu -> menu.extendedSlots[12] }
            context.input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT)
            context.waitTicks(5)
        }
        clickSlot()
        return carried().also { if (it) clickSlot() }
    }

    private fun contents(player: ServerPlayer) = player.extended.items.map { it.toString() }

    private fun fill(player: ServerPlayer) {
        player.setGameMode(GameType.SURVIVAL)
        val random = Random(7)
        val items = BuiltInRegistries.ITEM.filter { it != Items.AIR }
        repeat(230) {
            val item = items.random(random)
            player.extended.setItem(random.nextInt(300), ItemStack(item, random.nextInt(item.defaultMaxStackSize) + 1))
        }
        player.extended.setItem(280, ItemStack(Items.DIAMOND, 33))
        player.extended.setItem(12, ItemStack(Items.DIAMOND_PICKAXE))
        player.extended.setItem(130, ItemStack(Items.DIAMOND_BLOCK, 5))
        repeat(20) { player.inventory.setItem(it, ItemStack(items.random(random))) }
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack(Items.DIAMOND_CHESTPLATE))
        player.addEffect(MobEffectInstance(MobEffects.SPEED, 6000))
    }

    private fun screenshot(context: ClientGameTestContext, name: String) {
        context.runOnClient<RuntimeException> { it.gui.toastManager().clear() }
        context.waitTick()
        context.takeScreenshot(name)
    }

    private fun open(context: ClientGameTestContext) {
        context.input.pressKey { it.keyInventory }
        context.waitForScreen(LargeInventoryScreen::class.java)
        context.waitTicks(2)
    }

    private fun screen(client: Minecraft) = client.gui.screen() as LargeInventoryScreen

    private fun buttons(client: Minecraft) = screen(client).children().filterIsInstance<ImageButton>()
    private fun recipeBookButton(client: Minecraft) = buttons(client).first { it.width == 20 }
    private fun sortButton(client: Minecraft) = buttons(client).first { it.width == 12 }

    // the window position is protected, but the recipe book button is always right below the crafting grid
    private fun windowPosition(client: Minecraft): Pair<Int, Int> {
        val grid = screen(client).menu.inputGridSlots[0]
        return recipeBookButton(client).x + 1 - grid.x to sortButton(client).y - 5
    }

    private fun fits(client: Minecraft): Boolean {
        val screen = screen(client)
        val (left, top) = windowPosition(client)
        val bottom = top + screen.menu.hotbarSlots[0].y + 24
        return left >= 0 && top >= 0 && sortButton(client).x + 19 <= screen.width && bottom <= screen.height
    }

    private fun toggleRecipeBook(context: ClientGameTestContext) {
        click(context) { recipeBookButton(it) }
        context.waitTicks(3)
    }

    private fun click(context: ClientGameTestContext, widget: (Minecraft) -> AbstractWidget) {
        val (x, y) = context.computeOnClient<Pair<Int, Int>, RuntimeException> { client ->
            widget(client).let { it.x + it.width / 2 to it.y + it.height / 2 }
        }
        click(context, x, y)
    }

    private fun moveTo(context: ClientGameTestContext, x: Int, y: Int) {
        val scale = context.computeOnClient<Int, RuntimeException> { it.window.guiScale }
        context.input.setCursorPos((x * scale).toDouble(), (y * scale).toDouble())
        context.waitTick()
    }

    private fun click(context: ClientGameTestContext, x: Int, y: Int) {
        moveTo(context, x, y)
        context.input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT)
        context.waitTicks(2)
    }

    private fun moveTo(context: ClientGameTestContext, slot: (LargeInventoryMenu) -> Slot) {
        val (x, y) = context.computeOnClient<Pair<Int, Int>, RuntimeException> { client ->
            val (left, top) = windowPosition(client)
            slot(screen(client).menu).let { left + it.x + 8 to top + it.y + 8 }
        }
        moveTo(context, x, y)
    }

    private fun visible(context: ClientGameTestContext): List<Int> =
        context.computeOnClient<List<Int>, RuntimeException> { client -> screen(client).menu.extendedSlots.filter { it.isActive }.map { it.containerSlot } }

    private fun scroll(context: ClientGameTestContext) {
        moveTo(context) { menu -> menu.hotbarSlots[8] }
        context.input.scroll(-1.0)
        context.waitTicks(2)
        check(visible(context).first() == 20) { "one notch should scroll one row" }
        repeat(20) { context.input.scroll(-1.0) }
        context.waitTicks(2)
        check(visible(context).last() == 299) { "the last row should be reachable" }
        screenshot(context, "scrolled")
    }

    private fun search(context: ClientGameTestContext) {
        click(context) { client -> screen(client).children().filterIsInstance<EditBox>().first() }
        context.input.typeChars("diamond")
        context.waitTicks(2)
        check(visible(context).containsAll(listOf(12, 130, 280))) { "all diamond items should be found" }
        // e is the inventory key, it has to end up in the search
        context.input.pressKey { it.keyInventory }
        context.waitTicks(2)
        check(context.computeOnClient<Boolean, RuntimeException> { it.gui.screen() is LargeInventoryScreen }) { "typing should not close the screen" }
        moveTo(context) { menu -> menu.extendedSlots.first { it.isActive } }
        screenshot(context, "search")
    }

    private fun shiftClick(context: ClientGameTestContext) {
        moveTo(context) { menu -> menu.extendedSlots[280] }
        // the test input sends every click without modifier keys
        context.runOnClient<RuntimeException> { client ->
            val (left, top) = windowPosition(client)
            val slot = screen(client).menu.extendedSlots[280]
            val shift = MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 1)
            val event = MouseButtonEvent(left + slot.x + 8.0, top + slot.y + 8.0, shift)
            screen(client).mouseClicked(event, false)
            screen(client).mouseReleased(event)
        }
        context.waitTicks(5)
        val moved = context.computeOnClient<Int, RuntimeException> { it.player!!.inventory.countItem(Items.DIAMOND) }
        check(moved == 33) { "the diamonds should be in the inventory" }
    }

    private fun sort(context: ClientGameTestContext) {
        // sorting moves everything, the search has to follow
        click(context) { sortButton(it) }
        context.waitTicks(5)
        val names = context.computeOnClient<List<String>, RuntimeException> { client ->
            screen(client).menu.extendedSlots.filter { it.isActive && it.hasItem() }.map { it.item.hoverName.string }
        }
        check(names.size == 2 && names.all { "diamond" in it.lowercase() }) { "only diamond items should be shown, not $names" }

        click(context) { client -> screen(client).children().filterIsInstance<EditBox>().first() }
        context.input.pressKey(InputConstants.KEY_END)
        repeat(10) { context.input.pressKey(InputConstants.KEY_BACKSPACE) }
        click(context) { sortButton(it) }
        context.waitTicks(5)
        val (used, gaps) = context.computeOnClient<Pair<Int, Int>, RuntimeException> { client ->
            val slots = screen(client).menu.extendedSlots
            slots.count { it.hasItem() } to slots.takeWhile { it.hasItem() }.size
        }
        check(used == gaps) { "sorted items should have no gaps" }
        screenshot(context, "sorted")
    }
}
