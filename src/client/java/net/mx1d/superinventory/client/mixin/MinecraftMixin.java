package net.mx1d.superinventory.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.mx1d.superinventory.OpenInventoryPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public class MinecraftMixin {
    @Shadow
    public LocalPlayer player;

    // creative has its own inventory, spectators only look at theirs, and a server without the mod keeps the vanilla one
    @WrapOperation(
        method = "handleKeybinds",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V")
    )
    private void openLargeInventory(Gui gui, Screen screen, Operation<Void> original) {
        if (screen instanceof InventoryScreen && !player.hasInfiniteMaterials() && !player.isSpectator()
            && ClientPlayNetworking.canSend(OpenInventoryPayload.INSTANCE.getTYPE())) {
            ClientPlayNetworking.send(OpenInventoryPayload.INSTANCE);
        } else {
            original.call(gui, screen);
        }
    }
}
