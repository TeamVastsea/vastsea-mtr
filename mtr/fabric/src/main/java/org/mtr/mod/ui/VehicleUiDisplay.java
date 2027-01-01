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
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.VehicleExtension;
import org.mtr.mod.render.MainRenderer;
import org.mtr.mod.render.PositionAndRotation;
import org.mtr.mod.render.QueuedRenderLayer;
import org.mtr.mod.render.StoredMatrixTransformations;

import java.util.*;

import static org.mtr.mod.ui.UiInputs.translate;

final class VehicleUiDisplay {
	final UiPage page;
	final UiSurface<VehicleState> surface;
	private final double cullDistance;
	private final List<float[]> quads = new ArrayList<>();
	private final Map<SimplifiedRoute, List<Object>> stationCache = new IdentityHashMap<>();
	private final boolean perCar;
	private final boolean routeInterchanges;

	VehicleUiDisplay(UiRuntime.PreparedPage prepared, JsonObject config) {
		page = prepared.page;
		perCar = page.dependencies.stream().anyMatch(path -> path.equals("vehicle") || path.equals("car") || path.startsWith("car.") ||
				path.equals("status") || path.equals("vehicle.status") || path.startsWith("vehicle.car") || path.contains("doorLeftOpen") || path.contains("doorRightOpen"));
		final boolean continuous = page.dependencies.stream().anyMatch(path -> path.endsWith(".speed"));
		routeInterchanges = page.dependencies.stream().anyMatch(path -> path.equals("route") || path.startsWith("route.interchanges"));
		final JsonArray size = config.getAsJsonArray("texSize");
		final int width = size.get(0).getAsInt();
		final int height = size.get(1).getAsInt();
		final JsonObject refresh = config.getAsJsonObject("refresh");
		final int fps = refresh != null && refresh.has("maxFps") ? refresh.get("maxFps").getAsInt() : 30;
		surface = prepared.createSurface(width, height, fps, continuous, VehicleState::new, stationCache::clear);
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
		final boolean existing = surface.hasInstance(key);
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

		final long now = MainRenderer.getTimerMillis();
		final Identifier texture = surface.sample(key, projectedSize, now, (state, inputs) -> snapshot(vehicle, index, now, left, right, state, inputs));
		if (texture == null) return;
		MainRenderer.scheduleRender(texture, false, QueuedRenderLayer.INTERIOR, (graphics, offset) -> {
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

	private static double edge(float[] quad, int a, int b) {
		final double x = quad[a] - quad[b], y = quad[a + 1] - quad[b + 1], z = quad[a + 2] - quad[b + 2];
		return Math.sqrt(x * x + y * y + z * z);
	}

	private void snapshot(VehicleExtension vehicle, int index, long now, boolean left, boolean right, VehicleState screen, Map<String, Object> inputs) {
		if (page.inputs.contains("allRoutes")) inputs.put("allRoutes", UiInputs.allRoutes());
		final VehicleExtraData data = vehicle.vehicleExtraData;
		final boolean atStation = !vehicle.isMoving() && data.getThisStationId() != 0 && data.getDoorMultiplier() > 0;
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
				inputs.put("stations", route == null ? Collections.emptyList() : stationCache.computeIfAbsent(route, VehicleUiDisplay::stationSnapshot));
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
	}

	private static List<Object> estimateArrivals(VehicleExtension vehicle, SimplifiedRoute route, int nextIndex, VehicleState screen) {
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

	private static final class VehicleState {
		long arrivalSince, arrivalStation;
		Object pathIdentity;
		final List<PathData> platformStops = new ArrayList<>();
	}
}
