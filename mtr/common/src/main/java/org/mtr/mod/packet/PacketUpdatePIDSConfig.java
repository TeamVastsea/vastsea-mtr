package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockPIDSBase;

public final class PacketUpdatePIDSConfig extends PacketHandler {

	private final BlockPos blockPos;
	private final String[] messages;
	private final boolean[] hideArrivalArray;
	private final LongAVLTreeSet platformIds;
	private final int displayPage;

	public PacketUpdatePIDSConfig(FriendlyByteBuf packetBufferReceiver) {
		blockPos = packetBufferReceiver.readBlockPos();

		final int maxMessages = packetBufferReceiver.readInt();
		messages = new String[maxMessages];
		for (int i = 0; i < maxMessages; i++) {
			messages[i] = packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH);
		}

		hideArrivalArray = new boolean[maxMessages];
		for (int i = 0; i < maxMessages; i++) {
			hideArrivalArray[i] = packetBufferReceiver.readBoolean();
		}

		final int platformIdCount = packetBufferReceiver.readInt();
		platformIds = new LongAVLTreeSet();
		for (int i = 0; i < platformIdCount; i++) {
			platformIds.add(packetBufferReceiver.readLong());
		}

		displayPage = packetBufferReceiver.readInt();
	}

	public PacketUpdatePIDSConfig(BlockPos blockPos, String[] messages, boolean[] hideArrivalArray, LongAVLTreeSet platformIds, int displayPage) {
		this.blockPos = blockPos;
		this.messages = messages;
		this.hideArrivalArray = hideArrivalArray;
		this.platformIds = platformIds;
		this.displayPage = displayPage;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeBlockPos(blockPos);

		packetBufferSender.writeInt(messages.length);
		for (final String message : messages) {
			packetBufferSender.writeUtf(message, PacketHandler.MAX_STRING_LENGTH);
		}

		for (final boolean hideArrival : hideArrivalArray) {
			packetBufferSender.writeBoolean(hideArrival);
		}

		packetBufferSender.writeInt(platformIds.size());
		platformIds.forEach(packetBufferSender::writeLong);
		packetBufferSender.writeInt(displayPage);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		if (!serverPlayerEntity.level().hasChunkAt(blockPos)) {
			return;
		}

		final BlockEntity entity = serverPlayerEntity.level().getBlockEntity(blockPos);
		if (entity != null && entity instanceof BlockPIDSBase.BlockEntityBase) {
			((BlockPIDSBase.BlockEntityBase) entity).setData(messages, hideArrivalArray, platformIds, displayPage);
		}
	}
}
