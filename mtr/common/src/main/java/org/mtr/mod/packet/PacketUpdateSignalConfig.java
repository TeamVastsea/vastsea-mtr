package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import org.mtr.libraries.it.unimi.dsi.fastutil.ints.IntAVLTreeSet;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockSignalBase;

public final class PacketUpdateSignalConfig extends PacketHandler {

	private final BlockPos blockPos;
	private final boolean acceptRedstone;
	private final boolean outputRedstone;
	private final IntAVLTreeSet signalColors;
	private final boolean isBackSide;

	public PacketUpdateSignalConfig(FriendlyByteBuf packetBufferReceiver) {
		blockPos = packetBufferReceiver.readBlockPos();
		acceptRedstone = packetBufferReceiver.readBoolean();
		outputRedstone = packetBufferReceiver.readBoolean();
		final int signalColorCount = packetBufferReceiver.readInt();
		signalColors = new IntAVLTreeSet();
		for (int i = 0; i < signalColorCount; i++) {
			signalColors.add(packetBufferReceiver.readInt());
		}
		isBackSide = packetBufferReceiver.readBoolean();
	}

	public PacketUpdateSignalConfig(BlockPos blockPos, boolean acceptRedstone, boolean outputRedstone, IntAVLTreeSet signalColors, boolean isBackSide) {
		this.blockPos = blockPos;
		this.acceptRedstone = acceptRedstone;
		this.outputRedstone = outputRedstone;
		this.signalColors = signalColors;
		this.isBackSide = isBackSide;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeBlockPos(blockPos);
		packetBufferSender.writeBoolean(acceptRedstone);
		packetBufferSender.writeBoolean(outputRedstone);
		packetBufferSender.writeInt(signalColors.size());
		signalColors.forEach(packetBufferSender::writeInt);
		packetBufferSender.writeBoolean(isBackSide);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		if (!serverPlayerEntity.level().hasChunkAt(blockPos)) {
			return;
		}

		final BlockEntity entity = serverPlayerEntity.level().getBlockEntity(blockPos);
		if (entity != null && entity instanceof BlockSignalBase.BlockEntityBase) {
			((BlockSignalBase.BlockEntityBase) entity).setData(acceptRedstone, outputRedstone, signalColors, isBackSide);
		}
	}
}
