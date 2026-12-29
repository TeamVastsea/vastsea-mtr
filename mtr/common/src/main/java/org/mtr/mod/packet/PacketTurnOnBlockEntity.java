package org.mtr.mod.packet;

import net.minecraft.core.BlockPos;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.server.MinecraftServer;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockSignalBase;
import org.mtr.mod.block.BlockTrainPoweredSensorBase;

public final class PacketTurnOnBlockEntity extends PacketHandler {

	private final BlockPos blockPos;
	private final int level;

	public PacketTurnOnBlockEntity(FriendlyByteBuf packetBufferReceiver) {
		blockPos = packetBufferReceiver.readBlockPos();
		level = packetBufferReceiver.readInt();
	}

	public PacketTurnOnBlockEntity(BlockPos blockPos) {
		this(blockPos, 0);
	}

	public PacketTurnOnBlockEntity(BlockPos blockPos, int level) {
		this.blockPos = blockPos;
		this.level = level;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeBlockPos(blockPos);
		packetBufferSender.writeInt(level);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		final Level world = serverPlayerEntity.level();
		if (!world.hasChunkAt(blockPos)) {
			return;
		}

		final BlockState blockState = world.getBlockState(blockPos);
		final Block block = blockState.getBlock();
		if (block instanceof BlockTrainPoweredSensorBase) {
			((BlockTrainPoweredSensorBase) block).power(world, blockState, blockPos);
		}
		if (block instanceof BlockSignalBase) {
			((BlockSignalBase) block).power(world, blockState, blockPos, level);
		}
	}
}
