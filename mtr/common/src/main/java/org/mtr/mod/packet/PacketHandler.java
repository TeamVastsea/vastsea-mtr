package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public abstract class PacketHandler {

	public static final int MAX_STRING_LENGTH = Integer.MAX_VALUE / 3;

	public abstract void write(FriendlyByteBuf buffer);

	public void runServer(MinecraftServer server, ServerPlayer player) {
	}

	public void runClient() {
	}
}
