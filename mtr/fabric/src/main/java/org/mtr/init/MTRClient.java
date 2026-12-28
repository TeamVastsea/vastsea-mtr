package org.mtr.init;

import net.fabricmc.api.ClientModInitializer;
import org.mtr.mod.InitClient;

public final class MTRClient implements ClientModInitializer {

	@Override
	public void onInitializeClient() {
		org.mtr.mod.packet.PacketTimetable.serverHost = () -> {
            final net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
            return client.getServer() != null || client.getCurrentServerEntry() == null ? "localhost" :
                    net.minecraft.client.network.ServerAddress.parse(client.getCurrentServerEntry().address).getAddress();
        };
        InitClient.init();
		FabricDebugCommands.init();
	}
}
