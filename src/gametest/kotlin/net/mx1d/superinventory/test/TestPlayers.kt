package net.mx1d.superinventory.test

import com.mojang.authlib.GameProfile
import io.netty.channel.embedded.EmbeddedChannel
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.network.Connection
import net.minecraft.network.protocol.PacketFlow
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.network.CommonListenerCookie
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.GameType
import net.minecraft.world.phys.Vec3
import net.mx1d.superinventory.ExtendedInventory
import net.mx1d.superinventory.LargeInventoryMenu
import net.mx1d.superinventory.SuperInventory
import java.util.UUID

val ServerPlayer.extended get() = ExtendedInventory.of(this)

fun GameTestHelper.join(profile: GameProfile = GameProfile(UUID.randomUUID(), "tester")): ServerPlayer {
    val server = level.server
    val cookie = CommonListenerCookie.createInitial(profile, false)
    val player = ServerPlayer(server, level, profile, cookie.clientInformation())
    val connection = Connection(PacketFlow.SERVERBOUND)
    EmbeddedChannel(connection)
    server.playerList.placeNewPlayer(connection, player, cookie)
    // nothing can hurt a player who is still loading
    player.connection.handleAcceptPlayerLoad(ServerboundPlayerLoadedPacket())
    player.setGameMode(GameType.SURVIVAL)
    // every test looks for drops around its own player
    val pos = absoluteVec(Vec3(1.5, 2.0, 1.5))
    player.snapTo(pos.x, pos.y, pos.z)
    return player
}

fun ServerPlayer.leave() {
    drops().forEach { it.discard() }
    level().server.playerList.remove(this)
    drops().forEach { it.discard() }
}

fun ServerPlayer.openLargeInventory(): LargeInventoryMenu {
    SuperInventory.openInventory(this)
    return containerMenu as LargeInventoryMenu
}

fun ServerPlayer.fillInventory(item: Item) {
    for (slot in 0 until inventory.nonEquipmentItems.size) inventory.setItem(slot, ItemStack(item, item.defaultMaxStackSize))
}

fun ServerPlayer.drops(): List<ItemEntity> = level().getEntitiesOfClass(ItemEntity::class.java, boundingBox.inflate(3.0))

// everything the player owns, the drops around them included
fun ServerPlayer.countItems(): Map<Item, Int> {
    val stacks = mutableListOf(containerMenu.carried)
    stacks += (0 until inventory.containerSize).map { inventory.getItem(it) }
    stacks += extended.items
    (containerMenu as? LargeInventoryMenu)?.let { menu -> stacks += menu.inputGridSlots.map { it.item } }
    stacks += drops().map { it.item }
    return stacks.filter { !it.isEmpty }.groupingBy { it.item }.fold(0) { sum, stack -> sum + stack.count }
}
