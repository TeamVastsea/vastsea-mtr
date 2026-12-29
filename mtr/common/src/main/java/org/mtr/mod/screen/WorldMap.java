package org.mtr.mod.screen;

import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.client.renderer.texture.DynamicTexture;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.Level;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.ints.IntIntImmutablePair;
import org.mtr.mod.Init;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Represents a Level Map that is drawn as the background in the WidgetMap.
 */
public class WorldMap {

	private final Object2ObjectOpenHashMap<IntIntImmutablePair, MapImage> mapImages = new Object2ObjectOpenHashMap<>();
	private final DashboardMapCompat externalMap = DashboardMapCompat.factory.get();
	private final Map<IntIntImmutablePair, Path> cachedTiles = new HashMap<>();
	private Path cacheDirectory;
	private boolean cacheInitialized;
	public static Supplier<String> cacheWorldIdentity = () -> null;
	private MapOverlayMode mapOverlayMode;
	private double updateMapTimer;

	public static final int CHUNK_SIZE = 16;
	private static final int UPDATE_FREQUENCY = 40;
	private static final double LIGHT_DIM_FACTOR = 4;

	public WorldMap() {
		updateMapTimer = -1;
		mapOverlayMode = MapOverlayMode.TOP_VIEW;
	}

	public void tick(Level world, LocalPlayer player, float delta) {
		if (externalMap != null) return;
		if (!cacheInitialized) {
			initializeCache(world);
		}
		if (player == null) {
			return;
		}
		if (updateMapTimer == -1 || updateMapTimer >= UPDATE_FREQUENCY) {
			updateMapTimer = 0;
			updateMap(world, player);
		}

		for (final MapImage mapImage : new Object2ObjectOpenHashMap<>(mapImages).values()) {
			if (mapOverlayMode != MapOverlayMode.TOP_VIEW && !world.getChunkSource().hasChunk(mapImage.chunkX, mapImage.chunkZ)) {
				mapImage.dispose();
				mapImages.remove(new IntIntImmutablePair(mapImage.chunkX, mapImage.chunkZ));
			}
		}

		updateMapTimer += delta;
	}

	public void forEachTile(Level world, int minX, int minZ, int maxX, int maxZ, Consumer<DashboardMapCompat.Tile> callback) {
		if (externalMap != null) {
			externalMap.forEachTile(minX, minZ, maxX, maxZ, mapOverlayMode, callback);
			return;
		}
		for (final MapImage tile : new Object2ObjectOpenHashMap<>(mapImages).values()) {
			if (!world.getChunkSource().hasChunk(tile.chunkX, tile.chunkZ) && !isVisible(tile.chunkX, tile.chunkZ, minX, minZ, maxX, maxZ)) {
				tile.dispose();
				mapImages.remove(new IntIntImmutablePair(tile.chunkX, tile.chunkZ));
			}
		}
		if (mapOverlayMode == MapOverlayMode.TOP_VIEW) {
			cachedTiles.forEach((position, path) -> {
				if (!mapImages.containsKey(position) && isVisible(position.leftInt(), position.rightInt(), minX, minZ, maxX, maxZ)) {
					try (final InputStream input = Files.newInputStream(path)) {
						final NativeImage image = NativeImage.read(input);
						if (image.getWidth() != CHUNK_SIZE || image.getHeight() != CHUNK_SIZE) {
							image.close();
							return;
						}
						final MapImage tile = new MapImage(position.leftInt(), position.rightInt(), new DynamicTexture(image));
						tile.texture.upload();
						mapImages.put(position, tile);
					} catch (IOException exception) {
						Init.LOGGER.debug("Could not read dashboard map tile", exception);
					}
				}
			});
		}
		mapImages.values().forEach(mapImage -> {
			if (!mapImage.disposed && isVisible(mapImage.chunkX, mapImage.chunkZ, minX, minZ, maxX, maxZ)) {
				callback.accept(new DashboardMapCompat.Tile(mapImage.textureId, mapImage.chunkX * CHUNK_SIZE, mapImage.chunkZ * CHUNK_SIZE, CHUNK_SIZE));
			}
		});
	}

	private static boolean isVisible(int chunkX, int chunkZ, int minX, int minZ, int maxX, int maxZ) {
		return chunkX >= Math.floorDiv(minX, CHUNK_SIZE) && chunkX <= Math.floorDiv(maxX, CHUNK_SIZE)
				&& chunkZ >= Math.floorDiv(minZ, CHUNK_SIZE) && chunkZ <= Math.floorDiv(maxZ, CHUNK_SIZE);
	}

	private void initializeCache(Level world) {
		cacheInitialized = true;
		final String identity = cacheWorldIdentity.get();
		if (identity == null) {
			return;
		}
		final String directoryName = java.util.UUID.nameUUIDFromBytes((identity + "\n" + Init.getWorldId(world)).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
		cacheDirectory = Minecraft.getInstance().gameDirectory.toPath().resolve("config/mtr-dashboard-map").resolve(directoryName);
		try {
			Files.createDirectories(cacheDirectory);
			try (final Stream<Path> paths = Files.list(cacheDirectory)) {
				paths.forEach(path -> {
					final String name = path.getFileName().toString();
					if (name.matches("-?\\d+_-?\\d+\\.png")) {
						final String[] coordinates = name.substring(0, name.length() - 4).split("_");
						try {
							cachedTiles.put(new IntIntImmutablePair(Integer.parseInt(coordinates[0]), Integer.parseInt(coordinates[1])), path);
						} catch (NumberFormatException ignored) {
						}
					}
				});
			}
		} catch (IOException exception) {
			Init.LOGGER.warn("Could not initialize dashboard map cache", exception);
			cacheDirectory = null;
		}
	}

	private void saveTile(MapImage tile, int[] pixels) {
		if (cacheDirectory == null || mapOverlayMode != MapOverlayMode.TOP_VIEW || Arrays.equals(tile.savedPixels, pixels)) {
			return;
		}
		final Path path = cacheDirectory.resolve(tile.chunkX + "_" + tile.chunkZ + ".png");
		final Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
		try {
			tile.texture.getPixels().writeToFile(temporary);
			Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
			cachedTiles.put(new IntIntImmutablePair(tile.chunkX, tile.chunkZ), path);
			tile.savedPixels = pixels;
		} catch (IOException exception) {
			Init.LOGGER.debug("Could not save dashboard map tile", exception);
		}
	}

	public void updateMap(Level world, LocalPlayer player) {
		if (externalMap != null || player == null) {
			return;
		}
		final int radius = net.minecraft.client.Minecraft.getInstance().options.renderDistance().get() + 1;
		final net.minecraft.world.level.chunk.ChunkSource chunkManager = world.getChunkSource();

		for (int i = -radius; i < radius + 1; i++) {
			for (int j = -radius; j < radius + 1; j++) {
				final int posX = player.blockPosition().getX() + (i * CHUNK_SIZE);
				final int posZ = player.blockPosition().getZ() + (j * CHUNK_SIZE);
				final int chunkX = (int) Math.floor(posX / 16.0);
				final int chunkZ = (int) Math.floor(posZ / 16.0);
				if (!chunkManager.hasChunk(chunkX, chunkZ)) {
					continue;
				}

				final int chunkXStart = chunkX * CHUNK_SIZE;
				final int chunkZStart = chunkZ * CHUNK_SIZE;
				final IntIntImmutablePair chunkXZ = new IntIntImmutablePair(chunkX, chunkZ);

				MapImage mapTexture = mapImages.get(chunkXZ);

				if (mapTexture == null) {
					final NativeImage nativeImage = new NativeImage(CHUNK_SIZE, CHUNK_SIZE, false);
					mapTexture = new MapImage(chunkX, chunkZ, new DynamicTexture(nativeImage));
					mapImages.put(chunkXZ, mapTexture);
				}

				final int[] pixels = new int[CHUNK_SIZE * CHUNK_SIZE];
				// Loop each block in chunk
				for (int k = 0; k < CHUNK_SIZE; k++) {
					for (int l = 0; l < CHUNK_SIZE; l++) {
						final int blockX = chunkXStart + k;
						final int blockZ = chunkZStart + l;
						// The Y position of the highest block in this coordinates
						final int topY = world.getHeight(Heightmap.Types.MOTION_BLOCKING, blockX, blockZ) - 1;
						final int blockY;
						if (mapOverlayMode == MapOverlayMode.TOP_VIEW) {
							blockY = topY;
						} else {
							int currentY = Math.min(topY, player.blockPosition().getY());

							if (currentY != topY) {
								// Find lowest Y level so it can be projected
								while (true) {
									if (currentY < -64 || !world.getBlockState(Init.newBlockPos(blockX, currentY, blockZ)).isAir()) {
										break;
									} else {
										currentY--;
									}
								}
							}

							blockY = currentY;
						}

						final BlockPos finalPos = Init.newBlockPos(blockX, blockY, blockZ);
						final int lightLevel;
						if (mapOverlayMode.calculateLight) {
							final BlockPos lightReferencePos = finalPos.above();
							lightLevel = Math.max(world.getBrightness(LightLayer.BLOCK, lightReferencePos), world.getBrightness(LightLayer.SKY, lightReferencePos));
						} else {
							lightLevel = 15;
						}

						final NativeImage nativeImage = mapTexture.texture.getPixels();
						if (nativeImage != null) {
							final int northY = mapOverlayMode == MapOverlayMode.TOP_VIEW && world.getChunkSource().hasChunk(chunkX, Math.floorDiv(blockZ - 1, CHUNK_SIZE)) ? world.getHeight(Heightmap.Types.MOTION_BLOCKING, blockX, blockZ - 1) - 1 : topY;
							final double shade = topY > northY ? 1.2 : topY < northY ? 1.7 : 1.4;
							final int color = convertColorABGR(divideColorRGB(world.getBlockState(finalPos).getBlock().defaultMapColor().col, mapOverlayMode == MapOverlayMode.TOP_VIEW ? shade : 1 + ((15 - lightLevel) / LIGHT_DIM_FACTOR)));
							pixels[l * CHUNK_SIZE + k] = color;
							nativeImage.setPixelRGBA(k, l, color);
						}
					}
				}

				mapTexture.texture.upload();
				saveTile(mapTexture, pixels);
			}
		}
	}

	private static int convertColorABGR(int rgb) {
		final int a = 255;
		final int r = (rgb >> 16) & 255;
		final int g = (rgb >> 8) & 255;
		final int b = (rgb) & 255;
		return a << 24 | b << 16 | g << 8 | r;
	}

	private static int divideColorRGB(int color, double amount) {
		final int r = (int) (((color >> 16) & 0xFF) / amount);
		final int g = (int) (((color >> 8) & 0xFF) / amount);
		final int b = (int) ((color & 0xFF) / amount);
		return (r << 16) + (g << 8) + b;
	}

	public void setMapOverlayMode(MapOverlayMode overlayMode) {
		if (this.mapOverlayMode != overlayMode) {
			disposeImages();
			this.mapOverlayMode = overlayMode;
		}
	}

	public boolean isMapOverlayMode(MapOverlayMode mapOverlayMode) {
		return this.mapOverlayMode == mapOverlayMode;
	}

	public void disposeImages() {
		if (externalMap != null) externalMap.close();
		for (MapImage image : mapImages.values()) {
			image.dispose();
		}
		mapImages.clear();
	}

	public static class MapImage {

		public final ResourceLocation textureId;
		public final DynamicTexture texture;
		public final int chunkX;
		public final int chunkZ;
		private boolean disposed;
		private int[] savedPixels;

		private MapImage(int chunkX, int chunkZ, DynamicTexture texture) {
			this.textureId = net.minecraft.client.Minecraft.getInstance().getTextureManager().register("mtr_dashboard_map", (net.minecraft.client.renderer.texture.DynamicTexture) texture);
			this.texture = texture;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
		}

		public void dispose() {
			this.disposed = true;
			net.minecraft.client.Minecraft.getInstance().getTextureManager().release(this.textureId);
		}

		public boolean disposed() {
			return this.disposed;
		}
	}

	public enum MapOverlayMode {
		TOP_VIEW(false),
		CURRENT_Y(true);

		public final boolean calculateLight;

		MapOverlayMode(boolean calculateLight) {
			this.calculateLight = calculateLight;
		}
	}
}
