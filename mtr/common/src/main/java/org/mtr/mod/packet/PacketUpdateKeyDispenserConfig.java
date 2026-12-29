package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockDriverKeyDispenser;

public final class PacketUpdateKeyDispenserConfig extends PacketHandler {

	private final BlockPos blockPos;
	private final boolean dispenseBasicDriverKey;
	private final boolean dispenseAdvancedDriverKey;
	private final boolean dispenseGuardKey;
	private final long timeout;

	public PacketUpdateKeyDispenserConfig(FriendlyByteBuf packetBufferReceiver) {
		blockPos = packetBufferReceiver.readBlockPos();
		dispenseBasicDriverKey = packetBufferReceiver.readBoolean();
		dispenseAdvancedDriverKey = packetBufferReceiver.readBoolean();
		dispenseGuardKey = packetBufferReceiver.readBoolean();
		timeout = packetBufferReceiver.readLong();
	}

	public PacketUpdateKeyDispenserConfig(BlockPos blockPos, boolean dispenseBasicDriverKey, boolean dispenseAdvancedDriverKey, boolean dispenseGuardKey, long timeout) {
		this.blockPos = blockPos;
		this.dispenseBasicDriverKey = dispenseBasicDriverKey;
		this.dispenseAdvancedDriverKey = dispenseAdvancedDriverKey;
		this.dispenseGuardKey = dispenseGuardKey;
		this.timeout = timeout;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeBlockPos(blockPos);
		packetBufferSender.writeBoolean(dispenseBasicDriverKey);
		packetBufferSender.writeBoolean(dispenseAdvancedDriverKey);
		packetBufferSender.writeBoolean(dispenseGuardKey);
		packetBufferSender.writeLong(timeout);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		if (!serverPlayerEntity.level().hasChunkAt(blockPos)) {
			return;
		}

		final BlockEntity entity = serverPlayerEntity.level().getBlockEntity(blockPos);
		if (entity != null && entity instanceof BlockDriverKeyDispenser.BlockEntity) {
			((BlockDriverKeyDispenser.BlockEntity) entity).setData(dispenseBasicDriverKey, dispenseAdvancedDriverKey, dispenseGuardKey, timeout);
		}
	}
}
