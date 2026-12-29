package org.mtr.init;

import dev.architectury.platform.forge.EventBuses;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;
import org.mtr.mod.screen.ConfigScreen;
import org.mtr.mod.Init;
import org.mtr.mod.InitClient;
import org.mtr.mod.screen.WorldMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

@Mod(Init.MOD_ID)
public final class MTR {

	public MTR() {
		EventBuses.registerModEventBus(Init.MOD_ID, FMLJavaModLoadingContext.get().getModEventBus());
		Init.init();
		DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> MTR::initClient);
	}
	private static void initClient() {
		net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.ScreenEvent.Opening event) -> {
            if (Minecraft.getInstance().getSingleplayerServer() != null
                    && org.mtr.core.timetable.EditorServer.editorRecentlyActive()
                    && event.getNewScreen() instanceof net.minecraft.client.gui.screens.PauseScreen
                    && event.getNewScreen().getTitle().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents title
                    && title.getKey().equals("menu.paused")) {
                event.setCanceled(true);
                Minecraft.getInstance().getSoundManager().resume();
            }
        });
        org.mtr.mod.packet.PacketTimetable.serverHost = () -> {
            final Minecraft minecraft = Minecraft.getInstance();
            return minecraft.getSingleplayerServer() != null || minecraft.getCurrentServer() == null ? "localhost" : net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(minecraft.getCurrentServer().ip).getHost();
        };
        WorldMap.cacheWorldIdentity = () -> {
			final Minecraft minecraft = Minecraft.getInstance();
			if (minecraft.getSingleplayerServer() != null) {
				return "local:" + minecraft.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
			}
			return minecraft.getCurrentServer() == null ? null : "remote:" + minecraft.getCurrentServer().ip;
		};
		ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
				() -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> new ConfigScreen(parent)));
		net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.level.ChunkEvent.Load event) -> {
			if (event.getLevel().isClientSide()) InitClient.onChunkLoaded();
		});
		final var modBus = FMLJavaModLoadingContext.get().getModEventBus();
		InitClient.init(action -> modBus.addListener((net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(action)),
				action -> modBus.addListener((net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers event) -> action.run()));
	}
}
