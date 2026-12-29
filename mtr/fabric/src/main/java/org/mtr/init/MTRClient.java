package org.mtr.init;

import net.fabricmc.api.ClientModInitializer;
import org.mtr.mod.InitClient;

public final class MTRClient implements ClientModInitializer {

	@Override
	public void onInitializeClient() {
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> InitClient.onChunkLoaded());
		InitClient.init(Runnable::run, Runnable::run);
		FabricDebugCommands.init();
	}
}
