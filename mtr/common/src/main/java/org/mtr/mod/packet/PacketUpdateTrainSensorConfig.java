package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockTrainSensorBase;

public class PacketUpdateTrainSensorConfig extends PacketHandler {

	protected final BlockPos blockPos;
	protected final LongAVLTreeSet filterRouteIds;
	protected final boolean stoppedOnly;
	protected final boolean movingOnly;

	public PacketUpdateTrainSensorConfig(FriendlyByteBuf packetBufferReceiver) {
		blockPos = packetBufferReceiver.readBlockPos();
		final int routeIdCount = packetBufferReceiver.readInt();
		filterRouteIds = new LongAVLTreeSet();
		for (int i = 0; i < routeIdCount; i++) {
			filterRouteIds.add(packetBufferReceiver.readLong());
		}
		stoppedOnly = packetBufferReceiver.readBoolean();
		movingOnly = packetBufferReceiver.readBoolean();
	}

	public PacketUpdateTrainSensorConfig(BlockPos blockPos, LongAVLTreeSet filterRouteIds, boolean stoppedOnly, boolean movingOnly) {
		this.blockPos = blockPos;
		this.filterRouteIds = filterRouteIds;
		this.stoppedOnly = stoppedOnly;
		this.movingOnly = movingOnly;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeBlockPos(blockPos);
		packetBufferSender.writeInt(filterRouteIds.size());
		filterRouteIds.forEach(packetBufferSender::writeLong);
		packetBufferSender.writeBoolean(stoppedOnly);
		packetBufferSender.writeBoolean(movingOnly);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		if (!serverPlayerEntity.level().hasChunkAt(blockPos)) {
			return;
		}

		final BlockEntity entity = serverPlayerEntity.level().getBlockEntity(blockPos);
		if (entity != null && entity instanceof BlockTrainSensorBase.BlockEntityBase) {
			((BlockTrainSensorBase.BlockEntityBase) entity).setData(filterRouteIds, stoppedOnly, movingOnly);
		}
	}
}
