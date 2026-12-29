package org.mtr.mod;

import net.minecraft.resources.ResourceLocation;

import dev.architectury.registry.registries.RegistrySupplier;

import org.mtr.mod.entity.EntityRendering;

public final class EntityTypes {

	static {
		RENDERING = MtrRegistry.registerEntityType(new ResourceLocation(Init.MOD_ID, "rendering"), EntityRendering::new, Float.MIN_VALUE, Float.MIN_VALUE);
	}

	public static final RegistrySupplier<net.minecraft.world.entity.EntityType<EntityRendering>> RENDERING;

	public static void init() {
		Init.LOGGER.info("Registering Minecraft Transit Railway entity types");
	}
}
