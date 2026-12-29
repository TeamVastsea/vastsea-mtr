package org.mtr.mod.render;

import org.mtr.mod.resource.RailResource;
import org.mtr.mod.resource.VehicleResource;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** In-memory source bounds and simplified models, owned by the MTR far renderer. */
public final class LodModelCache {

	private static final Map<DynamicVehicleModel, List<LodModel.Part>> PARTS = new WeakHashMap<>();
	private static final Map<DynamicVehicleModel, List<LodMesh.Source>> MESHES = new WeakHashMap<>();
	private static final Map<RailResource, LodModel> RAILS = new WeakHashMap<>();
	private static final Map<VehicleResource, Map<Long, LodModel>> VEHICLES = new WeakHashMap<>();

	static void storeParts(DynamicVehicleModel model, @Nullable List<LodModel.Part> boxes) {
		if (boxes != null) {
			PARTS.put(model, boxes);
		}
	}

	static void storeMesh(DynamicVehicleModel model, List<LodMesh.Source> mesh) {
		MESHES.put(model, mesh);
	}

	public static void collectMesh(DynamicVehicleModel model, List<LodMesh.Source> output) {
		output.addAll(MESHES.getOrDefault(model, List.of()));
	}

	public static boolean hasParts(DynamicVehicleModel model) {
		return PARTS.containsKey(model);
	}

	public static void collectParts(DynamicVehicleModel model, List<LodModel.Part> output) {
		final List<LodModel.Part> boxes = PARTS.get(model);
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
		MESHES.clear();
		VEHICLES.values().forEach(variants -> variants.values().forEach(LodModel::cancelMesh));
		RAILS.clear();
		VEHICLES.clear();
	}

	static long getEstimatedMemoryBytes() {
		long bytes = 0;
		for (final List<LodModel.Part> parts : PARTS.values()) {
			bytes += estimateBoxes(parts.size());
		}
		for (final List<LodMesh.Source> sources : MESHES.values()) {
			for (final LodMesh.Source source : sources) bytes += source.bytes();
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
			bytes += estimateBoxes(model.getParts(level).size());
		}
		return bytes + model.estimatedMeshBytes();
	}

	private static long estimateBoxes(int size) {
		// Approximate the list, mapping wrapper and the six doubles in each AABB.
		return 48 + 136L * size;
	}

	private LodModelCache() {
	}
}
