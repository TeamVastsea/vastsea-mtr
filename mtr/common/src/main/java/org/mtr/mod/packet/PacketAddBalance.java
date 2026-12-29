package org.mtr.mod.packet;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.server.MinecraftServer;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.Items;
import org.mtr.mod.data.TicketSystem;

public final class PacketAddBalance extends PacketHandler {

	private final int index;

	private static final int EMERALD_TO_DOLLAR = 10;

	public PacketAddBalance(FriendlyByteBuf packetBufferReceiver) {
		index = packetBufferReceiver.readInt();
	}

	public PacketAddBalance(int index) {
		this.index = index;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeInt(index);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		final ServerLevel serverWorld = serverPlayerEntity.serverLevel();
		TicketSystem.addBalance(serverWorld, serverPlayerEntity, getAddAmount(index));
		ContainerHelper.clearOrCountMatchingItems(serverPlayerEntity.getInventory(), itemStack -> itemStack.is(Items.EMERALD), (int) Math.pow(2, index), false);
		serverWorld.playSound(null, serverPlayerEntity.blockPosition(), net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
	}

	public static int getAddAmount(int index) {
		return (int) Math.ceil(Math.pow(2, index) * (EMERALD_TO_DOLLAR + index));
	}
}
