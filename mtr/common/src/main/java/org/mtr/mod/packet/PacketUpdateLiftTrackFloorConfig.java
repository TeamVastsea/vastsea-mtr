package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockLiftTrackFloor;

public final class PacketUpdateLiftTrackFloorConfig extends PacketHandler {

	private final BlockPos blockPos;
	private final String floorNumber;
	private final String floorDescription;
	private final boolean shouldDing;

	public PacketUpdateLiftTrackFloorConfig(FriendlyByteBuf packetBufferReceiver) {
		blockPos = packetBufferReceiver.readBlockPos();
		floorNumber = packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH);
		floorDescription = packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH);
		shouldDing = packetBufferReceiver.readBoolean();
	}

	public PacketUpdateLiftTrackFloorConfig(BlockPos blockPos, String floorNumber, String floorDescription, boolean shouldDing) {
		this.blockPos = blockPos;
		this.floorNumber = floorNumber;
		this.floorDescription = floorDescription;
		this.shouldDing = shouldDing;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeBlockPos(blockPos);
		packetBufferSender.writeUtf(floorNumber, PacketHandler.MAX_STRING_LENGTH);
		packetBufferSender.writeUtf(floorDescription, PacketHandler.MAX_STRING_LENGTH);
		packetBufferSender.writeBoolean(shouldDing);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		if (!serverPlayerEntity.level().hasChunkAt(blockPos)) {
			return;
		}

		final BlockEntity entity = serverPlayerEntity.level().getBlockEntity(blockPos);
		if (entity != null && entity instanceof BlockLiftTrackFloor.BlockEntity) {
			((BlockLiftTrackFloor.BlockEntity) entity).setData(floorNumber, floorDescription, shouldDing);
			// TODO update lift floor
		}
	}
}
