package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;


public final class PacketOpenTicketMachineScreen extends PacketHandler {

	private final int balance;

	public PacketOpenTicketMachineScreen(FriendlyByteBuf packetBufferReceiver) {
		balance = packetBufferReceiver.readInt();
	}

	public PacketOpenTicketMachineScreen(int balance) {
		this.balance = balance;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeInt(balance);
	}

	@Override
	public void runClient() {
		ClientPacketHelper.openTicketMachineScreen(balance);
	}
}
