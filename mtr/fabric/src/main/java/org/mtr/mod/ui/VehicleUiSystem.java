package org.mtr.mod.ui;

import org.mtr.libraries.com.google.gson.JsonElement;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mod.render.PositionAndRotation;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.mapper.ResourceManagerHelper;
import org.mtr.mod.Init;
import org.mtr.mod.data.VehicleExtension;
import org.mtr.mod.render.StoredMatrixTransformations;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.function.Supplier;

public final class VehicleUiSystem {
	private static volatile Map<String, List<UiDisplay>> active = Collections.emptyMap();
	private static volatile long generation;
	private static volatile boolean initialized;
	private static final Set<UiDisplay> visible = new HashSet<>();
	private static long renderedGeneration;

	// Class initialization is deferred until a pack actually declares a display.
	private static final class Worker {
		static final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
			final Thread thread = new Thread(task, "MTR vehicle UI");
			thread.setDaemon(true);
			return thread;
		});
		static UiCompiler compiler;
	}

	public static final class Reload {
		private final long revision;
		private final List<JsonElement> configs = new ArrayList<>();
		private final Supplier<Path> cache;
		private final Function<String, String> read;
		private CompletableFuture<Void> completion;

		public Reload() {
			this(() -> MinecraftClient.getInstance().getRunDirectoryMapped().toPath().resolve("cache/mtr/vehicle-ui"),
					name -> ResourceManagerHelper.readResource(new Identifier(name)));
		}

		Reload(Supplier<Path> cache, Function<String, String> read) {
			this.cache = cache;
			this.read = read;
			synchronized (VehicleUiSystem.class) {
				revision = ++generation;
				active = Collections.emptyMap();
			}
		}

		public void collect(JsonObject manifest) {
			if (completion != null) throw new IllegalStateException("Vehicle UI reload already finished");
			final JsonElement entries = manifest.get("vehicleUis");
			if (entries == null || !entries.isJsonArray() || entries.getAsJsonArray().size() == 0) return;
			if (configs.isEmpty()) {
				initialized = true;
				final Path directory = cache.get();
				Worker.executor.execute(() -> {
					try {
						if (Worker.compiler == null) Worker.compiler = new UiCompiler(directory);
					} catch (Exception | LinkageError e) {
						Init.LOGGER.error("Could not initialize vehicle UI runtime", e);
					}
				});
			}
			entries.getAsJsonArray().forEach(config -> configs.add(config.deepCopy()));
		}

		public CompletableFuture<Void> finish() {
			if (completion == null) {
				completion = configs.isEmpty() ? CompletableFuture.completedFuture(null) :
						CompletableFuture.runAsync(() -> prepare(revision, new ArrayList<>(configs), read), Worker.executor);
			}
			return completion;
		}
	}

	private static void prepare(long revision, List<JsonElement> configs, Function<String, String> read) {
		if (revision != generation || Worker.compiler == null) return;
		try {
			final Map<String, String> sources = new HashMap<>();
			final UiAssets assets = new UiAssets();
			final Map<String, UiPage> pages = new HashMap<>();
			final Map<String, List<UiDisplay>> next = new HashMap<>();
			for (JsonElement element : configs) {
				if (revision != generation) return;
				try {
					final JsonObject config = element.getAsJsonObject();
					final String vehicle = config.get("vehicleId").getAsString();
					final String id = config.get("ui").getAsString();
					if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+\\.(mtrui|ir\\.json)") || id.contains("..")) {
						throw new IllegalArgumentException("Invalid vehicle UI resource " + id);
					}
					UiPage page = pages.get(id);
					if (page == null) {
						page = Worker.compiler.load(id, resource -> sources.computeIfAbsent(resource, read));
						page.loadAssets(assets);
						pages.put(id, page);
					}
					final UiComponent root = page.files.get(page.entry);
					for (String input : root.parameters) {
						final String host = root.types.inputType(input);
						if (host.isEmpty() || !root.types.accepts(root.variables.get(input), root.types.type(host), root.types)) {
							throw new IllegalArgumentException("Invalid vehicle UI input " + input);
						}
					}
					final UiDisplay display = new UiDisplay(page, config, Worker.executor, revision);
					next.computeIfAbsent(vehicle, key -> new ArrayList<>()).add(display);
				} catch (Exception e) {
					Init.LOGGER.warn("Skipping invalid vehicle UI: {}", e.getMessage(), e);
				}
			}
			synchronized (VehicleUiSystem.class) {
				if (revision == generation) active = next;
			}
		} catch (Exception | LinkageError e) {
			Init.LOGGER.error("Vehicle UI preparation failed", e);
		} finally {
			if (Worker.compiler != null) Worker.compiler.flush();
		}
	}

	static List<UiDisplay> displays(String id) {
		return active.getOrDefault(id, Collections.emptyList());
	}

	public static boolean hasDisplay(String id) {
		return active.containsKey(id);
	}

	public static void renderCarIfPresent(String id, VehicleExtension vehicle, StoredMatrixTransformations transform, int index, PositionAndRotation position, Vector3d camera, boolean left, boolean right) {
		for (UiDisplay display : displays(id)) {
			visible.add(display);
			display.render(vehicle, transform, index, position, camera, left, right);
		}
	}

	/** Counters for repeatable LCD benchmarks; cumulative since client start. */
	public static Map<String, Long> statistics() {
		final long[] counters = UiTexturePool.statistics();
		final Map<String, Long> stats = new LinkedHashMap<>();
		final String[] names = {"expressionEvaluations", "rasterizations", "rasterCacheHits", "uploads", "uploadedBytes", "textureCacheHits", "textureBytes", "textureCount", "partialRasterizations", "rasterizedPixels", "partialUploads"};
		for (int i = 0; i < names.length; i++) stats.put(names[i], counters[i]);
		return Collections.unmodifiableMap(stats);
	}

	public static void tick() {
		if (renderedGeneration != generation) {
			clearWorld();
			renderedGeneration = generation;
		}
		UiTexturePool.beginFrame();
		if (!visible.isEmpty()) visible.removeIf(UiDisplay::expire);
		UiDisplay.commitPending();
	}

	public static void finishFrame() {
		UiDisplay.dispatchRequests();
	}

	public static void clearWorld() {
		if (!visible.isEmpty()) {
			visible.forEach(UiDisplay::clear);
			visible.clear();
		}
		if (initialized) Worker.executor.execute(UiTexturePool::clearRaster);
		UiTexturePool.clear();
	}

	private VehicleUiSystem() {}
}
