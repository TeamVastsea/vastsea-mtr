package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;

public final class PacketDeleteRailAction extends PacketHandler {

	private final long id;

	public PacketDeleteRailAction(FriendlyByteBuf packetBufferReceiver) {
		id = packetBufferReceiver.readLong();
	}

	public PacketDeleteRailAction(long id) {
		this.id = id;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeLong(id);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		Init.getRailActionModule(serverPlayerEntity.serverLevel(), railActionModule -> railActionModule.removeRailAction(id));
	}
}
