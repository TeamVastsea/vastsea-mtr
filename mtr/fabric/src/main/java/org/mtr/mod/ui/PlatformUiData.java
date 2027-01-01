package org.mtr.mod.ui;

import org.mtr.core.data.Platform;
import org.mtr.core.data.SimplifiedRoute;
import org.mtr.core.data.SimplifiedRoutePlatform;
import org.mtr.libraries.it.unimi.dsi.fastutil.ints.IntArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectIntImmutablePair;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.client.RouteMapGenerator;
import org.mtr.mod.client.RouteMapLayout;
import org.mtr.mod.config.Config;
import org.mtr.mod.config.LanguageDisplay;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;

import java.util.*;

/** Immutable station snapshots; the same route topology also powers the legacy route signs. */
final class PlatformUiData {
	static Map<String, Object> snapshot(long platformId, Set<Long> routeIds, String variant, int direction, int width, int height, boolean includeRoutes) {
		final ObjectArrayList<ObjectIntImmutablePair<SimplifiedRoute>> details = new ObjectArrayList<>();
		final IntArrayList colors = RouteMapGenerator.getRouteStream(platformId, routeIds, (route, index) -> details.add(new ObjectIntImmutablePair<>(route, index)));
		final Platform platform = MinecraftClientData.getInstance().platformIdMap.get(platformId);
		final String name = platform == null || platform.area == null ? "" : platform.area.getName();
		final String number = platform == null ? "" : platform.getName();
		final List<String> destinations = new ArrayList<>(), palette = new ArrayList<>();
		colors.forEach((int color) -> palette.add(color(color)));
		final List<Object> routes = new ArrayList<>();
		for (ObjectIntImmutablePair<SimplifiedRoute> detail : details) {
			final SimplifiedRoute route = detail.left();
			final String destination = route.getPlatforms().get(detail.rightInt()).getDestination();
			destinations.add(destination);
			if (!includeRoutes) continue;
			final List<Object> stations = new ArrayList<>();
			for (SimplifiedRoutePlatform stop : route.getPlatforms()) {
				final List<Object> transfers = new ArrayList<>();
				stop.forEach((transferColor, names) -> names.forEach(transfer -> transfers.add(map("name", UiInputs.translate(transfer), "color", color(transferColor), "station", UiInputs.translate(stop.getStationName())))));
				stations.add(map("name", UiInputs.translate(stop.getStationName()), "id", stop.getStationId(), "interchanges", transfers));
			}
			routes.add(map("name", UiInputs.translate(route.getName()), "color", color(route.getColor()), "currentIndex", (long) detail.rightInt(), "destination", UiInputs.translate(destination), "stations", stations));
		}
		String destination = IGui.mergeStations(destinations);
		if (!destination.isEmpty() && !details.isEmpty()) {
			switch (details.get(0).left().getCircularState()) {
				case CLOCKWISE:
					destination = IGui.insertTranslation(TranslationProvider.GUI_MTR_CLOCKWISE_VIA_CJK, TranslationProvider.GUI_MTR_CLOCKWISE_VIA, 1, destination);
					break;
				case ANTICLOCKWISE:
					destination = IGui.insertTranslation(TranslationProvider.GUI_MTR_ANTICLOCKWISE_VIA_CJK, TranslationProvider.GUI_MTR_ANTICLOCKWISE_VIA, 1, destination);
					break;
				default:
					destination = IGui.insertTranslation(TranslationProvider.GUI_MTR_TO_CJK, TranslationProvider.GUI_MTR_TO, 1, destination);
			}
		}
		final List<Object> segments = new ArrayList<>(), nodes = new ArrayList<>();
		int fontSize = Math.max(8, height / 12), labelWidth = width;
		if (variant.endsWith("route") && !details.isEmpty()) {
			final RouteMapLayout layout = new RouteMapLayout(details, direction == 2);
			final double rawWidth = layout.xOffset + layout.bounds[0] + .5;
			final double yOffset = Math.abs(layout.bounds[1]) + 1;
			final double rawHeight = yOffset + layout.bounds[2] + 1;
			final double sx = width / rawWidth, sy = height / rawHeight;
			fontSize = Math.max(6, (int) Math.ceil(Math.min(sy, sx) / 4));
			labelWidth = Math.max(12, (int) (sx * .45));
			final double thickness = Math.max(2, Math.min(sx, sy) / 8);
			final Set<String> common = new HashSet<>();
			for (int r = 0; r < details.size(); r++) {
				final ObjectIntImmutablePair<SimplifiedRoute> detail = details.get(r);
				final int current = detail.rightInt();
				final List<SimplifiedRoutePlatform> stations = detail.left().getPlatforms();
				for (int i = 0; i < stations.size(); i++) {
					final RouteMapLayout.StationPosition position = layout.positions.get(r).get(i - current);
					if (position == null) continue;
					final int x = (int) Math.round((position.x + layout.xOffset) * sx), y = (int) Math.round((position.y + yOffset) * sy);
					final boolean passed = i < current;
					if (i + 1 < stations.size()) {
						final RouteMapLayout.StationPosition next = layout.positions.get(r).get(i + 1 - current);
						if (next != null) {
							final double nx = (next.x + layout.xOffset) * sx, ny = (next.y + yOffset) * sy;
							addRouteLine(segments, x, y, nx, ny, yOffset * sy, thickness, passed ? "#aaaaaa" : color(detail.left().getColor()));
						}
					}
					final SimplifiedRoutePlatform station = stations.get(i);
					if (position.isCommon && !common.add(station.getStationId() + "/" + x)) continue;
					final List<String> transfers = new ArrayList<>(), transferColors = new ArrayList<>();
					station.forEach((transferColor, names) -> {
						if (!layout.colors.contains(transferColor)) {
							transferColors.add(color(transferColor));
							names.forEach(transfer -> transfers.add(transfer.split("\\|\\|", 2)[0]));
						}
					});
					final boolean below = position.isCommon ? Math.abs(i - current) % 2 == 0 : position.y >= 0;
					final int markerHeight = Math.max(4, (int) (thickness * 2 + (position.isCommon ? Math.max(0, layout.colorIndices[layout.colorIndices.length - 1]) * sy * 3 / 16 : 0)));
					final int labelY = below ? y + markerHeight + fontSize : y - fontSize - 4;
					nodes.add(map("x", (long) x, "y", (long) y, "markerHeight", (long) markerHeight, "labelY", (long) labelY, "below", below, "current", i == current,
							"passed", passed, "primary", primary(station.getStationName()), "secondary", secondary(station.getStationName()),
							"transfer", IGui.mergeStations(transfers).replace('|', ' '), "transferColors", transferColors));
				}
			}
		}
		return map("id", platformId, "variant", variant, "number", number, "name", UiInputs.translate(name), "namePrimary", primary(name), "nameSecondary", secondary(name),
				"destination", UiInputs.translate(destination), "destinationPrimary", primary(destination), "destinationSecondary", secondary(destination),
				"colors", palette, "routes", routes, "segments", segments, "nodes", nodes, "fontSize", (long) fontSize, "labelWidth", (long) labelWidth,
				"width", (long) width, "height", (long) height, "transparent", variant.startsWith("psd"), "direction", (long) direction,
				"arrowLeft", (direction & 1) != 0, "arrowRight", (direction & 2) != 0, "terminating", details.isEmpty());
	}

	/** Stable sample data for comparing resource-pack styles, even when no platform is nearby. */
	static Map<String, Object> preview(String variant, int direction, int width, int height) {
		final String[] names = {"西站|West", "中央|Central", "東站|East", "終點|Terminus"};
		final String routeColor = "#287cbe";
		final List<Object> stations = new ArrayList<>(), segments = new ArrayList<>(), nodes = new ArrayList<>();
		final int fontSize = Math.max(4, height / 8), marker = Math.max(3, fontSize);
		for (int i = 0; i < names.length; i++) {
			final int x = width * (direction == 2 ? i * 2 + 1 : 7 - i * 2) / 8;
			final int y = height / 2;
			final boolean passed = i < 1;
			stations.add(map("name", UiInputs.translate(names[i]), "id", (long) i + 1, "interchanges", Collections.emptyList()));
			nodes.add(map("x", (long) x, "y", (long) y, "markerHeight", (long) marker,
					"labelY", (long) (Math.abs(i - 1) % 2 == 0 ? y + marker + fontSize : y - fontSize - 2), "below", Math.abs(i - 1) % 2 == 0,
					"current", i == 1, "passed", passed, "primary", names[i].split("\\|")[0],
					"secondary", names[i].split("\\|")[1], "transfer", "", "transferColors", Collections.emptyList()));
			if (i + 1 < names.length) addSegment(segments, x, y, x + (direction == 2 ? 1 : -1) * width / 4.0, y, marker / 2.0, passed ? "#aaaaaa" : routeColor);
		}
		final String destination = "往終點|To Terminus";
		return map("id", 1L, "variant", variant, "number", "2", "name", UiInputs.translate(names[1]), "namePrimary", "中央", "nameSecondary", "Central",
				"destination", UiInputs.translate(destination), "destinationPrimary", "往終點", "destinationSecondary", "To Terminus",
				"colors", Arrays.asList(routeColor, "#ad4850"), "routes", Collections.singletonList(map("name", UiInputs.translate("示例綫|Example Line"),
						"color", routeColor, "currentIndex", 1L, "destination", UiInputs.translate(destination), "stations", stations)),
				"segments", segments, "nodes", nodes, "fontSize", (long) fontSize, "labelWidth", (long) width / 4,
				"width", (long) width, "height", (long) height, "transparent", variant.startsWith("psd"), "direction", (long) direction,
				"arrowLeft", (direction & 1) != 0, "arrowRight", (direction & 2) != 0, "terminating", false);
	}

	private static void addRouteLine(List<Object> segments, double x, double y, double nx, double ny, double centerY, double thickness, String color) {
		final double dx = nx - x, dy = ny - y;
		final double ax = Math.abs(dx), ay = Math.abs(dy);
		if (ax >= ay) {
			final boolean outer = Math.abs(y - centerY) > Math.abs(ny - centerY);
			final double bendX = x + Math.copySign(outer ? ax - ay : ay, dx);
			final double bendY = outer ? y : ny;
			addSegment(segments, x, y, bendX, bendY, thickness, color);
			addSegment(segments, bendX, bendY, nx, ny, thickness, color);
		} else {
			final double midX = (x + nx) / 2, a = y + Math.copySign(ax / 2, dy), b = ny - Math.copySign(ax / 2, dy);
			addSegment(segments, x, y, midX, a, thickness, color);
			addSegment(segments, midX, a, midX, b, thickness, color);
			addSegment(segments, midX, b, nx, ny, thickness, color);
		}
	}

	private static void addSegment(List<Object> segments, double x, double y, double nx, double ny, double thickness, String color) {
		final double length = Math.hypot(nx - x, ny - y);
		if (length == 0) return;
		final double dx = (ny - y) * thickness / (2 * length), dy = (x - nx) * thickness / (2 * length);
		segments.add(map("color", color, "points", Arrays.asList(point(x + dx, y + dy), point(nx + dx, ny + dy), point(nx - dx, ny - dy), point(x - dx, y - dy))));
	}

	private static List<Long> point(double x, double y) {
		return Arrays.asList(Math.round(x), Math.round(y));
	}

	private static String color(int color) {
		return String.format("#%06x", color & 0xffffff);
	}

	private static List<String> names(String raw) {
		final List<String> all = Arrays.asList(raw.split("\\|\\|", 2)[0].split("\\|", -1));
		final List<String> filtered = new ArrayList<>();
		final LanguageDisplay display = Config.getClient().getLanguageDisplay();
		if (display == LanguageDisplay.NORMAL) return all;
		for (String name : all) if (IGui.isCjk(name) == (display == LanguageDisplay.CJK_ONLY)) filtered.add(name);
		return filtered.isEmpty() ? all : filtered;
	}

	private static String primary(String raw) {
		return names(raw).get(0);
	}

	private static String secondary(String raw) {
		final List<String> names = names(raw);
		return names.size() <= 1 ? "" : String.join(" | ", names.subList(1, names.size()));
	}

	private static Map<String, Object> map(Object... entries) {
		final Map<String, Object> result = new LinkedHashMap<>();
		for (int i = 0; i < entries.length; i += 2) result.put((String) entries[i], entries[i + 1]);
		return Collections.unmodifiableMap(result);
	}
}
