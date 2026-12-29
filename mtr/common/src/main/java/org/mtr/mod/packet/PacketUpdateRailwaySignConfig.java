package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockRailwaySign;
import org.mtr.mod.block.BlockRouteSignBase;

public final class PacketUpdateRailwaySignConfig extends PacketHandler {

	private final BlockPos blockPos;
	private final LongAVLTreeSet selectedIds;
	private final String[] signIds;

	public PacketUpdateRailwaySignConfig(FriendlyByteBuf packetBufferReceiver) {
		blockPos = packetBufferReceiver.readBlockPos();
		final int selectedIdsLength = packetBufferReceiver.readInt();
		selectedIds = new LongAVLTreeSet();
		for (int i = 0; i < selectedIdsLength; i++) {
			selectedIds.add(packetBufferReceiver.readLong());
		}
		final int signLength = packetBufferReceiver.readInt();
		signIds = new String[signLength];
		for (int i = 0; i < signLength; i++) {
			final String signId = packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH);
			signIds[i] = signId.isEmpty() ? null : signId;
		}
	}

	public PacketUpdateRailwaySignConfig(BlockPos blockPos, LongAVLTreeSet selectedIds, String[] signIds) {
		this.blockPos = blockPos;
		this.selectedIds = selectedIds;
		this.signIds = signIds;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeBlockPos(blockPos);
		packetBufferSender.writeInt(selectedIds.size());
		selectedIds.forEach(packetBufferSender::writeLong);
		packetBufferSender.writeInt(signIds.length);
		for (final String signType : signIds) {
			packetBufferSender.writeUtf(signType == null ? "" : signType, PacketHandler.MAX_STRING_LENGTH);
		}
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		if (!serverPlayerEntity.level().hasChunkAt(blockPos)) {
			return;
		}

		final BlockEntity entity = serverPlayerEntity.level().getBlockEntity(blockPos);
		if (entity != null) {
			if (entity instanceof BlockRailwaySign.BlockEntity) {
				((BlockRailwaySign.BlockEntity) entity).setData(selectedIds, signIds);
			} else if (entity instanceof BlockRouteSignBase.BlockEntityBase) {
				final long platformId = selectedIds.isEmpty() ? 0 : (long) selectedIds.toArray()[0];
				((BlockRouteSignBase.BlockEntityBase) entity).setPlatformId(platformId);
				final BlockEntity entityAbove = serverPlayerEntity.level().getBlockEntity(blockPos.above());
				if (entityAbove != null && entityAbove instanceof BlockRouteSignBase.BlockEntityBase) {
					((BlockRouteSignBase.BlockEntityBase) entityAbove).setPlatformId(platformId);
				}
			}
		}
	}
}
