package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraft.core.BlockPos;

public final class PacketOpenBlockEntityScreen extends PacketHandler {

	private final BlockPos blockPos;

	public PacketOpenBlockEntityScreen(FriendlyByteBuf packetBufferReceiver) {
		blockPos = packetBufferReceiver.readBlockPos();
	}

	public PacketOpenBlockEntityScreen(BlockPos blockPos) {
		this.blockPos = blockPos;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeBlockPos(blockPos);
	}

	@Override
	public void runClient() {
		ClientPacketHelper.openBlockEntityScreen(blockPos);
	}
}
