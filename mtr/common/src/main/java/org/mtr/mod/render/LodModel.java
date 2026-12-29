package org.mtr.mod.render;

import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Compact local-space bounds and texture-derived face colors. */
public final class LodModel {

	public static final int LEVEL_COUNT = 3;
	private final List<List<Part>> levels = new ArrayList<>(LEVEL_COUNT);
	private final CompletableFuture<List<LodMesh.Batch>> mesh;

	public record Part(AABB bounds, int[] colors) {
		public Part(AABB bounds, int color) {
			this(bounds, new int[]{color, color, color, color, color, color});
		}

		public Part withBounds(AABB newBounds, boolean flipX, boolean flipZ) {
			return new Part(newBounds, new int[]{colors[flipX ? 1 : 0], colors[flipX ? 0 : 1], colors[2], colors[3], colors[flipZ ? 5 : 4], colors[flipZ ? 4 : 5]});
		}

		public int averageColor() {
			return average(List.of(this), -1);
		}
	}

	public LodModel(List<Part> parts, boolean vehicle) {
		this(parts, vehicle, List.of());
	}

	public LodModel(List<Part> parts, boolean vehicle, List<LodMesh.Source> sources) {
		mesh = LodMesh.generate(List.copyOf(sources));
		final List<Part> validParts = new ArrayList<>();
		for (final Part part : parts) {
			final AABB box = part.bounds;
			if (Double.isFinite(box.minX + box.minY + box.minZ + box.maxX + box.maxY + box.maxZ)) {
				validParts.add(part);
			}
		}
		for (final int budget : vehicle ? new int[]{256, 96, 24} : new int[]{32, 12, 4}) {
			final List<Part> boxes = new ArrayList<>();
			if (!validParts.isEmpty()) {
				simplify(new ArrayList<>(validParts), budget, boxes);
			}
			levels.add(boxes);
		}
	}

	public List<LodMesh.Batch> getMesh() {
		return mesh.isCompletedExceptionally() || mesh.isCancelled() ? List.of() : mesh.getNow(List.of());
	}

	public boolean isMeshPending() {
		return !mesh.isDone();
	}

	public void cancelMesh() { mesh.cancel(false); }

	public long estimatedMeshBytes() {
		return getMesh().stream().mapToLong(LodMesh.Batch::bytes).sum();
	}

	public List<Part> getParts(int level) {
		return levels.get(level);
	}

	private static void simplify(List<Part> parts, int budget, List<Part> output) {
		if (parts.size() <= budget) {
			output.addAll(parts);
			return;
		}
		final AABB bounds = union(parts);
		if (budget == 1) {
			final int[] colors = new int[6];
			for (int face = 0; face < colors.length; face++) {
				colors[face] = average(parts, face);
			}
			output.add(new Part(bounds, colors));
			return;
		}
		final double width = bounds.maxX - bounds.minX;
		final double height = bounds.maxY - bounds.minY;
		final double length = bounds.maxZ - bounds.minZ;
		// Split adjacent parts along the longest axis to keep the ends and roof silhouette.
		parts.sort(Comparator.comparingDouble(part -> length >= width && length >= height ?
				part.bounds.minZ + part.bounds.maxZ : width >= height ?
				part.bounds.minX + part.bounds.maxX : part.bounds.minY + part.bounds.maxY));
		final int split = parts.size() / 2;
		simplify(parts.subList(0, split), budget / 2, output);
		simplify(parts.subList(split, parts.size()), budget - budget / 2, output);
	}

	private static int average(List<Part> parts, int face) {
		double red = 0, green = 0, blue = 0, weight = 0;
		for (final Part part : parts) {
			final AABB box = part.bounds;
			final double x = Math.max(0.001, box.maxX - box.minX);
			final double y = Math.max(0.001, box.maxY - box.minY);
			final double z = Math.max(0.001, box.maxZ - box.minZ);
			for (int side = 0; side < 6; side++) {
				if (face >= 0 && face != side || part.colors[side] < 0) {
					continue;
				}
				final int color = part.colors[side];
				final double area = side < 2 ? y * z : side < 4 ? x * z : x * y;
				red += ((color >> 16) & 255) * area;
				green += ((color >> 8) & 255) * area;
				blue += (color & 255) * area;
				weight += area;
			}
		}
		return weight == 0 ? -1 : (int) Math.round(red / weight) << 16 | (int) Math.round(green / weight) << 8 | (int) Math.round(blue / weight);
	}

	private static AABB union(List<Part> parts) {
		double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
		double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
		for (final Part part : parts) {
			final AABB box = part.bounds;
			minX = Math.min(minX, box.minX);
			minY = Math.min(minY, box.minY);
			minZ = Math.min(minZ, box.minZ);
			maxX = Math.max(maxX, box.maxX);
			maxY = Math.max(maxY, box.maxY);
			maxZ = Math.max(maxZ, box.maxZ);
		}
		return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
	}
}
