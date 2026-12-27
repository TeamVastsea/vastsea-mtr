package org.mtr.mod.render;

import org.mtr.mapping.holder.Box;
import org.mtr.mod.resource.RailResource;
import org.mtr.mod.resource.VehicleResource;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** In-memory source bounds and simplified models, owned by the MTR far renderer. */
public final class LodModelCache {

	private static final Map<DynamicVehicleModel, List<Box>> PARTS = new WeakHashMap<>();
	private static final Map<RailResource, LodModel> RAILS = new WeakHashMap<>();
	private static final Map<VehicleResource, Map<Long, LodModel>> VEHICLES = new WeakHashMap<>();

	static void storeParts(DynamicVehicleModel model, @Nullable List<Box> boxes) {
		if (boxes != null) {
			PARTS.put(model, boxes);
		}
	}

	public static boolean hasParts(DynamicVehicleModel model) {
		return PARTS.containsKey(model);
	}

	public static void collectParts(DynamicVehicleModel model, List<Box> output) {
		final List<Box> boxes = PARTS.get(model);
		if (boxes != null) {
			output.addAll(boxes);
		}
	}

	@Nullable
	public static LodModel getRail(RailResource rail) {
		return RAILS.get(rail);
	}

	public static void putRail(RailResource rail, LodModel model) {
		RAILS.put(rail, model);
	}

	@Nullable
	public static LodModel getVehicle(VehicleResource resource, long variant) {
		final Map<Long, LodModel> variants = VEHICLES.get(resource);
		return variants == null ? null : variants.get(variant);
	}

	public static void putVehicle(VehicleResource resource, long variant, LodModel model) {
		VEHICLES.computeIfAbsent(resource, key -> new HashMap<>()).put(variant, model);
	}

	static void clear() {
		PARTS.clear();
		RAILS.clear();
		VEHICLES.clear();
	}

	static long getEstimatedMemoryBytes() {
		long bytes = 0;
		for (final List<Box> parts : PARTS.values()) {
			bytes += estimateBoxes(parts.size());
		}
		for (final LodModel model : RAILS.values()) {
			bytes += estimateModel(model);
		}
		for (final Map<Long, LodModel> variants : VEHICLES.values()) {
			for (final LodModel model : variants.values()) {
				bytes += estimateModel(model);
			}
		}
		return bytes;
	}

	private static long estimateModel(LodModel model) {
		long bytes = 32;
		for (int level = 0; level < LodModel.LEVEL_COUNT; level++) {
			bytes += estimateBoxes(model.getBoxes(level).size());
		}
		return bytes;
	}

	private static long estimateBoxes(int size) {
		// Approximate the list, mapping wrapper and the six doubles in each AABB.
		return 48 + 88L * size;
	}

	private LodModelCache() {
	}
}
