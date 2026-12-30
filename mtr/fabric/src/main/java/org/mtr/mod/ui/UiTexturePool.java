package org.mtr.mod.ui;

import org.mtr.mapping.holder.*;
import org.mtr.mod.Init;
import org.mtr.mod.render.MainRenderer;
import org.mtr.mod.render.MoreRenderLayers;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.*;

/** Render-thread texture ownership and a bounded worker-side raster cache. */
final class UiTexturePool {
	private static final long LIMIT = 64L << 20;
	private static final long FRAME_BYTES = 8L << 20;
	private static final int MAX_ENTRIES = 512;
	private static final Map<Key, Texture> textures = new LinkedHashMap<>(16, .75F, true);
	private static final Map<Key, BufferedImage> images = new LinkedHashMap<>(16, .75F, true);
	private static volatile long textureBytes;
	private static volatile int textureCount;
	private static long imageBytes, uploaded, uploadStart;
	private static int uploads;
	private static volatile long rasterizations, rasterHits, uploadCount, uploadBytes, textureHits;
	private static volatile long expressions, partialRasters, rasterPixels, partialUploads;

	static final class Key {
		final long generation;
		final int width, height;
		final List<List<Object>> commands;

		Key(long generation, int width, int height, List<List<Object>> commands) {
			this.generation = generation;
			this.width = width;
			this.height = height;
			this.commands = commands;
		}

		long bytes() {
			return 4L * width * height;
		}

		@Override
		public boolean equals(Object other) {
			if (!(other instanceof Key)) return false;
			final Key key = (Key) other;
			return generation == key.generation && width == key.width && height == key.height && commands.equals(key.commands);
		}

		@Override
		public int hashCode() {
			return Objects.hash(generation, width, height, commands);
		}
	}

	static final class Texture {
		final Identifier id = new Identifier(Init.MOD_ID, "vehicle_ui/" + UUID.randomUUID());
		int references;
		long lastUse;
		NativeImageBackedTexture nativeTexture;
		Key key;
		boolean valid = true;

		void destroy() {
			valid = false;
			MainRenderer.cancelRender(id);
			MoreRenderLayers.removeFromCache(id);
			MinecraftClient.getInstance().getTextureManager().destroyTexture(id);
		}
	}

	static final class Raster {
		final BufferedImage image;
		final Key base;
		final Rectangle dirty;

		Raster(BufferedImage image, Key base, Rectangle dirty) {
			this.image = image;
			this.base = base;
			this.dirty = dirty;
		}
	}

	static BufferedImage paint(Key key) {
		return paint(key, null).image;
	}

	static synchronized Raster paint(Key key, Key previous) {
		final Key base = compatible(key, previous) ? previous : null;
		final Rectangle dirty = UiDirtyRegion.between(base == null ? null : base.commands, key.commands, key.width, key.height);
		BufferedImage image = images.get(key);
		if (image == null) {
			final BufferedImage old = base == null ? null : images.get(base);
			final boolean partial = old != null && area(dirty) < (long) key.width * key.height;
			image = partial ? UiPage.paint(key.commands, key.width, key.height, old, dirty) : UiPage.paint(key.commands, key.width, key.height);
			rasterizations++;
			if (partial) partialRasters++;
			rasterPixels += partial ? area(dirty) : (long) key.width * key.height;
			images.put(key, image);
			imageBytes += key.bytes();
			final Iterator<Key> iterator = images.keySet().iterator();
			while ((imageBytes > LIMIT || images.size() > MAX_ENTRIES) && iterator.hasNext()) {
				imageBytes -= iterator.next().bytes();
				iterator.remove();
			}
		} else rasterHits++;
		return new Raster(image, base, dirty);
	}

	private static boolean compatible(Key a, Key b) {
		return b != null && a.generation == b.generation && a.width == b.width && a.height == b.height;
	}

	private static long area(Rectangle rectangle) {
		return (long) rectangle.width * rectangle.height;
	}


	static void expressionEvaluated() {
		expressions++;
	}

	static long[] statistics() {
		return new long[]{expressions, rasterizations, rasterHits, uploadCount, uploadBytes, textureHits, textureBytes, textureCount, partialRasters, rasterPixels, partialUploads};
	}

	static void beginFrame() {
		uploaded = 0;
		uploads = 0;
		uploadStart = 0;
		evict(0, true);
	}

	static Texture acquire(Key key, Raster raster, boolean continuous, Texture previous) {
		Texture texture = textures.get(key);
		if (texture != null) {
			textureHits++;
		} else {
			if (uploads > 0 && (System.nanoTime() - uploadStart > 2_000_000 || uploads >= 4)) return null;
			final Rectangle full = new Rectangle(0, 0, key.width, key.height);
			// Small updates may reuse an exclusive texture; large discrete pages remain cached.
			texture = continuous || area(raster.dirty) * 4 < area(full) ? reusable(key, previous, raster.base) : null;
			final Rectangle dirty;
			if (texture == null || !compatible(key, texture.key)) dirty = full;
			else if (texture.key.equals(raster.base)) dirty = raster.dirty;
			else dirty = UiDirtyRegion.between(texture.key.commands, key.commands, key.width, key.height);
			final long bytes = 4 * area(dirty);
			if (uploads > 0 && (uploaded + bytes > FRAME_BYTES || System.nanoTime() - uploadStart > 2_000_000)) return null;
			if (texture == null) {
				evict(key.bytes(), false);
				if (textureBytes + key.bytes() > LIMIT || textures.size() >= MAX_ENTRIES) return null;
			}
			if (uploads == 0) uploadStart = System.nanoTime();
			if (texture == null) {
				final NativeImage pixels = new NativeImage(NativeImageFormat.getAbgrMapped(), key.width, key.height, false);
				try {
					copyPixels(raster.image, pixels, full);
					texture = new Texture();
					texture.nativeTexture = new NativeImageBackedTexture(pixels);
					MinecraftClient.getInstance().getTextureManager().registerTexture(texture.id, new AbstractTexture(texture.nativeTexture.data));
				} catch (RuntimeException | Error e) {
					if (texture != null && texture.nativeTexture != null) texture.nativeTexture.close();
					else pixels.close();
					throw e;
				}
				textureBytes += key.bytes();
				textureCount++;
				// The native texture constructor allocates and uploads the complete image.
				uploaded += key.bytes();
				uploads++;
				uploadCount++;
				uploadBytes += key.bytes();
			} else {
				final Texture reused = texture;
				try {
					if (!dirty.isEmpty()) {
						final NativeImage pixels = texture.nativeTexture.getImage();
						copyPixels(raster.image, pixels, dirty);
						if (dirty.equals(full)) texture.nativeTexture.upload();
						else {
							texture.nativeTexture.bindTexture();
							pixels.upload(0, dirty.x, dirty.y, dirty.x, dirty.y, dirty.width, dirty.height,
									false, false, false, false);
							partialUploads++;
						}
						uploaded += bytes;
						uploads++;
						uploadCount++;
						uploadBytes += bytes;
					}
				} catch (RuntimeException | Error e) {
					textures.values().removeIf(value -> value == reused);
					textureBytes -= key.bytes();
					textureCount--;
					reused.destroy();
					throw e;
				}
				textures.values().removeIf(value -> value == reused);
			}
			texture.key = key;
			textures.put(key, texture);
		}
		texture.references++;
		texture.lastUse = MainRenderer.getTimerMillis();
		return texture;
	}

	private static Texture reusable(Key key, Texture previous, Key base) {
		final long now = MainRenderer.getTimerMillis();
		Texture idle = null;
		for (Texture texture : textures.values()) {
			if (texture.key.width != key.width || texture.key.height != key.height) continue;
			if (texture == previous && texture.references == 1) return texture;
			if (texture.references == 0 && texture.lastUse < now) {
				if (texture.key.equals(base)) return texture;
				if (idle == null) idle = texture;
			}
		}
		return idle;
	}

	private static void copyPixels(BufferedImage image, NativeImage pixels, Rectangle region) {
		final int[] row = new int[region.width];
		for (int y = region.y; y < region.y + region.height; y++) {
			image.getRGB(region.x, y, region.width, 1, row, 0, region.width);
			for (int x = 0; x < region.width; x++) {
				final int argb = row[x];
				pixels.setPixelColor(region.x + x, y, (argb & 0xFF00FF00) | (argb >> 16 & 255) | ((argb & 255) << 16));
			}
		}
	}

	static boolean isCapacityBlocked(Key key) {
		return !textures.containsKey(key) && (textureBytes + key.bytes() > LIMIT || textures.size() >= MAX_ENTRIES);
	}

	static void release(Texture texture) {
		if (texture != null) {
			texture.references--;
			texture.lastUse = MainRenderer.getTimerMillis();
		}
	}

	private static void evict(long required, boolean expired) {
		final long now = MainRenderer.getTimerMillis();
		final Iterator<Map.Entry<Key, Texture>> iterator = textures.entrySet().iterator();
		while (iterator.hasNext()) {
			final Map.Entry<Key, Texture> entry = iterator.next();
			final Texture texture = entry.getValue();
			if (texture.references == 0 && texture.lastUse < now &&
					(textureBytes + required > LIMIT || required > 0 && textures.size() >= MAX_ENTRIES || expired && now - texture.lastUse >= 30000)) {
				texture.destroy();
				textureBytes -= entry.getKey().bytes();
				textureCount--;
				iterator.remove();
			}
		}
	}

	static synchronized void clearRaster() {
		images.clear();
		imageBytes = 0;
	}

	static void clear() {
		textures.values().forEach(Texture::destroy);
		textures.clear();
		textureBytes = 0;
		textureCount = 0;
		// Raster data is released on the worker after previously submitted jobs.
	}

	private UiTexturePool() {}
}
