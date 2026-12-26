package net.mx1d.superinventory.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.mx1d.superinventory.ExtendedInventory;
import net.mx1d.superinventory.LargeInventoryMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

@Mixin(Inventory.class)
public class InventoryMixin {
    @Shadow @Final
    public Player player;

    // picked up and given items go into the extra slots once the normal ones are full
    @Inject(method = "add(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true)
    private void addOverflow(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!(player instanceof ServerPlayer) || stack.isEmpty()) return;

        ExtendedInventory.of(player).insert(stack);
        // false tells the caller to drop what is left
        if (stack.isEmpty()) cir.setReturnValue(true);
    }

    // items left in a crafting grid or on the cursor
    @WrapOperation(
        method = "placeItemBackInInventory(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;")
    )
    private ItemEntity placeOverflow(Player player, ItemStack stack, boolean thrownFromHand, Prediction prediction, Operation<ItemEntity> original) {
        if (player instanceof ServerPlayer) ExtendedInventory.of(player).insert(stack);
        return stack.isEmpty() ? null : original.call(player, stack, thrownFromHand, prediction);
    }

    // used by /clear
    @Inject(method = "clearOrCountMatchingItems", at = @At("RETURN"), cancellable = true)
    private void clearExtendedInventory(Predicate<ItemStack> predicate, boolean countingOnly, int amountToRemove, Container craftSlots, CallbackInfoReturnable<Integer> cir) {
        if (!(player instanceof ServerPlayer)) return;

        int count = cir.getReturnValue();
        count += clearOrCount(ExtendedInventory.of(player), predicate, countingOnly, amountToRemove, count);
        // the command only knows the crafting grid of the vanilla menu
        if (player.containerMenu instanceof LargeInventoryMenu menu) {
            count += clearOrCount(menu.getCraftingGrid(), predicate, countingOnly, amountToRemove, count);
        }
        cir.setReturnValue(count);
    }

    @Unique
    private static int clearOrCount(Container container, Predicate<ItemStack> predicate, boolean countingOnly, int amountToRemove, int alreadyRemoved) {
        int remaining = amountToRemove < 0 ? amountToRemove : amountToRemove - alreadyRemoved;
        return ContainerHelper.clearOrCountMatchingItems(container, predicate, remaining, countingOnly);
    }
}
