package org.mtr.mod.render;

import org.mtr.mapping.holder.Box;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.mapper.OptimizedModel;
import org.mtr.mapping.render.model.RawMesh;
import org.mtr.mapping.render.model.Face;
import org.mtr.mapping.render.vertex.Vertex;
import org.mtr.mod.resource.ResourceProvider;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Samples only the texture regions used by the source geometry, without reading GPU textures. */
public final class LodTextureSampler {
	private final ResourceProvider provider;
	private final Map<String, BufferedImage> images = new HashMap<>();
	private final Identifier defaultTexture;
	private Integer cachedDefaultColor;
	private final Map<OptimizedModel.ObjModel, List<LodModel.Part>> objCache = new IdentityHashMap<>();

	public LodTextureSampler(ResourceProvider provider, Identifier defaultTexture) {
		this.provider = provider;
		this.defaultTexture = defaultTexture;
	}

	public int[] cuboidColors(int u, int v, int x, int y, int z, int textureWidth, int textureHeight) {
		final BufferedImage image = image(defaultTexture);
		if (image == null) {
			return new int[]{-1, -1, -1, -1, -1, -1};
		}
		// Standard Minecraft box UV layout, in X-/X+/Y-/Y+/Z-/Z+ face order.
		return new int[]{
				region(image, u, v + z, z, y, textureWidth, textureHeight),
				region(image, u + z + x, v + z, z, y, textureWidth, textureHeight),
				region(image, u + z + x, v, x, z, textureWidth, textureHeight),
				region(image, u + z, v, x, z, textureWidth, textureHeight),
				region(image, u + z, v + z, x, y, textureWidth, textureHeight),
				region(image, u + 2 * z + x, v + z, x, y, textureWidth, textureHeight)
		};
	}

	public List<LodModel.Part> objParts(OptimizedModel.ObjModel model) {
		return objCache.computeIfAbsent(model, this::sampleObjParts);
	}

	private List<LodModel.Part> sampleObjParts(OptimizedModel.ObjModel model) {
		final List<LodModel.Part> parts = new ArrayList<>();
		try {
			// The mapping library exposes OBJ bounds but keeps its already parsed meshes private.
			final Field field = OptimizedModel.ObjModel.class.getDeclaredField("rawMeshes");
			field.setAccessible(true);
			for (final Object value : (List<?>) field.get(model)) {
				if (!(value instanceof RawMesh mesh) || mesh.vertices.isEmpty()) {
					continue;
				}
				BufferedImage texture = image(mesh.materialProperties.getTexture());
				if (texture == null) {
					texture = image(defaultTexture);
				}
				// Cluster adjacent faces instead of covering a whole car with a single OBJ bounding box.
				final Map<FaceCell, MeshPatch> patches = new HashMap<>();
				final double step = Math.max(1, Math.max(model.getMaxX() - model.getMinX(), Math.max(model.getMaxY() - model.getMinY(), model.getMaxZ() - model.getMinZ())) / 16);
				for (final Face face : mesh.faces) {
					if (face.vertices.length < 3) {
						continue;
					}
					final MeshPatch facePatch = new MeshPatch();
					double u = 0, v = 0;
					for (final int index : face.vertices) {
						final Vertex vertex = mesh.vertices.get(index);
						facePatch.addVertex(vertex);
						u += vertex.u;
						v += vertex.v;
					}
					// A thin panel is kept distinct from the body and roof even when they share a material.
					final double width = facePatch.maxX - facePatch.minX, height = facePatch.maxY - facePatch.minY, length = facePatch.maxZ - facePatch.minZ;
					final int axis = width <= height && width <= length ? 0 : height <= length ? 1 : 2;
					final FaceCell cell = new FaceCell((int) Math.floor((facePatch.minX + facePatch.maxX) / (2 * step)),
							(int) Math.floor((facePatch.minY + facePatch.maxY) / (2 * step)), (int) Math.floor((facePatch.minZ + facePatch.maxZ) / (2 * step)), axis);
					final MeshPatch patch = patches.computeIfAbsent(cell, ignored -> new MeshPatch());
					patch.include(facePatch);
					if (texture != null) {
						final double centerU = u / face.vertices.length, centerV = v / face.vertices.length;
						patch.average.add(pixel(texture, centerU, centerV));
						for (final int index : face.vertices) {
							final Vertex vertex = mesh.vertices.get(index);
							patch.average.add(pixel(texture, (centerU + vertex.u) / 2, (centerV + vertex.v) / 2));
						}
					}
				}
				for (final MeshPatch patch : patches.values()) {
					final int color = patch.average.color();
					parts.add(new LodModel.Part(new Box(patch.minX, patch.minY, patch.minZ, patch.maxX, patch.maxY, patch.maxZ), color < 0 ? defaultColor() : color));
				}
			}
		} catch (ReflectiveOperationException | RuntimeException ignored) {
			// Keep a texture-derived fallback for mapping versions with a different OBJ layout.
			parts.clear();
		}
		if (parts.isEmpty()) {
			parts.add(new LodModel.Part(new Box(-model.getMinX(), -model.getMinY(), -model.getMinZ(), -model.getMaxX(), -model.getMaxY(), -model.getMaxZ()), defaultColor()));
		}
		return parts;
	}

	private int defaultColor() {
		if (cachedDefaultColor == null) {
			final BufferedImage image = image(defaultTexture);
			cachedDefaultColor = image == null ? -1 : region(image, 0, 0, image.getWidth(), image.getHeight(), image.getWidth(), image.getHeight());
		}
		return cachedDefaultColor;
	}

	private BufferedImage image(Identifier id) {
		if (id == null) return null;
		final String key = id.data.toString();
		if (!images.containsKey(key)) {
			BufferedImage image = null;
			try {
				image = ImageIO.read(new ByteArrayInputStream(provider.getBytes(id)));
			} catch (Exception ignored) {
			}
			images.put(key, image);
		}
		return images.get(key);
	}

	private static int region(BufferedImage image, int u, int v, int width, int height, int textureWidth, int textureHeight) {
		final ColorAverage average = new ColorAverage();
		if (width <= 0 || height <= 0 || textureWidth <= 0 || textureHeight <= 0) return -1;
		final int samplesX = Math.min(16, width), samplesY = Math.min(16, height);
		for (int x = 0; x < samplesX; x++) {
			for (int y = 0; y < samplesY; y++) {
				average.add(pixel(image, (u + (x + 0.5) * width / samplesX) / textureWidth, (v + (y + 0.5) * height / samplesY) / textureHeight));
			}
		}
		return average.color();
	}

	private static int pixel(BufferedImage image, double u, double v) {
		return image.getRGB(Math.min(image.getWidth() - 1, Math.max(0, (int) (u * image.getWidth()))), Math.min(image.getHeight() - 1, Math.max(0, (int) (v * image.getHeight()))));
	}

	private record FaceCell(int x, int y, int z, int axis) {
	}

	private static final class MeshPatch {
		double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
		double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
		final ColorAverage average = new ColorAverage();

		void addVertex(Vertex vertex) {
			final double x = -vertex.position.getX(), y = -vertex.position.getY(), z = -vertex.position.getZ();
			minX = Math.min(minX, x);
			minY = Math.min(minY, y);
			minZ = Math.min(minZ, z);
			maxX = Math.max(maxX, x);
			maxY = Math.max(maxY, y);
			maxZ = Math.max(maxZ, z);
		}

		void include(MeshPatch patch) {
			minX = Math.min(minX, patch.minX);
			minY = Math.min(minY, patch.minY);
			minZ = Math.min(minZ, patch.minZ);
			maxX = Math.max(maxX, patch.maxX);
			maxY = Math.max(maxY, patch.maxY);
			maxZ = Math.max(maxZ, patch.maxZ);
		}
	}

	private static final class ColorAverage {
		private long red, green, blue, count;
		void add(int argb) {
			if ((argb >>> 24) < 64) return;
			red += argb >> 16 & 255; green += argb >> 8 & 255; blue += argb & 255; count++;
		}
		int color() {
			return count == 0 ? -1 : (int) (red / count) << 16 | (int) (green / count) << 8 | (int) (blue / count);
		}
	}
}
