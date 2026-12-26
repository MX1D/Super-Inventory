package net.mx1d.superinventory.client

import net.fabricmc.api.ClientModInitializer
import net.minecraft.client.gui.screens.MenuScreens
import net.mx1d.superinventory.SuperInventory

object SuperInventoryClient : ClientModInitializer {
    override fun onInitializeClient() {
        MenuScreens.register(SuperInventory.LARGE_INVENTORY_MENU, ::LargeInventoryScreen)
    }
}
