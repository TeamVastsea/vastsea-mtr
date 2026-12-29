package org.mtr.mod;

import net.minecraft.resources.ResourceLocation;

import dev.architectury.registry.registries.RegistrySupplier;


public final class SoundEvents {

	static {
		TICKET_BARRIER = MtrRegistry.registerSoundEvent(new ResourceLocation(Init.MOD_ID, "ticket_barrier"));
		TICKET_BARRIER_CONCESSIONARY = MtrRegistry.registerSoundEvent(new ResourceLocation(Init.MOD_ID, "ticket_barrier_concessionary"));
		TICKET_PROCESSOR_ENTRY = MtrRegistry.registerSoundEvent(new ResourceLocation(Init.MOD_ID, "ticket_processor_entry"));
		TICKET_PROCESSOR_ENTRY_CONCESSIONARY = MtrRegistry.registerSoundEvent(new ResourceLocation(Init.MOD_ID, "ticket_processor_entry_concessionary"));
		TICKET_PROCESSOR_EXIT = MtrRegistry.registerSoundEvent(new ResourceLocation(Init.MOD_ID, "ticket_processor_exit"));
		TICKET_PROCESSOR_EXIT_CONCESSIONARY = MtrRegistry.registerSoundEvent(new ResourceLocation(Init.MOD_ID, "ticket_processor_exit_concessionary"));
		TICKET_PROCESSOR_FAIL = MtrRegistry.registerSoundEvent(new ResourceLocation(Init.MOD_ID, "ticket_processor_fail"));
	}

	public static final RegistrySupplier<net.minecraft.sounds.SoundEvent> TICKET_BARRIER;
	public static final RegistrySupplier<net.minecraft.sounds.SoundEvent> TICKET_BARRIER_CONCESSIONARY;
	public static final RegistrySupplier<net.minecraft.sounds.SoundEvent> TICKET_PROCESSOR_ENTRY;
	public static final RegistrySupplier<net.minecraft.sounds.SoundEvent> TICKET_PROCESSOR_ENTRY_CONCESSIONARY;
	public static final RegistrySupplier<net.minecraft.sounds.SoundEvent> TICKET_PROCESSOR_EXIT;
	public static final RegistrySupplier<net.minecraft.sounds.SoundEvent> TICKET_PROCESSOR_EXIT_CONCESSIONARY;
	public static final RegistrySupplier<net.minecraft.sounds.SoundEvent> TICKET_PROCESSOR_FAIL;

	public static void init() {
		Init.LOGGER.info("Registering Minecraft Transit Railway sound events");
	}
}
