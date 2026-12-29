package org.mtr.mod.screen;

import net.minecraft.resources.ResourceLocation;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Optional map providers own their terrain generation, textures and on-disk cache. */
public abstract class DashboardMapCompat {

	public static Supplier<DashboardMapCompat> factory = () -> null;

	public record Tile(ResourceLocation texture, int x, int z, int size) { }

	public abstract void forEachTile(int minX, int minZ, int maxX, int maxZ, WorldMap.MapOverlayMode mode, Consumer<Tile> callback);

	public abstract void close();
}
