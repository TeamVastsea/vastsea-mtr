package org.mtr.init;

import net.fabricmc.api.ClientModInitializer;
import org.mtr.mod.InitClient;

public final class MTRClient implements ClientModInitializer {

	@Override
	public void onInitializeClient() {
		org.mtr.mod.packet.PacketTimetable.serverHost = () -> {
            final net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
            return client.getSingleplayerServer() != null || client.getCurrentServer() == null ? "localhost" :
                    net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(client.getCurrentServer().ip).getHost();
        };
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> InitClient.onChunkLoaded());
		InitClient.init(Runnable::run, Runnable::run);
		FabricDebugCommands.init();
	}
}
