package org.mtr.compat;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.mtr.mod.Init;

@Mod.EventBusSubscriber(modid = Init.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DistantHorizonsForgeClient {

	@SubscribeEvent
	public static void setup(FMLClientSetupEvent event) {
		if (ModList.get().isLoaded("distanthorizons")) {
			event.enqueueWork(() -> {
				if (!DistantHorizonsClient.setup()) return;
				MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, DistantHorizonsForgeClient::renderVehiclesAfterWorld);
				MinecraftForge.EVENT_BUS.addListener((TickEvent.RenderTickEvent tick) -> {
					if (tick.phase == TickEvent.Phase.START) DistantHorizonsClient.beginFrame();
				});
			});
		}
	}

	private static void renderVehiclesAfterWorld(RenderLevelStageEvent event) {
		if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
			DistantHorizonsClient.renderVehiclesAfterWorld(event.getPoseStack(), event.getCamera().getPosition());
		}
	}
}
