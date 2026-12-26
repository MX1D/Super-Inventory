package net.mx1d.superinventory

import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

object OpenInventoryPayload : CustomPacketPayload {
    val TYPE = CustomPacketPayload.Type<OpenInventoryPayload>(SuperInventory.id("open_inventory"))
    val CODEC: StreamCodec<RegistryFriendlyByteBuf, OpenInventoryPayload> = StreamCodec.unit(this)

    override fun type() = TYPE
}
