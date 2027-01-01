package org.mtr.mod.ui;

import org.mtr.core.data.Route;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.packet.PacketOpenDashboardScreen;

import java.lang.ref.WeakReference;
import java.util.*;
import java.util.stream.Collectors;

/** Common read-only values supplied by UI hosts. */
final class UiInputs {
	private static WeakReference<MinecraftClientData> routeData = new WeakReference<>(null);
	private static long routeRevision = -1;
	private static List<Map<String, Object>> routeSnapshot = Collections.emptyList();

	/** Read-only snapshot of the existing dashboard route list, shared by UI hosts. */
	static List<Map<String, Object>> allRoutes() {
		final MinecraftClientData data = MinecraftClientData.getDashboardInstance();
		PacketOpenDashboardScreen.requestListDataIfNeeded();
		if (routeData.get() != data || routeRevision != data.getDataRevision()) {
			final List<Map<String, Object>> next = Collections.unmodifiableList(data.routes.stream().sorted(Comparator.comparingLong(Route::getId)).map(route -> {
				final Map<String, Object> info = new LinkedHashMap<>();
				info.put("id", route.getId());
				info.put("name", Collections.unmodifiableMap(translate(route.getName())));
				info.put("number", route.getRouteNumber());
				info.put("color", String.format(Locale.ROOT, "#%06x", route.getColor()));
				info.put("hidden", route.getHidden());
				return Collections.unmodifiableMap(info);
			}).collect(Collectors.toList()));
			if (!routeSnapshot.equals(next)) routeSnapshot = next;
			routeData = new WeakReference<>(data);
			routeRevision = data.getDataRevision();
		}
		return routeSnapshot;
	}

	static Map<String, Object> clock(long now) {
		final Map<String, Object> clock = new HashMap<>();
		clock.put("seconds", now / 1000);
		clock.put("millis", now);
		return clock;
	}

	static Map<String, Object> translate(String raw) {
		final int separator = raw.indexOf("||");
		final Map<String, Object> name = new HashMap<>();
		name.put("raw", raw);
		name.put("variants", Arrays.asList((separator < 0 ? raw : raw.substring(0, separator)).split("\\|", -1)));
		name.put("description", separator < 0 ? org.mtr.libraries.ui.dev.cel.common.values.NullValue.NULL_VALUE : raw.substring(separator + 2));
		return name;
	}

	private UiInputs() {}
}
