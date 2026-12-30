package org.mtr.mod.ui;

import org.mtr.core.data.SimplifiedRoute;
import org.mtr.core.data.InterchangeColorsForStationName;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Station;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.libraries.com.google.gson.JsonArray;
import org.mtr.libraries.com.google.gson.JsonElement;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.mapping.holder.*;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mod.Init;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.VehicleExtension;
import org.mtr.mod.render.MainRenderer;
import org.mtr.mod.render.PositionAndRotation;
import org.mtr.mod.render.QueuedRenderLayer;
import org.mtr.mod.render.StoredMatrixTransformations;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

final class UiDisplay {
	final UiPage page;
	private final Executor worker;
	private final int width, height;
	final double interval;
	private final double cullDistance;
	private final long generation;
	private static final Deque<Screen> REQUESTS = new ArrayDeque<>();
	private static final Deque<Screen> IN_FLIGHT = new ArrayDeque<>();
	private static final int MAX_PENDING = 8;
	private static final int MAX_SCREENS = 512;
	private static int screenCount;
	private final List<float[]> quads = new ArrayList<>();
	private final Map<String, Screen> screens = new HashMap<>();
	private final Map<SimplifiedRoute, List<Object>> stationCache = new IdentityHashMap<>();
	private final boolean perCar;
	private final boolean routeInterchanges;
	private final boolean continuous;

	UiDisplay(UiPage page, JsonObject config, Executor worker, long generation) {
		this.generation = generation;
		this.page = page;
		this.worker = worker;
		perCar = page.dependencies.stream().anyMatch(path -> path.equals("vehicle") || path.equals("car") || path.startsWith("car.") ||
				path.equals("status") || path.equals("vehicle.status") || path.startsWith("vehicle.car") || path.contains("doorLeftOpen") || path.contains("doorRightOpen"));
		continuous = page.dependencies.stream().anyMatch(path -> path.equals("clock") || path.equals("clock.millis") || path.endsWith(".speed"));
		routeInterchanges = page.dependencies.stream().anyMatch(path -> path.equals("route") || path.startsWith("route.interchanges"));
		final JsonArray size = config.getAsJsonArray("texSize");
		width = size.get(0).getAsInt();
		height = size.get(1).getAsInt();
		if (width < 1 || height < 1 || width > 4096 || height > 4096 || width * height > 4194304) {
			throw new IllegalArgumentException("Invalid vehicle UI texture size");
		}
		final JsonObject refresh = config.getAsJsonObject("refresh");
		final int fps = refresh != null && refresh.has("maxFps") ? refresh.get("maxFps").getAsInt() : 30;
		interval = 1000D / Math.max(1, Math.min(fps, 60));
		cullDistance = refresh != null && refresh.has("cullDistance") ? refresh.get("cullDistance").getAsDouble() : Double.POSITIVE_INFINITY;
		if (!(cullDistance > 0)) throw new IllegalArgumentException("Invalid UI cull distance");
		final float modelYOffset = config.has("modelYOffset") ? config.get("modelYOffset").getAsFloat() : 0;
		if (!Float.isFinite(modelYOffset)) throw new IllegalArgumentException("Invalid UI model Y offset");
		for (JsonElement item : config.getAsJsonArray("slots")) {
			final JsonObject slot = item.getAsJsonObject();
			final JsonArray area = slot.getAsJsonArray("texArea");
			final JsonArray offsets = slot.getAsJsonArray("offsets");
			for (JsonElement position : slot.getAsJsonArray("pos")) {
				final JsonArray points = position.getAsJsonArray();
				for (int i = 0; i < (offsets == null || offsets.size() == 0 ? 1 : offsets.size()); i++) {
					final float[] quad = new float[16];
					for (int j = 0; j < 12; j++) {
						final float delta = offsets == null || offsets.size() == 0 ? 0 : offsets.get(i).getAsJsonArray().get(j % 3).getAsFloat();
						quad[j] = points.get(j / 3).getAsJsonArray().get(j % 3).getAsFloat() + delta + (j % 3 == 1 ? modelYOffset : 0);
					}
					quad[12] = area.get(0).getAsFloat() / width;
					quad[13] = area.get(1).getAsFloat() / height;
					quad[14] = quad[12] + area.get(2).getAsFloat() / width;
					quad[15] = quad[13] + area.get(3).getAsFloat() / height;
					for (float coordinate : quad) if (!Float.isFinite(coordinate)) throw new IllegalArgumentException("Invalid UI coordinate");
					if (quads.size() >= 256) throw new IllegalArgumentException("Too many UI slots");
					quads.add(quad);
				}
			}
		}
		if (quads.isEmpty()) throw new IllegalArgumentException("Missing UI slots");
	}

	void render(VehicleExtension vehicle, StoredMatrixTransformations transform, int index, PositionAndRotation position, Vector3d camera, boolean left, boolean right) {
		final String key = vehicle.getId() + "/" + (perCar ? index : 0);
		final boolean existing = screens.containsKey(key);
		final MinecraftClient client = MinecraftClient.getInstance();
		final Camera view = client.getGameRendererMapped().getCamera();
		final Window window = client.getWindow();
		final double focalLength = Math.max(1, window.getFramebufferHeight()) / (2 * Math.tan(Math.toRadians(35)));
		final double aspect = (double) window.getFramebufferWidth() / Math.max(1, window.getFramebufferHeight());
		double projectedSize = 0;
		final List<float[]> visibleQuads = new ArrayList<>();
		for (float[] quad : quads) {
			final double x = (quad[0] + quad[3] + quad[6] + quad[9]) / 4D;
			final double y = (quad[1] + quad[4] + quad[7] + quad[10]) / 4D;
			final double z = (quad[2] + quad[5] + quad[8] + quad[11]) / 4D;
			final Vector3d center = new Vector3d(x, -y, -z)
					.rotateX((float) (position.pitch + Math.PI)).rotateY((float) (position.yaw + Math.PI))
					.add(position.position.x, position.position.y, position.position.z);
			final double dx = center.getXMapped() - camera.getXMapped(), dy = center.getYMapped() - camera.getYMapped(), dz = center.getZMapped() - camera.getZMapped();
			final double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
			final double edge = Math.max(edge(quad, 0, 3), edge(quad, 3, 6));
			final double projected = edge * focalLength / Math.max(.1, distance);
			final Vector3d relative = center.subtract(camera).rotateY((float) Math.toRadians(view.getYaw())).rotateX((float) Math.toRadians(view.getPitch()));
			final double radius = edge(quad, 0, 6) + .5;
			final double depth = relative.getZMapped();
			// Conservative 110-degree vertical frustum, including the bounds of the slot.
			final double bound = Math.max(0, depth + radius) * Math.tan(Math.toRadians(55));
			final boolean inView = depth + radius >= 0 && Math.abs(relative.getYMapped()) <= bound + radius &&
					Math.abs(relative.getXMapped()) <= bound * aspect + radius;
			if (inView && distance <= cullDistance && projected >= (existing ? 1 : 2)) {
				visibleQuads.add(quad);
				projectedSize = Math.max(projectedSize, projected);
			}
		}
		if (visibleQuads.isEmpty()) return;

		Screen screen = screens.get(key);
		if (screen == null) {
			if (screenCount >= MAX_SCREENS) return;
			screen = new Screen();
			screens.put(key, screen);
			screenCount++;
		}
		final long now = MainRenderer.getTimerMillis();
		screen.lastSeen = now;
		if (screen.pending == null && due(now, screen.nextUpdate) && due(now, screen.nextSample) && (screen.lastInputs == null || !page.dependencies.isEmpty())) {
			final double period = Math.max(interval, projectedSize < 12 ? 200 : projectedSize < 30 ? 100 : 0);
			screen.nextSample = advance(screen.nextSample, now, period);
			final Map<String, Object> snapshot = snapshot(vehicle, index, now, left, right, screen);
			final List<Object> dependencies = UiDependencies.values(page.dependencies, snapshot);
			if (!dependencies.equals(screen.lastInputs)) {
				screen.request(snapshot, dependencies, period);
			} else if (screen.requested != null) {
				screen.requested = null;
				REQUESTS.remove(screen);
			}
		}
		if (screen.texture == null) return;
		MainRenderer.scheduleRender(screen.texture.id, false, QueuedRenderLayer.INTERIOR, (graphics, offset) -> {
			transform.transform(graphics, offset);
			for (float[] q : visibleQuads) {
				// Pack/JCM order is top-left, bottom-left, bottom-right, top-right in
				// +Y-up coordinates. IDrawing expects bottom-left first in model space.
				IDrawing.drawTexture(graphics, q[3], -q[4], -q[5], q[6], -q[7], -q[8], q[9], -q[10], -q[11], q[0], -q[1], -q[2],
						q[12], q[13], q[14], q[15], Direction.DOWN, 0xFFFFFFFF, GraphicsHolder.getDefaultLight());
			}
			graphics.pop();
		});
	}

	private static boolean due(long now, double deadline) {
		return now >= (long) deadline;
	}

	// Keep the fractional cadence through millisecond timer rounding. After a delayed
	// frame, restart from the current time rather than issuing a catch-up burst.
	private static double advance(double deadline, long now, double period) {
		return (deadline > 0 && Math.abs(now - deadline) <= 1 ? deadline : now) + period;
	}

	private static double edge(float[] quad, int a, int b) {
		final double x = quad[a] - quad[b], y = quad[a + 1] - quad[b + 1], z = quad[a + 2] - quad[b + 2];
		return Math.sqrt(x * x + y * y + z * z);
	}

	private Map<String, Object> snapshot(VehicleExtension vehicle, int index, long now, boolean left, boolean right, Screen screen) {
		final Map<String, Object> inputs = new HashMap<>();
		final VehicleExtraData data = vehicle.vehicleExtraData;
		final boolean atStation = !vehicle.isMoving() && data.getThisStationId() != 0 && data.getDoorMultiplier() > 0;
		if (page.inputs.contains("clock")) {
			final Map<String, Object> clock = new HashMap<>();
			clock.put("seconds", now / 1000);
			clock.put("millis", now);
			inputs.put("clock", clock);
		}
		if (page.inputs.contains("route") || page.inputs.contains("stations")) {
			final SimplifiedRoute route = MinecraftClientData.getInstance().simplifiedRouteIdMap.get(data.getThisRouteId());
			if (page.inputs.contains("route")) {
				final Map<String, Object> info = new HashMap<>();
				info.put("id", data.getThisRouteId());
				info.put("name", translate(data.getThisRouteName()));
				info.put("terminal", translate(data.getThisRouteDestination()));
				info.put("color", String.format("#%06x", data.getThisRouteColor() & 0xFFFFFF));
				info.put("stationCount", route == null ? 0L : (long) route.getPlatforms().size());
				final int nextIndex = route == null ? -1 : route.getPlatformIndex(atStation ? data.getThisPlatformId() : data.getNextPlatformId());
				info.put("nextIndex", (long) nextIndex);
				info.put("etas", route == null ? Collections.emptyList() : estimateArrivals(vehicle, route, nextIndex, screen));
				info.put("exits", stationExits(atStation ? data.getThisStationId() : data.getNextStationId()));
				info.put("nextStation", translate(data.getNextStationName()));
				info.put("currentStation", translate(data.getThisStationName()));
				final List<Object> interchanges = new ArrayList<>();
				if (routeInterchanges) data.iterateInterchanges((station, colors) -> appendInterchanges(interchanges, station, colors));
				info.put("interchanges", interchanges);
				inputs.put("route", info);
			}
			if (page.inputs.contains("stations")) {
				if (stationCache.size() > 64) stationCache.clear();
				inputs.put("stations", route == null ? Collections.emptyList() : stationCache.computeIfAbsent(route, UiDisplay::stationSnapshot));
			}
		}
		if (page.inputs.contains("status") || page.inputs.contains("vehicle") || page.inputs.contains("car")) {
			final Map<String, Object> status = new HashMap<>();
			status.put("atStation", atStation);
			status.put("onRoute", vehicle.getIsOnRoute());
			if (!atStation || screen.arrivalStation != data.getThisStationId()) {
				screen.arrivalStation = atStation ? data.getThisStationId() : 0;
				screen.arrivalSince = now;
			}
			status.put("stationMillis", atStation ? Math.max(0L, now - screen.arrivalSince) : 0L);
			status.put("speed", vehicle.getSpeed() * 1000);
			status.put("doorsOpen", vehicle.persistentVehicleData.getDoorValue() > 0);
			status.put("doorLeftOpen", left && vehicle.persistentVehicleData.getDoorValue() > 0);
			status.put("doorRightOpen", right && vehicle.persistentVehicleData.getDoorValue() > 0);
			status.put("direction", vehicle.getReversed() ? -1L : 1L);
			final Map<String, Object> car = new HashMap<>();
			car.put("index", (long) index);
			car.put("count", (long) data.immutableVehicleCars.size());
			car.put("reversed", vehicle.getReversed());
			if (page.inputs.contains("status")) inputs.put("status", status);
			if (page.inputs.contains("car")) inputs.put("car", car);
			if (page.inputs.contains("vehicle")) {
				final Map<String, Object> details = new HashMap<>();
				details.put("status", status);
				details.put("car", car);
				inputs.put("vehicle", details);
			}
		}
		return inputs;
	}

	private static List<Object> estimateArrivals(VehicleExtension vehicle, SimplifiedRoute route, int nextIndex, Screen screen) {
		if (screen.pathIdentity != vehicle.vehicleExtraData.immutablePath) {
			screen.pathIdentity = vehicle.vehicleExtraData.immutablePath;
			screen.platformStops.clear();
			vehicle.vehicleExtraData.immutablePath.forEach(path -> {
				if (path.getDwellTime() > 0) screen.platformStops.add(path);
			});
		}
		final List<Object> result = new ArrayList<>();
		final double progress = vehicle.getRailProgress();
		int pathIndex = 0;
		double dwellSeconds = 0;
		for (int i = 0; i < route.getPlatforms().size(); i++) {
			Object eta = org.mtr.libraries.ui.dev.cel.common.values.NullValue.NULL_VALUE;
			if (i >= nextIndex && nextIndex >= 0) {
				final long platform = route.getPlatforms().get(i).getPlatformId();
				for (; pathIndex < screen.platformStops.size(); pathIndex++) {
					final PathData path = screen.platformStops.get(pathIndex);
					if (path.getSavedRailBaseId() == platform && path.getDwellTime() > 0 && path.getEndDistance() + .01 >= progress) {
						eta = (long) Math.ceil((Math.max(0, path.getEndDistance() - progress) / 15 + dwellSeconds) / 60);
						dwellSeconds += path.getDwellTime() / 1000D;
						pathIndex++;
						break;
					}
				}
			}
			result.add(eta);
		}
		return result;
	}

	private static List<Object> stationExits(long stationId) {
		final Station station = MinecraftClientData.getInstance().stationIdMap.get(stationId);
		final List<Object> result = new ArrayList<>();
		if (station != null) station.getExits().forEach(exit -> {
			final Map<String, Object> info = new HashMap<>();
			info.put("name", translate(exit.getName()));
			final List<Object> destinations = new ArrayList<>();
			exit.getDestinations().forEach(destination -> destinations.add(translate(destination)));
			info.put("destinations", destinations);
			result.add(info);
		});
		return result;
	}

	private static List<Object> stationSnapshot(SimplifiedRoute route) {
		final List<Object> stations = new ArrayList<>();
		route.getPlatforms().forEach(stop -> {
			final Map<String, Object> station = new HashMap<>();
			station.put("id", stop.getStationId());
			station.put("name", translate(stop.getStationName()));
			final List<Object> interchanges = new ArrayList<>();
			appendInterchanges(interchanges, stop.getStationName(), stop);
			station.put("interchanges", Collections.unmodifiableList(interchanges));
			stations.add(Collections.unmodifiableMap(station));
		});
		return Collections.unmodifiableList(stations);
	}

	private static void appendInterchanges(List<Object> result, String station, InterchangeColorsForStationName colors) {
		colors.forEach((color, routes) -> routes.forEach(name -> {
			final Map<String, Object> interchange = new HashMap<>();
			interchange.put("name", translate(name));
			interchange.put("station", translate(station));
			interchange.put("color", String.format("#%06x", color & 0xFFFFFF));
			result.add(Collections.unmodifiableMap(interchange));
		}));
	}

	static Map<String, Object> translate(String raw) {
		final int separator = raw.indexOf("||");
		final Map<String, Object> name = new HashMap<>();
		name.put("raw", raw);
		name.put("variants", Arrays.asList((separator < 0 ? raw : raw.substring(0, separator)).split("\\|", -1)));
		name.put("description", separator < 0 ? org.mtr.libraries.ui.dev.cel.common.values.NullValue.NULL_VALUE : raw.substring(separator + 2));
		return name;
	}

	static void commitPending() {
		final long now = MainRenderer.getTimerMillis();
		for (int i = IN_FLIGHT.size(); i > 0; i--) {
			final Screen screen = IN_FLIGHT.removeFirst();
			if (screen.pending == null) continue;
			if (screen.closed || now - screen.lastSeen > 250) {
				if (screen.pending.isDone()) {
					screen.pending = null;
					screen.lastInputs = null;
				} else IN_FLIGHT.addLast(screen);
			} else if (!screen.commit()) IN_FLIGHT.addLast(screen);
		}
	}

	static void dispatchRequests() {
		final long now = MainRenderer.getTimerMillis();
		while (IN_FLIGHT.size() < MAX_PENDING && !REQUESTS.isEmpty()) {
			final Screen screen = REQUESTS.removeFirst();
			if (screen.requested == null) continue;
			if (now - screen.lastSeen <= 250) {
				screen.submit(now);
				IN_FLIGHT.addLast(screen);
			} else {
				screen.requested = null;
				screen.lastInputs = null;
			}
		}
	}

	boolean expire() {
		final long now = MainRenderer.getTimerMillis();
		screens.values().removeIf(screen -> {
			if (now - screen.lastSeen < 1000) return false;
			screen.close();
			return true;
		});
		return screens.isEmpty();
	}

	void clear() {
		screens.values().forEach(Screen::close);
		screens.clear();
		stationCache.clear();
	}

	private static final class Frame {
		final UiTexturePool.Key key;
		final UiTexturePool.Raster raster;

		Frame(UiTexturePool.Key key, UiTexturePool.Raster raster) {
			this.key = key;
			this.raster = raster;
		}
	}

	final class Screen {
		final UiPage.Instance instance = page.new Instance();
		long lastSeen, arrivalSince, arrivalStation, lastChangedAt = -1;
		Object pathIdentity;
		final List<PathData> platformStops = new ArrayList<>();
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
			if (requested == null) REQUESTS.addLast(this);
			requested = snapshot;
			requestedDependencies = dependencies;
			requestedInterval = interval;
		}

		void submit(long now) {
			final Map<String, Object> snapshot = requested;
			final List<List<Object>> previous = lastCommands;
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
				final UiTexturePool.Key key = new UiTexturePool.Key(generation, width, height, commands);
				return new Frame(key, UiTexturePool.paint(key, previous == null ? null : new UiTexturePool.Key(generation, width, height, previous)));
			} catch (Exception e) {
				throw new IllegalArgumentException(page.entry, e);
			}
		}

		boolean commit() {
			if (pending == null || !pending.isDone()) return false;
			if (closed) {
				pending = null;
				return true;
			}
			try {
				final Frame frame = pending.join();
				if (frame != null) {
					final long now = MainRenderer.getTimerMillis();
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
					lastCommands = frame.key.commands;
					lastChangedAt = now;
				}
			} catch (RuntimeException e) {
				Init.LOGGER.warn("Vehicle UI update failed: " + page.entry, e);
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
			screenCount--;
			REQUESTS.remove(this);
			requested = null;
			if (pending != null && pending.isDone()) pending = null;
			UiTexturePool.release(texture);
			texture = null;
		}
	}
}
