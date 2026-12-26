package net.mx1d.superinventory.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.mx1d.superinventory.ExtendedInventory;
import net.mx1d.superinventory.LargeInventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public class PlayerMixin {
    // puts the crafting grid and the cursor back first, a dead player can't get them back anymore
    @Inject(method = "dropEquipment", at = @At("HEAD"))
    private void closeLargeInventory(ServerLevel level, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && player.containerMenu instanceof LargeInventoryMenu) {
            player.closeContainer();
        }
    }

    // vanilla only gets here without keepInventory
    @Inject(method = "dropEquipment", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;dropAll()V"))
    private void dropExtendedInventory(ServerLevel level, CallbackInfo ci) {
        if (!((Object) this instanceof ServerPlayer player)) return;

        for (ItemStack stack : ExtendedInventory.of(player).removeAllItems()) {
            if (EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) continue;
            ItemEntity drop = player.createItemStackToDrop(stack, true, false);
            if (drop != null) level.addFreshEntity(drop);
        }
    }
}
