package org.mtr.init;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;
import org.mtr.mapping.holder.Screen;
import org.mtr.mod.screen.ConfigScreen;
import org.mtr.mod.Init;
import org.mtr.mod.InitClient;
import org.mtr.mod.screen.WorldMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

@Mod(Init.MOD_ID)
public final class MTR {

	public MTR() {
		Init.init();
		DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> MTR::initClient);
	}
	private static void initClient() {
		WorldMap.cacheWorldIdentity = () -> {
			final Minecraft minecraft = Minecraft.getInstance();
			if (minecraft.getSingleplayerServer() != null) {
				return "local:" + minecraft.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
			}
			return minecraft.getCurrentServer() == null ? null : "remote:" + minecraft.getCurrentServer().ip;
		};
		ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
				() -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> new ConfigScreen(new Screen(parent))));
		InitClient.init();
	}
}
