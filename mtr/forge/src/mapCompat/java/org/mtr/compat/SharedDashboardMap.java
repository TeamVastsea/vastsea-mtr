package org.mtr.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mod.Init;
import org.mtr.mod.screen.DashboardMapCompat;
import org.mtr.mod.screen.WorldMap;

import java.io.File;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Borrows the map mod's live GPU textures and lets it load its own saved regions. */
@Mod.EventBusSubscriber(modid = Init.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SharedDashboardMap extends DashboardMapCompat {

	private final Source source;
	private final String texturePrefix = "shared_dashboard/" + java.util.UUID.randomUUID() + "/";
	private final Map<Integer, ResourceLocation> textures = new HashMap<>();
	private final Set<Integer> visibleTextures = new HashSet<>();
	private boolean failed;

	private SharedDashboardMap(Source source) {
		this.source = source;
	}

	@SubscribeEvent
	public static void setup(FMLClientSetupEvent event) {
		final boolean journeyMap = ModList.get().isLoaded("journeymap");
		final boolean xaeroMap = ModList.get().isLoaded("xaeroworldmap");
		if (journeyMap || xaeroMap) {
			DashboardMapCompat.factory = () -> {
				try {
					return new SharedDashboardMap(journeyMap ? new JourneyMapSource() : new XaeroMapSource());
				} catch (ReflectiveOperationException | LinkageError exception) {
					Init.LOGGER.error("Could not connect the dashboard to the installed map mod", exception);
					// Keep terrain scanning and duplicate disk caching disabled for an installed provider.
					return new SharedDashboardMap((minX, minZ, maxX, maxZ, mode, callback) -> { });
				}
			};
		}
	}

	@Override
	public void forEachTile(int minX, int minZ, int maxX, int maxZ, WorldMap.MapOverlayMode mode, Consumer<Tile> callback) {
		if (failed || Minecraft.getInstance().level == null) return;
		visibleTextures.clear();
		final int previousTexture = RenderSystem.getShaderTexture(0);
		try {
			source.forEachTile(minX, minZ, maxX, maxZ, mode, (texture, x, z, size) -> {
				if (texture <= 0) return;
				visibleTextures.add(texture);
				final ResourceLocation location = textures.computeIfAbsent(texture, id -> {
					final ResourceLocation alias = new ResourceLocation(Init.MOD_ID, texturePrefix + id);
					Minecraft.getInstance().getTextureManager().register(alias, new BorrowedTexture(id));
					return alias;
				});
				callback.accept(new Tile(new Identifier(location), x, z, size));
			});
		} catch (ReflectiveOperationException | LinkageError exception) {
			failed = true;
			Init.LOGGER.error("Could not read terrain textures from the installed map mod", exception);
		} finally {
			RenderSystem.setShaderTexture(0, previousTexture);
			textures.entrySet().removeIf(entry -> {
				if (visibleTextures.contains(entry.getKey())) return false;
				Minecraft.getInstance().getTextureManager().release(entry.getValue());
				return true;
			});
		}
	}

	@Override
	public void close() {
		textures.values().forEach(Minecraft.getInstance().getTextureManager()::release);
		textures.clear();
		visibleTextures.clear();
	}

	@FunctionalInterface
	private interface TileConsumer {
		void accept(int texture, int x, int z, int size);
	}

	@FunctionalInterface
	private interface Source {
		void forEachTile(int minX, int minZ, int maxX, int maxZ, WorldMap.MapOverlayMode mode, TileConsumer callback) throws ReflectiveOperationException;
	}

	/** The provider retains ownership when the dashboard releases its texture aliases. */
	private static final class BorrowedTexture extends AbstractTexture {
		private final int texture;

		private BorrowedTexture(int texture) { this.texture = texture; }

		@Override
		public int getId() { return texture; }

		@Override
		public void releaseId() { }

		@Override
		public void close() { }

		@Override
		public void load(ResourceManager manager) { }
	}

	private static final class JourneyMapSource implements Source {
		private final Object cache;
		private final Method worldDirectory, coordinate, day, underground, imageSet, holder, texture, bindTexture;

		private JourneyMapSource() throws ReflectiveOperationException {
			String regionPackage = "journeymap.client.model.region.";
			String mapPackage = "journeymap.client.model.map.";
			try {
				Class.forName(regionPackage + "RegionCoord");
			} catch (ClassNotFoundException exception) {
				regionPackage = "journeymap.client.model.";
				mapPackage = regionPackage;
			}
			final Class<?> coordinateClass = Class.forName(regionPackage + "RegionCoord");
			final Class<?> mapType = Class.forName(mapPackage + "MapType");
			final Class<?> cacheClass = Class.forName(regionPackage + "RegionImageCache");
			cache = cacheClass.getField("INSTANCE").get(null);
			worldDirectory = Class.forName("journeymap.client.io.FileHandler").getMethod("getJMWorldDir", Minecraft.class);
			coordinate = coordinateClass.getMethod("fromRegionPos", File.class, int.class, int.class, ResourceKey.class);
			day = mapType.getMethod("day", ResourceKey.class);
			underground = mapType.getMethod("underground", Integer.class, ResourceKey.class);
			imageSet = cacheClass.getMethod("getRegionImageSet", coordinateClass);
			final Class<?> imageSetClass = Class.forName(regionPackage + "RegionImageSet");
			Method getHolder;
			try {
				getHolder = imageSetClass.getMethod("getHolderAsyncLoad", mapType);
			} catch (NoSuchMethodException exception) {
				getHolder = imageSetClass.getMethod("getHolder", mapType);
			}
			holder = getHolder;
			texture = Class.forName(regionPackage + "ImageHolder").getMethod("getTexture");
			final Class<?> textureClass = Class.forName("journeymap.client.texture.RegionTexture");
			Method bind;
			try {
				bind = textureClass.getMethod("bindRegionTexture");
			} catch (NoSuchMethodException exception) {
				bind = null;
			}
			bindTexture = bind;
		}

		@Override
		public void forEachTile(int minX, int minZ, int maxX, int maxZ, WorldMap.MapOverlayMode mode, TileConsumer callback) throws ReflectiveOperationException {
			final Minecraft minecraft = Minecraft.getInstance();
			if (minecraft.player == null) return;
			final File directory = (File) worldDirectory.invoke(null, minecraft);
			if (directory == null) return;
			final Object mapType = mode == WorldMap.MapOverlayMode.TOP_VIEW ? day.invoke(null, minecraft.level.dimension()) :
					underground.invoke(null, Integer.valueOf(Math.floorDiv(minecraft.player.getBlockY(), 16)), minecraft.level.dimension());
			for (int x = Math.floorDiv(minX, 512); x <= Math.floorDiv(maxX, 512); x++) {
				for (int z = Math.floorDiv(minZ, 512); z <= Math.floorDiv(maxZ, 512); z++) {
					final Object region = coordinate.invoke(null, directory, x, z, minecraft.level.dimension());
					final Object images = imageSet.invoke(cache, region);
					if (images == null) continue;
					final Object image = holder.invoke(images, mapType);
					if (image == null) continue;
					final AbstractTexture regionTexture = (AbstractTexture) texture.invoke(image);
					if (regionTexture == null) continue;
					if (bindTexture == null) regionTexture.bind();
					else bindTexture.invoke(regionTexture);
					callback.accept(regionTexture.getId(), x * 512, z * 512, 512);
				}
			}
		}
	}

	private static final class XaeroMapSource implements Source {
		private final Method session, processor, initialize, region, beforeRegion, finish, getTexture, textureId, caveLayer, regionExists;

		private XaeroMapSource() throws ReflectiveOperationException {
			final Class<?> sessionClass = Class.forName("xaero.map.WorldMapSession");
			final Class<?> processorClass = Class.forName("xaero.map.MapProcessor");
			final Class<?> regionClass = Class.forName("xaero.map.region.MapRegion");
			session = sessionClass.getMethod("getCurrentSession");
			processor = sessionClass.getMethod("getMapProcessor");
			initialize = processorClass.getMethod("initMinimapRender", int.class, int.class);
			region = processorClass.getMethod("getMapRegion", int.class, int.class, int.class, boolean.class);
			regionExists = processorClass.getMethod("regionExists", int.class, int.class, int.class);
			beforeRegion = processorClass.getMethod("beforeMinimapRegionRender", regionClass);
			finish = processorClass.getMethod("finalizeMinimapRender");
			caveLayer = processorClass.getMethod("getCurrentCaveLayer");
			getTexture = regionClass.getMethod("getTexture", int.class, int.class);
			textureId = Class.forName("xaero.map.region.texture.RegionTexture").getMethod("getGlColorTexture");
		}

		@Override
		public void forEachTile(int minX, int minZ, int maxX, int maxZ, WorldMap.MapOverlayMode mode, TileConsumer callback) throws ReflectiveOperationException {
			final Object currentSession = session.invoke(null);
			if (currentSession == null) return;
			final Object currentProcessor = processor.invoke(currentSession);
			if (currentProcessor == null) return;
			initialize.invoke(currentProcessor, (minX + maxX) / 2, (minZ + maxZ) / 2);
			try {
				final int layer = mode == WorldMap.MapOverlayMode.TOP_VIEW ? Integer.MAX_VALUE : (int) caveLayer.invoke(currentProcessor);
				for (int x = Math.floorDiv(minX, 512); x <= Math.floorDiv(maxX, 512); x++) {
					for (int z = Math.floorDiv(minZ, 512); z <= Math.floorDiv(maxZ, 512); z++) {
						final Object mapRegion = region.invoke(currentProcessor, layer, x, z, regionExists.invoke(currentProcessor, layer, x, z));
						if (mapRegion == null) continue;
						beforeRegion.invoke(currentProcessor, mapRegion);
						for (int tileX = 0; tileX < 8; tileX++) {
							for (int tileZ = 0; tileZ < 8; tileZ++) {
								final int blockX = x * 512 + tileX * 64;
								final int blockZ = z * 512 + tileZ * 64;
								if (blockX + 64 <= minX || blockZ + 64 <= minZ || blockX > maxX || blockZ > maxZ) continue;
								final Object tile = getTexture.invoke(mapRegion, tileX, tileZ);
								if (tile != null) callback.accept((int) textureId.invoke(tile), blockX, blockZ, 64);
							}
						}
					}
				}
			} finally {
				finish.invoke(currentProcessor);
			}
		}
	}
}
