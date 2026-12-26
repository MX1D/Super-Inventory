package net.mx1d.superinventory

import com.mojang.serialization.Codec
import com.mojang.serialization.DataResult
import com.mojang.serialization.DynamicOps
import com.mojang.serialization.Encoder
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry
import net.fabricmc.fabric.api.attachment.v1.AttachmentType
import net.minecraft.world.SimpleContainer
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import org.slf4j.LoggerFactory

class ExtendedInventory : SimpleContainer(SIZE) {

    // whatever doesn't fit stays in the given stack
    fun insert(stack: ItemStack) {
        for (target in items) {
            if (stack.isEmpty) return
            if (!ItemStack.isSameItemSameComponents(target, stack)) continue
            val moved = minOf(stack.count, target.maxStackSize - target.count)
            if (moved > 0) {
                target.grow(moved)
                stack.shrink(moved)
            }
        }
        for (slot in 0 until SIZE) {
            if (stack.isEmpty) return
            if (getItem(slot).isEmpty) setItem(slot, stack.split(stack.maxStackSize))
        }
    }

    fun sort() {
        removeAllItems()
            .sortedWith(compareBy({ Item.getId(it.item) }, { it.hoverName.string }, { -it.count }))
            .forEach { insert(it) }
    }

    private data class StoredItem(val slot: Int, val item: ItemStack)

    companion object {
        const val SIZE = 300

        private val LOGGER = LoggerFactory.getLogger("Super Inventory")

        // vanilla's ItemStackWithSlot stores the slot in one byte and can't count to 300
        private val STORED_ITEM: Codec<StoredItem> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.intRange(0, SIZE - 1).fieldOf("slot").forGetter(StoredItem::slot),
                ItemStack.CODEC.fieldOf("item").forGetter(StoredItem::item)
            ).apply(instance, ::StoredItem)
        }

        private val STORED_ITEMS: Codec<List<StoredItem>> = STORED_ITEM.listOf()
            .promotePartial { LOGGER.error("Skipped items that could not be loaded: {}", it) }

        // a list fails completely when one of its items can't be saved
        private val SAVEABLE_ITEMS = object : Encoder<List<StoredItem>> {
            override fun <T> encode(input: List<StoredItem>, ops: DynamicOps<T>, prefix: T): DataResult<T> {
                val saveable = input.filter { stored ->
                    STORED_ITEM.encodeStart(ops, stored)
                        .ifError { LOGGER.error("Skipped slot {} that could not be saved: {}", stored.slot, it.message()) }
                        .isSuccess
                }
                return STORED_ITEMS.encode(saveable, ops, prefix)
            }
        }

        // a broken item or one from a removed mod only loses its own slot, not the whole inventory
        val CODEC: Codec<ExtendedInventory> = Codec.of(SAVEABLE_ITEMS, STORED_ITEMS)
            .xmap(
                { stored -> ExtendedInventory().apply { stored.forEach { setItem(it.slot, it.item) } } },
                { inventory -> inventory.items.withIndex().filter { !it.value.isEmpty }.map { StoredItem(it.index, it.value) } }
            )

        // the death drops empty it first, so copying on death only keeps items with keepInventory
        private val ATTACHMENT: AttachmentType<ExtendedInventory> = AttachmentRegistry.create(SuperInventory.id("inventory")) {
            it.initializer(::ExtendedInventory).persistent(CODEC).copyOnDeath()
        }

        // loads this class, the attachment has to exist before any player does
        fun register() {}

        @JvmStatic
        fun of(player: Player): ExtendedInventory = player.getAttachedOrCreate(ATTACHMENT)
    }
}
