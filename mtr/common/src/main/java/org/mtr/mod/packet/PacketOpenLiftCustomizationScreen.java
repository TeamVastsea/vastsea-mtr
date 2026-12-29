package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraft.core.BlockPos;

public final class PacketOpenLiftCustomizationScreen extends PacketHandler {

	private final BlockPos blockPos;

	public PacketOpenLiftCustomizationScreen(FriendlyByteBuf packetBufferReceiver) {
		blockPos = packetBufferReceiver.readBlockPos();
	}

	public PacketOpenLiftCustomizationScreen(BlockPos blockPos) {
		this.blockPos = blockPos;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeBlockPos(blockPos);
	}

	@Override
	public void runClient() {
		ClientPacketHelper.openLiftCustomizationScreen(blockPos);
	}
}
