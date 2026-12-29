package org.mtr.mod;

import dev.architectury.registry.CreativeTabRegistry;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.entity.Entity;

import java.util.Arrays;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

public final class MtrRegistry {

	private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Init.MOD_ID, Registries.BLOCK);
	private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Init.MOD_ID, Registries.ITEM);
	private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Init.MOD_ID, Registries.BLOCK_ENTITY_TYPE);
	private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Init.MOD_ID, Registries.ENTITY_TYPE);
	private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Init.MOD_ID, Registries.CREATIVE_MODE_TAB);
	private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Init.MOD_ID, Registries.SOUND_EVENT);

	private MtrRegistry() {
	}

	public static void init() {
		BLOCKS.register();
		ITEMS.register();
		BLOCK_ENTITIES.register();
		ENTITIES.register();
		TABS.register();
		SOUNDS.register();
	}

	public static RegistrySupplier<Block> registerBlock(ResourceLocation id, Supplier<Block> supplier) {
		return BLOCKS.register(id, supplier);
	}

	@SafeVarargs
	public static RegistrySupplier<Block> registerBlockWithBlockItem(ResourceLocation id, Supplier<Block> supplier, RegistrySupplier<CreativeModeTab>... tabs) {
		return registerBlockWithBlockItem(id, supplier, BlockItem::new, tabs);
	}

	@SafeVarargs
	public static RegistrySupplier<Block> registerBlockWithBlockItem(ResourceLocation id, Supplier<Block> supplier, BiFunction<Block, Item.Properties, BlockItem> factory, RegistrySupplier<CreativeModeTab>... tabs) {
		final RegistrySupplier<Block> block = registerBlock(id, supplier);
		final RegistrySupplier<Item> item = ITEMS.register(id, () -> factory.apply(block.get(), new Item.Properties()));
		for (RegistrySupplier<CreativeModeTab> tab : tabs) {
			CreativeTabRegistry.append(tab, item);
		}
		return block;
	}

	@SafeVarargs
	public static RegistrySupplier<Item> registerItem(ResourceLocation id, Function<Item.Properties, Item> factory, RegistrySupplier<CreativeModeTab>... tabs) {
		final RegistrySupplier<Item> item = ITEMS.register(id, () -> factory.apply(new Item.Properties()));
		for (RegistrySupplier<CreativeModeTab> tab : tabs) {
			CreativeTabRegistry.append(tab, item);
		}
		return item;
	}

	@SafeVarargs
	public static <T extends BlockEntity> RegistrySupplier<BlockEntityType<T>> registerBlockEntityType(ResourceLocation id, BiFunction<BlockPos, BlockState, T> factory, Supplier<Block>... blocks) {
		return BLOCK_ENTITIES.register(id, () -> BlockEntityType.Builder.of(
				factory::apply,
				Arrays.stream(blocks).map(Supplier::get).toArray(Block[]::new)).build(null));
	}

	public static <T extends Entity> RegistrySupplier<EntityType<T>> registerEntityType(ResourceLocation id, EntityType.EntityFactory<T> factory, float width, float height) {
		return ENTITIES.register(id, () -> EntityType.Builder.of(factory, MobCategory.MISC).sized(width, height).noSave().build(id.toString()));
	}

	public static RegistrySupplier<CreativeModeTab> registerCreativeTab(ResourceLocation id, Supplier<net.minecraft.world.item.ItemStack> icon) {
		return TABS.register(id, () -> CreativeTabRegistry.create(Component.translatable("itemGroup." + id.getNamespace() + "." + id.getPath()), icon));
	}

	public static RegistrySupplier<SoundEvent> registerSoundEvent(ResourceLocation id) {
		return SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(id));
	}
}
