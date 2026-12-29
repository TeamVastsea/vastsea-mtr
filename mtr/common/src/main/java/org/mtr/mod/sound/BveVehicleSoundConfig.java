package org.mtr.mod.sound;

import org.apache.commons.io.IOUtils;
import net.minecraft.resources.ResourceLocation;
import org.mtr.mod.Init;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class BveVehicleSoundConfig {

	public final String baseName;
	public final String audioBaseName;
	public final BveConfigFile config;
	public final BveMotorDataBase motorData;

	public BveVehicleSoundConfig(String baseName) {
		final ResourceLocation baseLocation = baseName.contains(":") ? new ResourceLocation(baseName) : new ResourceLocation(Init.MOD_ID, baseName);

		this.baseName = baseLocation.toString();
		final String configBaseName = baseLocation.getNamespace() + ":sounds/" + baseLocation.getPath();
		audioBaseName = baseLocation.getNamespace() + ":" + baseLocation.getPath() + "_";
		config = new BveConfigFile(readResource(new ResourceLocation(configBaseName + "/sound.cfg")), this);
		if (config.motorNoiseDataType == 4) {
			motorData = new BveMotorData4(configBaseName);
		} else {
			motorData = new BveMotorData5(configBaseName);
		}
	}

	public static String readResource(ResourceLocation location) {
		try (java.io.InputStream input = net.minecraft.client.Minecraft.getInstance().getResourceManager().open(location)) {
			return IOUtils.toString(input, StandardCharsets.UTF_8);
		} catch (IOException ignored) {
			return "";
		}
	}
}
