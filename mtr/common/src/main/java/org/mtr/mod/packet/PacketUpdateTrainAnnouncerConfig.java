package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockTrainAnnouncer;

public class PacketUpdateTrainAnnouncerConfig extends PacketUpdateTrainSensorConfig {

	private final String message;
	private final String soundId;
	private final int delay;

	public PacketUpdateTrainAnnouncerConfig(FriendlyByteBuf packetBufferReceiver) {
		super(packetBufferReceiver);
		message = packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH);
		soundId = packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH);
		delay = packetBufferReceiver.readInt();
	}

	public PacketUpdateTrainAnnouncerConfig(BlockPos blockPos, LongAVLTreeSet filterRouteIds, boolean stoppedOnly, boolean movingOnly, String message, String soundId, int delay) {
		super(blockPos, filterRouteIds, stoppedOnly, movingOnly);
		this.message = message;
		this.soundId = soundId;
		this.delay = delay;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		super.write(packetBufferSender);
		packetBufferSender.writeUtf(message, PacketHandler.MAX_STRING_LENGTH);
		packetBufferSender.writeUtf(soundId, PacketHandler.MAX_STRING_LENGTH);
		packetBufferSender.writeInt(delay);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		if (!serverPlayerEntity.level().hasChunkAt(blockPos)) {
			return;
		}

		final BlockEntity entity = serverPlayerEntity.level().getBlockEntity(blockPos);
		if (entity != null && entity instanceof BlockTrainAnnouncer.BlockEntity) {
			((BlockTrainAnnouncer.BlockEntity) entity).setData(filterRouteIds, stoppedOnly, movingOnly, message, soundId, delay);
		}
	}
}
