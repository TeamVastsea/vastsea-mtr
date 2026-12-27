package org.mtr.mod.render;

import org.mtr.mapping.holder.Box;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Compact local-space bounds generated from the parts of a loaded model. */
public final class LodModel {

	public static final int LEVEL_COUNT = 3;
	private final List<List<Box>> levels;

	public LodModel(List<Box> parts) {
		final List<Box> validParts = new ArrayList<>();
		for (final Box part : parts) {
			if (Double.isFinite(part.getMinXMapped() + part.getMinYMapped() + part.getMinZMapped() +
					part.getMaxXMapped() + part.getMaxYMapped() + part.getMaxZMapped())) {
				validParts.add(part);
			}
		}
		levels = new ArrayList<>(LEVEL_COUNT);
		for (final int budget : new int[]{32, 12, 4}) {
			final List<Box> boxes = new ArrayList<>();
			if (!validParts.isEmpty()) {
				simplify(validParts, budget, boxes);
			}
			levels.add(boxes);
		}
	}

	public List<Box> getBoxes(int level) {
		return levels.get(level);
	}

	private static void simplify(List<Box> parts, int budget, List<Box> output) {
		if (parts.size() <= budget) {
			output.addAll(parts);
			return;
		}
		if (budget == 1) {
			output.add(union(parts));
			return;
		}

		final Box bounds = union(parts);
		final double width = bounds.getMaxXMapped() - bounds.getMinXMapped();
		final double height = bounds.getMaxYMapped() - bounds.getMinYMapped();
		final double length = bounds.getMaxZMapped() - bounds.getMinZMapped();
		// Split nearby parts together to preserve end shapes, roof detail and exterior protrusions.
		parts.sort(Comparator.comparingDouble(part -> length >= width && length >= height ?
				part.getMinZMapped() + part.getMaxZMapped() : width >= height ?
				part.getMinXMapped() + part.getMaxXMapped() : part.getMinYMapped() + part.getMaxYMapped()));
		final int split = parts.size() / 2;
		simplify(parts.subList(0, split), budget / 2, output);
		simplify(parts.subList(split, parts.size()), budget - budget / 2, output);
	}

	private static Box union(List<Box> parts) {
		double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
		double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
		for (final Box part : parts) {
			minX = Math.min(minX, part.getMinXMapped());
			minY = Math.min(minY, part.getMinYMapped());
			minZ = Math.min(minZ, part.getMinZMapped());
			maxX = Math.max(maxX, part.getMaxXMapped());
			maxY = Math.max(maxY, part.getMaxYMapped());
			maxZ = Math.max(maxZ, part.getMaxZMapped());
		}
		return new Box(minX, minY, minZ, maxX, maxY, maxZ);
	}
}
