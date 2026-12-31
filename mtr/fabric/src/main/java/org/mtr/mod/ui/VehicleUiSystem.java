package org.mtr.mod.ui;

import org.mtr.libraries.com.google.gson.JsonElement;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mod.Init;
import org.mtr.mod.data.VehicleExtension;
import org.mtr.mod.render.PositionAndRotation;
import org.mtr.mod.render.StoredMatrixTransformations;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

/** Vehicle-specific resource bindings and render adapter for the shared UI runtime. */
public final class VehicleUiSystem {
	private static volatile Map<String, List<VehicleUiDisplay>> active = Collections.emptyMap();

	public static final class Reload {
		private final UiRuntime.Reload runtime;
		private final List<JsonElement> configs = new ArrayList<>();

		public Reload(UiRuntime.Reload runtime) {
			this.runtime = runtime;
			runtime.publish(() -> active = Collections.emptyMap());
		}

		public Reload() {
			this(new UiRuntime.Reload());
		}

		Reload(Supplier<Path> cache, Function<String, String> read) {
			this(new UiRuntime.Reload(cache, read));
		}

		public void collect(JsonObject manifest) {
			runtime.checkCollecting();
			final JsonElement entries = manifest.get("vehicleUis");
			if (entries == null || !entries.isJsonArray() || entries.getAsJsonArray().size() == 0) return;
			if (configs.isEmpty()) runtime.prepare(this::prepare);
			entries.getAsJsonArray().forEach(config -> configs.add(config.deepCopy()));
		}

		public CompletableFuture<Void> finish() {
			return runtime.finish();
		}

		private void prepare(UiRuntime.Resources resources) {
			final Map<String, List<VehicleUiDisplay>> next = new HashMap<>();
			for (JsonElement element : configs) {
				if (!runtime.isCurrent()) return;
				try {
					final JsonObject config = element.getAsJsonObject();
					final String vehicle = config.get("vehicleId").getAsString();
					final UiRuntime.PreparedPage prepared = resources.load(config.get("ui").getAsString());
					prepared.page.validateHostInputs(UiTypes::defaultInputType);
					final VehicleUiDisplay display = new VehicleUiDisplay(prepared, config);
					next.computeIfAbsent(vehicle, key -> new ArrayList<>()).add(display);
				} catch (Exception e) {
					Init.LOGGER.warn("Skipping invalid vehicle UI: {}", e.getMessage(), e);
				}
			}
			runtime.publish(() -> active = next);
		}
	}

	static List<VehicleUiDisplay> displays(String id) {
		return active.getOrDefault(id, Collections.emptyList());
	}

	public static boolean hasDisplay(String id) {
		return active.containsKey(id);
	}

	public static void renderCarIfPresent(String id, VehicleExtension vehicle, StoredMatrixTransformations transform, int index, PositionAndRotation position, Vector3d camera, boolean left, boolean right) {
		for (VehicleUiDisplay display : displays(id)) {
			display.render(vehicle, transform, index, position, camera, left, right);
		}
	}

	/** Counters retained for existing LCD benchmark callers. */
	public static Map<String, Long> statistics() {
		return UiRuntime.statistics();
	}

	private VehicleUiSystem() {}
}
