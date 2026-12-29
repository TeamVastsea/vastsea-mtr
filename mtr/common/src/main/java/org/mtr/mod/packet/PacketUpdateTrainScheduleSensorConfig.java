package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockTrainScheduleSensor;

public class PacketUpdateTrainScheduleSensorConfig extends PacketUpdateTrainSensorConfig {

	private final int seconds;
	private final boolean realtimeOnly;

	public PacketUpdateTrainScheduleSensorConfig(FriendlyByteBuf packetBufferReceiver) {
		super(packetBufferReceiver);
		seconds = packetBufferReceiver.readInt();
		realtimeOnly = packetBufferReceiver.readBoolean();
	}

	public PacketUpdateTrainScheduleSensorConfig(BlockPos blockPos, LongAVLTreeSet filterRouteIds, boolean stoppedOnly, boolean movingOnly, int seconds, boolean realtimeOnly) {
		super(blockPos, filterRouteIds, stoppedOnly, movingOnly);
		this.seconds = seconds;
		this.realtimeOnly = realtimeOnly;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		super.write(packetBufferSender);
		packetBufferSender.writeInt(seconds);
		packetBufferSender.writeBoolean(realtimeOnly);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		if (!serverPlayerEntity.level().hasChunkAt(blockPos)) {
			return;
		}

		final BlockEntity entity = serverPlayerEntity.level().getBlockEntity(blockPos);
		if (entity != null && entity instanceof BlockTrainScheduleSensor.BlockEntity) {
			((BlockTrainScheduleSensor.BlockEntity) entity).setData(filterRouteIds, stoppedOnly, movingOnly, seconds, realtimeOnly);
		}
	}
}
