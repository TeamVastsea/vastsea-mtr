package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraft.core.BlockPos;

public final class PacketOpenPIDSConfigScreen extends PacketHandler {

	private final BlockPos blockPos;
	private final int maxArrivals;

	public PacketOpenPIDSConfigScreen(FriendlyByteBuf packetBufferReceiver) {
		blockPos = packetBufferReceiver.readBlockPos();
		maxArrivals = packetBufferReceiver.readInt();
	}

	public PacketOpenPIDSConfigScreen(BlockPos blockPos, int maxArrivals) {
		this.blockPos = blockPos;
		this.maxArrivals = maxArrivals;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeBlockPos(blockPos);
		packetBufferSender.writeInt(maxArrivals);
	}

	@Override
	public void runClient() {
		ClientPacketHelper.openPIDSConfigScreen(blockPos, maxArrivals);
	}
}
