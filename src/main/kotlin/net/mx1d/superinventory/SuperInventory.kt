package net.mx1d.superinventory

import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.SimpleMenuProvider
import net.minecraft.world.flag.FeatureFlagSet
import net.minecraft.world.inventory.MenuType

object SuperInventory : ModInitializer {
    val LARGE_INVENTORY_MENU: MenuType<LargeInventoryMenu> = Registry.register(
        BuiltInRegistries.MENU,
        id("large_inventory"),
        MenuType({ containerId, inventory -> LargeInventoryMenu(containerId, inventory) }, FeatureFlagSet.of())
    )

    override fun onInitialize() {
        ExtendedInventory.register()

        PayloadTypeRegistry.serverboundPlay().register(OpenInventoryPayload.TYPE, OpenInventoryPayload.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(OpenInventoryPayload.TYPE) { _, context -> openInventory(context.player()) }
    }

    fun openInventory(player: ServerPlayer) {
        if (!player.isAlive || player.isSpectator || player.containerMenu !== player.inventoryMenu) return

        player.openMenu(SimpleMenuProvider(
            { containerId, inventory, _ -> LargeInventoryMenu(containerId, inventory, ExtendedInventory.of(player)) },
            Component.translatable("container.super_inventory")
        ))
    }

    fun id(path: String): Identifier = Identifier.fromNamespaceAndPath("super_inventory", path)
}
