package org.mtr.mod.ui;

import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.mapper.ResourceManagerHelper;
import org.mtr.mod.Init;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Client-wide UI lifecycle, resource preparation and shared frame budgets. */
public final class UiRuntime {
	private static final int MAX_PENDING = 8;
	private static final int MAX_SCREENS = 512;
	private static final Set<UiSurface<?>> visible = new HashSet<>();
	private static final Deque<UiSurface<?>.Screen> requests = new ArrayDeque<>();
	private static final Deque<UiSurface<?>.Screen> inFlight = new ArrayDeque<>();
	private static int screenCount;
	private static volatile long generation;
	private static long renderedGeneration;
	private static volatile boolean initialized;

	// Class initialization is deferred until a resource pack declares a display.
	private static final class Worker {
		static final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
			final Thread thread = new Thread(task, "MTR UI");
			thread.setDaemon(true);
			return thread;
		});
		static UiCompiler compiler;
	}

	/** One resource reload shared by all UI hosts. */
	public static final class Reload {
		private final long revision;
		private final Supplier<Path> cache;
		private final Function<String, String> read;
		private final Supplier<UiAssets> assetLoader;
		private final List<Consumer<Resources>> preparations = new ArrayList<>();
		private CompletableFuture<Void> completion;

		public Reload() {
			// Reuse the existing on-disk cache across the runtime migration.
			this(() -> MinecraftClient.getInstance().getRunDirectoryMapped().toPath().resolve("cache/mtr/vehicle-ui"),
					name -> ResourceManagerHelper.readResource(new Identifier(name)));
		}

		Reload(Supplier<Path> cache, Function<String, String> read) {
			this(cache, read, UiAssets::new);
		}

		Reload(Supplier<Path> cache, Function<String, String> read, Supplier<UiAssets> assetLoader) {
			this.cache = cache;
			this.read = read;
			this.assetLoader = assetLoader;
			synchronized (UiRuntime.class) {
				revision = ++generation;
			}
		}

		void checkCollecting() {
			if (completion != null) throw new IllegalStateException("UI reload already finished");
		}

		void prepare(Consumer<Resources> preparation) {
			checkCollecting();
			if (preparations.isEmpty()) {
				initialized = true;
				final Path directory = cache.get();
				Worker.executor.execute(() -> {
					try {
						if (Worker.compiler == null) Worker.compiler = new UiCompiler(directory);
					} catch (Exception | LinkageError e) {
						Init.LOGGER.error("Could not initialize UI runtime", e);
					}
				});
			}
			preparations.add(preparation);
		}

		boolean isCurrent() {
			return UiRuntime.isCurrent(revision);
		}

		void publish(Runnable update) {
			synchronized (UiRuntime.class) {
				if (isCurrent()) update.run();
			}
		}

		public CompletableFuture<Void> finish() {
			if (completion == null) {
				completion = preparations.isEmpty() ? CompletableFuture.completedFuture(null) :
						CompletableFuture.runAsync(this::load, Worker.executor);
			}
			return completion;
		}

		private void load() {
			if (!isCurrent() || Worker.compiler == null) return;
			try {
				final Resources resources = new Resources(revision, read, assetLoader.get());
				for (Consumer<Resources> preparation : preparations) {
					if (!isCurrent()) return;
					try {
						preparation.accept(resources);
					} catch (Exception | LinkageError e) {
						Init.LOGGER.error("UI resource preparation failed", e);
					}
				}
			} finally {
				Worker.compiler.flush();
			}
		}
	}

	/** Shared page and asset cache for one reload, accessed on the UI worker. */
	static final class Resources {
		private final long generation;
		final Executor worker = Worker.executor;
		private final Function<String, String> read;
		private final Map<String, String> sources = new HashMap<>();
		private final UiAssets assets;
		private final Map<String, PreparedPage> pages = new HashMap<>();

		Resources(long generation, Function<String, String> read, UiAssets assets) {
			this.generation = generation;
			this.read = read;
			this.assets = assets;
		}

		PreparedPage load(String id) throws Exception {
			if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+\\.(mtrui|ir\\.json)") || id.contains("..")) {
				throw new IllegalArgumentException("Invalid UI resource " + id);
			}
			PreparedPage prepared = pages.get(id);
			if (prepared == null) {
				final UiPage page = Worker.compiler.load(id, resource -> sources.computeIfAbsent(resource, read));
				page.loadAssets(assets);
				prepared = new PreparedPage(page, worker, generation);
				pages.put(id, prepared);
			}
			return prepared;
		}
	}

	/** A loaded page can be mounted at any supported canvas size, even after the reload completes. */
	static final class PreparedPage {
		final UiPage page;
		private final Executor worker;
		private final long generation;

		PreparedPage(UiPage page, Executor worker, long generation) {
			this.page = page;
			this.worker = worker;
			this.generation = generation;
		}

		<S> UiSurface<S> createSurface(int width, int height, int maxFps, boolean continuous,
									  Supplier<S> stateFactory, Runnable clearHostCache) {
			return new UiSurface<>(page, width, height, maxFps, worker, generation, continuous, stateFactory, clearHostCache);
		}

		UiSurface<Void> createScreenSurface(int width, int height) {
			return new UiSurface<>(page, width, height, 60, worker, generation, false, () -> null, () -> {}, true);
		}
	}

	static boolean isCurrent(long revision) {
		return revision == generation;
	}

	static boolean reserveScreen(UiSurface<?> surface) {
		if (screenCount >= MAX_SCREENS) return false;
		screenCount++;
		visible.add(surface);
		return true;
	}

	static void releaseScreen() {
		screenCount--;
	}

	static void enqueue(UiSurface<?>.Screen screen) {
		requests.addLast(screen);
	}

	static void cancelRequest(UiSurface<?>.Screen screen) {
		requests.remove(screen);
	}

	/** Called on the render thread before scheduling the frame's UI draws. */
	public static void tick(long now) {
		final long revision = generation;
		if (renderedGeneration != revision) {
			clearWorld();
			renderedGeneration = revision;
		}
		UiTexturePool.beginFrame(now);
		if (!visible.isEmpty()) visible.removeIf(surface -> surface.expire(now));
		for (int i = inFlight.size(); i > 0; i--) {
			final UiSurface<?>.Screen screen = inFlight.removeFirst();
			if (screen.pending == null) continue;
			if (screen.closed || now - screen.lastSeen > 250) {
				if (screen.pending.isDone()) {
					screen.pending = null;
					screen.lastInputs = null;
				} else inFlight.addLast(screen);
			} else if (!screen.commit(now)) inFlight.addLast(screen);
		}
	}

	/** Called once render hosts have had an opportunity to request UI updates. */
	public static void finishFrame(long now) {
		while (inFlight.size() < MAX_PENDING && !requests.isEmpty()) {
			final UiSurface<?>.Screen screen = requests.removeFirst();
			if (screen.requested == null) continue;
			if (now - screen.lastSeen <= 250) {
				screen.submit(now);
				inFlight.addLast(screen);
			} else {
				screen.requested = null;
				screen.requestedDependencies = null;
				screen.lastInputs = null;
			}
		}
	}

	public static void clearWorld() {
		if (!visible.isEmpty()) {
			visible.forEach(UiSurface::clear);
			visible.clear();
		}
		// The previous world cannot hold upload slots while the next world requests its first frames.
		requests.clear();
		inFlight.clear();
		if (initialized) Worker.executor.execute(UiTexturePool::clearRaster);
		UiTexturePool.clear();
	}

	/** Cumulative counters shared by all UI hosts. */
	public static Map<String, Long> statistics() {
		final long[] counters = UiTexturePool.statistics();
		final Map<String, Long> stats = new LinkedHashMap<>();
		final String[] names = {"expressionEvaluations", "rasterizations", "rasterCacheHits", "uploads", "uploadedBytes", "textureCacheHits", "textureBytes", "textureCount", "partialRasterizations", "rasterizedPixels", "partialUploads"};
		for (int i = 0; i < names.length; i++) stats.put(names[i], counters[i]);
		return Collections.unmodifiableMap(stats);
	}

	private UiRuntime() {}
}
