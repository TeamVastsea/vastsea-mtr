package org.mtr.mod.ui;

import org.mtr.mapping.holder.Identifier;
import org.mtr.mod.Init;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** A page and canvas shared by keyed display instances, independent of world geometry. */
final class UiSurface<S> {
	final UiPage page;
	final int width, height;
	final double interval;
	private final Executor worker;
	private final long generation;
	private final boolean continuous, nativeText;
	private final Supplier<S> stateFactory;
	private final Runnable clearHostCache;
	private final Map<Object, Screen> screens = new HashMap<>();

	UiSurface(UiPage page, int width, int height, int maxFps, Executor worker, long generation,
			  boolean continuous, Supplier<S> stateFactory, Runnable clearHostCache) {
		this(page, width, height, maxFps, worker, generation, continuous, stateFactory, clearHostCache, false);
	}

	UiSurface(UiPage page, int width, int height, int maxFps, Executor worker, long generation,
			  boolean continuous, Supplier<S> stateFactory, Runnable clearHostCache, boolean nativeText) {
		if (width < 1 || height < 1 || width > 4096 || height > 4096 || width * height > 4194304) {
			throw new IllegalArgumentException("Invalid UI texture size");
		}
		this.page = page;
		this.width = width;
		this.height = height;
		interval = 1000D / Math.max(1, Math.min(maxFps, 60));
		this.worker = worker;
		this.generation = generation;
		this.continuous = continuous || page.dependencies.stream().anyMatch(path -> path.equals("clock") || path.equals("clock.millis"));
		this.nativeText = nativeText;
		this.stateFactory = stateFactory;
		this.clearHostCache = clearHostCache;
	}

	boolean hasInstance(Object key) {
		return screens.containsKey(key);
	}

	/**
	 * Called for each visible placement. Equal keys identify one logical canvas and share its texture.
	 * The snapshot provider fills a fresh map on the client thread only when sampling is due. Its values must
	 * remain stable while the worker evaluates them.
	 */
	Identifier sample(Object key, double projectedSize, long now, BiConsumer<S, Map<String, Object>> snapshotProvider) {
		if (!UiRuntime.isCurrent(generation)) return null;
		Screen screen = screens.get(key);
		if (screen == null) {
			if (!UiRuntime.reserveScreen(this)) return null;
			try {
				screen = new Screen();
				screens.put(key, screen);
			} catch (RuntimeException | Error e) {
				UiRuntime.releaseScreen();
				throw e;
			}
		}
		if (screen.texture != null && !screen.texture.valid) {
			UiTexturePool.release(screen.texture);
			screen.texture = null;
			screen.lastCommands = null;
			screen.lastInputs = null;
			screen.nextUpdate = screen.nextSample = 0;
		}
		screen.lastSeen = now;
		if (screen.pending == null && due(now, screen.nextUpdate) && due(now, screen.nextSample) && (screen.lastInputs == null || !page.dependencies.isEmpty())) {
			final double period = Math.max(interval, projectedSize < 12 ? 200 : projectedSize < 30 ? 100 : 0);
			screen.nextSample = advance(screen.nextSample, now, period);
			final Map<String, Object> snapshot = new HashMap<>();
			snapshotProvider.accept(screen.state, snapshot);
			if (page.inputs.contains("clock")) snapshot.put("clock", UiInputs.clock(now));
			final List<Object> dependencies = UiDependencies.values(page.dependencies, snapshot);
			if (!dependencies.equals(screen.lastInputs)) {
				screen.request(snapshot, dependencies, period);
			} else if (screen.requested != null) {
				screen.cancelRequest();
			}
		}
		return screen.texture == null ? null : screen.texture.id;
	}

	/** Hit regions are always evaluated from the frame currently displayed by this surface. */
	String hit(Object key, double x, double y) {
		final Screen screen = screens.get(key);
		return screen == null || screen.texture == null || screen.lastCommands == null || !UiRuntime.isCurrent(generation) ?
				null : UiHitTest.action(screen.lastCommands, x, y, width, height);
	}

	List<List<Object>> displayedCommands(Object key) {
		final Screen screen = screens.get(key);
		return screen == null || screen.texture == null || screen.lastCommands == null || !UiRuntime.isCurrent(generation) ?
				Collections.emptyList() : screen.lastCommands;
	}

	private List<List<Object>> rasterCommands(List<List<Object>> commands) {
		if (commands == null || !nativeText) return commands;
		final List<List<Object>> result = new ArrayList<>(commands.size());
		for (List<Object> command : commands) if (!UiNativeText.isNative(command)) result.add(command);
		return result;
	}

	void remove(Object key) {
		final Screen screen = screens.remove(key);
		if (screen != null) screen.close();
	}

	private static boolean due(long now, double deadline) {
		return now >= (long) deadline;
	}

	// Keep the fractional cadence through millisecond timer rounding. After a delayed
	// frame, restart from the current time rather than issuing a catch-up burst.
	private static double advance(double deadline, long now, double period) {
		return (deadline > 0 && Math.abs(now - deadline) <= 1 ? deadline : now) + period;
	}

	boolean expire(long now) {
		screens.values().removeIf(screen -> {
			if (now - screen.lastSeen < 1000) return false;
			screen.close();
			return true;
		});
		if (screens.isEmpty()) {
			clearHostCache.run();
			return true;
		}
		return false;
	}

	void clear() {
		screens.values().forEach(Screen::close);
		screens.clear();
		clearHostCache.run();
	}

	private static final class Frame {
		final UiTexturePool.Key key;
		final UiTexturePool.Raster raster;
		final List<List<Object>> commands;

		Frame(UiTexturePool.Key key, UiTexturePool.Raster raster, List<List<Object>> commands) {
			this.key = key;
			this.raster = raster;
			this.commands = commands;
		}
	}

	final class Screen {
		final UiPage.Instance instance = page.new Instance();
		final S state = stateFactory.get();
		long lastSeen, lastChangedAt = -1;
		double nextUpdate, nextSample;
		List<Object> lastInputs;
		CompletableFuture<Frame> pending;
		UiTexturePool.Texture texture;
		List<List<Object>> lastCommands;
		Map<String, Object> requested;
		List<Object> requestedDependencies;
		double requestedInterval;
		boolean closed;

		void request(Map<String, Object> snapshot, List<Object> dependencies, double interval) {
			if (requested == null) UiRuntime.enqueue(this);
			requested = snapshot;
			requestedDependencies = dependencies;
			requestedInterval = interval;
		}

		void cancelRequest() {
			requested = null;
			requestedDependencies = null;
			UiRuntime.cancelRequest(this);
		}

		void submit(long now) {
			final Map<String, Object> snapshot = requested;
			final List<List<Object>> previous = texture == null || !texture.valid ? null : lastCommands;
			lastInputs = requestedDependencies;
			requested = null;
			requestedDependencies = null;
			nextUpdate = advance(nextUpdate, now, requestedInterval);
			pending = CompletableFuture.supplyAsync(() -> paint(snapshot, previous), worker);
		}

		boolean releaseUnavailablePendingFrame() {
			pending = null;
			lastInputs = null;
			return true;
		}

		Frame paint(Map<String, Object> snapshot, List<List<Object>> previous) {
			try {
				final List<List<Object>> commands = instance.evaluate(snapshot, width, height);
				if (commands.equals(previous)) return null;
				final UiTexturePool.Key key = new UiTexturePool.Key(generation, width, height, rasterCommands(commands));
				return new Frame(key, UiTexturePool.paint(key, previous == null ? null : new UiTexturePool.Key(generation, width, height, rasterCommands(previous))), commands);
			} catch (Exception e) {
				throw new IllegalArgumentException(page.entry, e);
			}
		}

		boolean commit(long now) {
			if (pending == null || !pending.isDone()) return false;
			if (closed) {
				pending = null;
				return true;
			}
			try {
				final Frame frame = pending.join();
				if (frame != null) {
					final boolean rapidAnimation = continuous && lastChangedAt >= 0 && now - lastChangedAt < 125;
					final UiTexturePool.Texture replacement = UiTexturePool.acquire(frame.key, frame.raster, rapidAnimation, texture);
					if (replacement == null) {
						if (UiTexturePool.isCapacityBlocked(frame.key) && texture != null) {
							UiTexturePool.release(texture);
							texture = null;
						}
						// A rejected upload must release its in-flight slot. Clearing the
						// dependency snapshot makes the next visible sample request it again.
						return releaseUnavailablePendingFrame();
					}
					UiTexturePool.release(texture);
					texture = replacement;
					lastCommands = frame.commands;
					lastChangedAt = now;
				}
			} catch (RuntimeException e) {
				Init.LOGGER.warn("UI update failed: " + page.entry, e);
				lastInputs = null;
				if (texture != null && !texture.valid) {
					UiTexturePool.release(texture);
					texture = null;
					lastCommands = null;
				}
			}
			pending = null;
			return true;
		}

		void close() {
			closed = true;
			UiRuntime.releaseScreen();
			cancelRequest();
			if (pending != null && pending.isDone()) pending = null;
			UiTexturePool.release(texture);
			texture = null;
		}
	}
}
