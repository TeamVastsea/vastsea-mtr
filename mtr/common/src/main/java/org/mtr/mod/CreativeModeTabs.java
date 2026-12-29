package org.mtr.mod;

import net.minecraft.resources.ResourceLocation;

import dev.architectury.registry.registries.RegistrySupplier;

import net.minecraft.world.item.ItemStack;

public final class CreativeModeTabs {

	static {
		CORE = MtrRegistry.registerCreativeTab(new ResourceLocation(Init.MOD_ID, "core"), () -> new ItemStack(Items.RAILWAY_DASHBOARD.get()));
		RAILWAY_FACILITIES = MtrRegistry.registerCreativeTab(new ResourceLocation(Init.MOD_ID, "railway_facilities"), () -> new ItemStack(Blocks.TICKET_PROCESSOR.get()));
		STATION_BUILDING_BLOCKS = MtrRegistry.registerCreativeTab(new ResourceLocation(Init.MOD_ID, "station_building_blocks"), () -> new ItemStack(Blocks.LOGO.get()));
		ESCALATORS_LIFTS = MtrRegistry.registerCreativeTab(new ResourceLocation(Init.MOD_ID, "escalators_lifts"), () -> new ItemStack(Items.ESCALATOR.get()));
	}

	public static final RegistrySupplier<net.minecraft.world.item.CreativeModeTab> CORE;
	public static final RegistrySupplier<net.minecraft.world.item.CreativeModeTab> RAILWAY_FACILITIES;
	public static final RegistrySupplier<net.minecraft.world.item.CreativeModeTab> STATION_BUILDING_BLOCKS;
	public static final RegistrySupplier<net.minecraft.world.item.CreativeModeTab> ESCALATORS_LIFTS;

	public static void init() {
		Init.LOGGER.info("Registering Minecraft Transit Railway creative mode tabs");
	}
}
