package org.mtr.mod.ui;

import org.mtr.libraries.com.google.gson.JsonElement;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.core.data.Platform;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.Init;
import org.mtr.mod.block.PlatformDoorSettings;
import org.mtr.mod.config.Config;
import org.mtr.mod.config.LanguageDisplay;
import org.mtr.mod.data.IGui;
import org.mtr.mod.render.MainRenderer;

import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Resource-pack styles and logical surfaces for the five station-door display variants. */
public final class PlatformUiSystem {
	public static final String PSD_ARROW = "psd_arrow", PSD_ROUTE = "psd_route", APG_ARROW = "apg_arrow",
			APG_ROUTE = "apg_route", APG_STATION_NAME = "apg_station_name", COLOR_STRIP = "color_strip";
	private static final List<String> VARIANTS = Arrays.asList(PSD_ARROW, PSD_ROUTE, APG_ARROW, APG_ROUTE, APG_STATION_NAME, COLOR_STRIP);
	private static volatile Map<String, Style> styles = Collections.emptyMap();
	private static volatile UiRuntime.PreparedPage settingsPage, selectorPage;
	private static final AtomicLong dataRevision = new AtomicLong();
	private static long cachedRevision = -1, cachedWorldRevision = -1;
	private static WeakReference<MinecraftClientData> cachedWorld = new WeakReference<>(null);
	private static final Map<Long, Long> platformIds = new LinkedHashMap<Long, Long>(16, .75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Long, Long> eldest) {
			return size() > 2048;
		}
	};
	private static final Map<List<Object>, Map<String, Object>> snapshots = new LinkedHashMap<List<Object>, Map<String, Object>>(16, .75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<List<Object>, Map<String, Object>> eldest) {
			return size() > 512;
		}
	};

	public static final class Reload {
		private final UiRuntime.Reload runtime;
		private final List<JsonObject> configs = new ArrayList<>();

		public Reload(UiRuntime.Reload runtime) {
			this.runtime = runtime;
			runtime.publish(() -> {
				styles = Collections.emptyMap();
				settingsPage = null;
				selectorPage = null;
			});
			invalidateData();
			runtime.prepare(this::prepare);
		}

		public void collect(JsonObject manifest) {
			runtime.checkCollecting();
			final JsonElement entries = manifest.get("platformDoorUis");
			if (entries != null && entries.isJsonArray()) {
				for (JsonElement entry : entries.getAsJsonArray()) {
					if (entry.isJsonObject()) configs.add(entry.getAsJsonObject().deepCopy());
				}
			}
		}

		private void prepare(UiRuntime.Resources resources) {
			final Map<String, Style> next = new LinkedHashMap<>();
			final Style defaults = new Style("Default");
			for (String variant : VARIANTS) {
				try {
					final String page = variant.endsWith("arrow") ? "arrow" : variant.endsWith("route") ? "route" : variant.equals(COLOR_STRIP) ? "color_strip" : "station_name";
					defaults.pages.put(variant, load(resources, "mtr:ui/platform_door/" + page + ".mtrui", 30));
				} catch (Exception e) {
					Init.LOGGER.error("Could not prepare default " + variant + " platform door UI", e);
				}
			}
			next.put(PlatformDoorSettings.DEFAULT_STYLE, defaults);
			for (JsonObject config : configs) {
				if (!runtime.isCurrent()) return;
				try {
					final String id = config.get("id").getAsString();
					if (!PlatformDoorSettings.isStyleId(id) || id.equals(PlatformDoorSettings.DEFAULT_STYLE)) throw new IllegalArgumentException("Invalid platform door UI id " + id);
					final Style style = new Style(config.has("name") ? config.get("name").getAsString() : id);
					final JsonObject variants = config.getAsJsonObject("variants");
					final int fps = config.has("maxFps") ? config.get("maxFps").getAsInt() : 30;
					for (String variant : VARIANTS) {
						if (variants != null && variants.has(variant)) style.pages.put(variant, load(resources, variants.get(variant).getAsString(), fps));
					}
					if (style.pages.isEmpty()) throw new IllegalArgumentException("No platform door UI variants");
					next.put(id, style);
				} catch (Exception e) {
					Init.LOGGER.warn("Skipping invalid platform door UI: {}", e.getMessage(), e);
				}
			}
			UiRuntime.PreparedPage settings = null;
			try {
				settings = resources.load("mtr:ui/platform_door/settings.mtrui");
				settings.page.validateHostInputs(input -> input.equals("settings") ? "PlatformSettings" : null);
			} catch (Exception e) {
				Init.LOGGER.error("Could not prepare platform door settings UI", e);
			}
			UiRuntime.PreparedPage selector = null;
			try {
				selector = resources.load("mtr:ui/platform_door/style_selector.mtrui");
				selector.page.validateHostInputs(input -> input.equals("selection") ? "PlatformStyleSelection" : null);
			} catch (Exception e) {
				Init.LOGGER.error("Could not prepare platform door style selector", e);
			}
			final UiRuntime.PreparedPage prepared = settings, preparedSelector = selector;
			runtime.publish(() -> {
				styles = Collections.unmodifiableMap(next);
				settingsPage = prepared;
				selectorPage = preparedSelector;
			});
		}

		private Display load(UiRuntime.Resources resources, String id, int fps) throws Exception {
			final UiRuntime.PreparedPage page = resources.load(id);
			page.page.validateHostInputs(input -> input.equals("platform") ? "PlatformDisplay" : input.equals("allRoutes") ? UiTypes.defaultInputType(input) : null);
			return new Display(page, fps);
		}
	}

	private static final class Style {
		final String name;
		final Map<String, Display> pages = new HashMap<>();

		Style(String name) {
			this.name = name;
		}
	}

	private static final class Display {
		final UiRuntime.PreparedPage page;
		final int fps;
		final boolean includeRoutes;
		final Map<List<Integer>, UiSurface<Void>> surfaces = new LinkedHashMap<List<Integer>, UiSurface<Void>>(16, .75F, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<List<Integer>, UiSurface<Void>> eldest) {
				return size() > 64;
			}
		};

		Display(UiRuntime.PreparedPage page, int fps) {
			this.page = page;
			this.fps = fps;
			includeRoutes = page.page.dependencies.stream().anyMatch(path -> path.equals("platform") || path.startsWith("platform.routes"));
		}

		Identifier preview(String variant, int direction, int width, int height) {
			final List<Integer> size = Arrays.asList(width, height);
			final UiSurface<Void> surface = surfaces.computeIfAbsent(size, ignored -> page.createSurface(width, height, fps, false, () -> null, () -> {}));
			final List<Object> key = Arrays.asList("preview", variant, direction, width, height, page.page.entry);
			return surface.sample(key, width, MainRenderer.getTimerMillis(), (state, inputs) -> {
				refreshDataCache();
				if (page.page.inputs.contains("allRoutes")) inputs.put("allRoutes", Collections.emptyList());
				if (page.page.inputs.contains("platform")) inputs.put("platform", snapshots.computeIfAbsent(key,
						ignored -> measureDefaultArrow(PlatformUiData.preview(variant, direction, width, height), height)));
			});
		}

		Identifier texture(long platform, Set<Long> routeIds, String variant, int direction, int width, int height, double projectedSize) {
			final List<Integer> size = Arrays.asList(width, height);
			final UiSurface<Void> surface = surfaces.computeIfAbsent(size, ignored -> page.createSurface(width, height, fps, false, () -> null, () -> {}));
			final List<Object> key = Arrays.asList(platform, routeIds, variant, direction, width, height, includeRoutes, page.page.entry);
			return surface.sample(key, projectedSize, MainRenderer.getTimerMillis(), (state, inputs) -> {
				refreshDataCache();
				if (page.page.inputs.contains("allRoutes")) {
					final List<Map<String, Object>> allRoutes = UiInputs.allRoutes();
					inputs.put("allRoutes", routeIds.isEmpty() ? allRoutes : allRoutes.stream()
							.filter(route -> routeIds.contains(route.get("id"))).collect(Collectors.toList()));
				}
				if (page.page.inputs.contains("platform")) inputs.put("platform", snapshots.computeIfAbsent(key, ignored -> measureDefaultArrow(PlatformUiData.snapshot(platform, routeIds, variant, direction, width, height, includeRoutes), height)));
			});
		}
		/** The original direction sign centers arrows, badge and the measured destination as one group. */
		private Map<String, Object> measureDefaultArrow(Map<String, Object> snapshot, int height) {
			if (!page.page.entry.equals("mtr:ui/platform_door/arrow.mtrui")) return snapshot;
			final int tile = height - height / 4 * 2;
			final Map<String, Object> measured = new HashMap<>(snapshot);
			measured.put("labelWidth", (long) Math.max(
					page.page.measureText((String) snapshot.get("destinationPrimary"), "mtr:font/noto-serif-cjk-tc-semibold.ttf", tile * 3 / 5),
					page.page.measureText((String) snapshot.get("destinationSecondary"), "mtr:font/noto-sans-semibold.ttf", tile * 3 / 10)));
			return Collections.unmodifiableMap(measured);
		}
	}

	private static Display display(String style, String variant) {
		final Map<String, Style> current = styles;
		final Style preferred = current.get(style);
		if (preferred != null && preferred.pages.containsKey(variant)) return preferred.pages.get(variant);
		final Style defaults = current.get(PlatformDoorSettings.DEFAULT_STYLE);
		return defaults == null ? null : defaults.pages.get(variant);
	}

	public static boolean hasDisplay(String style, String variant) {
		return display(style, variant) != null;
	}

	public static Identifier texture(String style, String variant, long platform, Set<Long> routeIds, int direction, float aspect, double projectedSize) {
		final Display display = display(style, variant);
		if (display == null || aspect <= 0 || !Float.isFinite(aspect)) return null;
		final int[] size = textureSize(variant, platform, aspect);
		return display.texture(platform, routeIds, variant, variant.equals(COLOR_STRIP) ? 0 : direction, size[0], size[1], projectedSize);
	}

	static int[] textureSize(String variant, long platform, float aspect) {
		if (variant.equals(COLOR_STRIP)) return new int[]{1, 64};
		final int resolution = 32 << Math.max(0, Math.min(5, Config.getClient().getDynamicTextureResolution()));
		final int baseHeight;
		if (variant.equals(APG_STATION_NAME)) {
			final Platform stop = MinecraftClientData.getInstance().platformIdMap.get(platform);
			final String station = stop == null || stop.area == null ? "" : stop.area.getName();
			final boolean hasLatin = Arrays.stream(station.split("\\|")).anyMatch(name -> !IGui.isCjk(name));
			final boolean largeText = IGui.isCjk(station) && (Config.getClient().getLanguageDisplay() != LanguageDisplay.NON_CJK_ONLY || !hasLatin);
			baseHeight = Math.max(1, resolution * 15 / (largeText ? 32 : 64));
		} else {
			baseHeight = variant.endsWith("route") ? resolution * 2 : resolution;
		}
		final int height = Math.max(1, Math.min(baseHeight, (int) Math.min(4096 / (double) aspect, Math.sqrt(4194304 / (double) aspect))));
		final int width = Math.max(1, Math.min(Math.min(4096, 4194304 / height), Math.round(height * aspect)));
		return new int[]{width, height};
	}

	/** The anchor/center is identical for every block of a connected display group. */
	public static void findPlatform(BlockPos center, long selectedPlatform, Consumer<Platform> consumer) {
		if (selectedPlatform != 0) {
			final Platform platform = MinecraftClientData.getInstance().platformIdMap.get(selectedPlatform);
			if (platform != null) consumer.accept(platform);
			return;
		}
		refreshDataCache();
		final long key = center.asLong();
		final MinecraftClientData data = MinecraftClientData.getInstance();
		final Long id = platformIds.get(key);
		final Platform cached = id == null ? null : data.platformIdMap.get(id.longValue());
		if (cached != null) {
			consumer.accept(cached);
			return;
		}
		// A missing or stale platform is never a valid cache entry.
		platformIds.remove(key);
		data.findClosePlatform(Init.blockPosToPosition(center), 5, platform -> {
			platformIds.put(key, platform.getId());
			consumer.accept(platform);
		});
	}

	private static void refreshDataCache() {
		final long revision = dataRevision.get();
		final MinecraftClientData world = MinecraftClientData.getInstance();
		final long worldRevision = world.getDataRevision();
		// The first rendered frame can precede the initial GET_DATA response.
		// Discard cached misses as soon as station/platform data arrives.
		if (cachedRevision != revision || cachedWorld.get() != world || cachedWorldRevision != worldRevision) {
			snapshots.clear();
			platformIds.clear();
			cachedRevision = revision;
			cachedWorld = new WeakReference<>(world);
			cachedWorldRevision = worldRevision;
		}
	}

	public static void invalidateData() {
		dataRevision.incrementAndGet();
	}

	static Map<String, String> availableStyles(boolean apg) {
		final Map<String, String> result = new LinkedHashMap<>();
		result.put(PlatformDoorSettings.DEFAULT_STYLE, "Default");
		styles.forEach((id, style) -> {
			if (style.pages.keySet().stream().anyMatch(variant -> variant.equals(COLOR_STRIP) || variant.startsWith(apg ? "apg_" : "psd_"))) result.put(id, style.name);
		});
		return result;
	}

	static Identifier preview(String style, String variant, int direction, int width, int height) {
		final Display display = display(style, variant);
		return display == null ? null : display.preview(variant, direction, width, height);
	}

	/** Fit the world texture into the thumbnail without stretching its aspect ratio. */
	static float[] fitPreview(int width, int height, int availableWidth, int availableHeight) {
		final float fit = Math.min((float) availableWidth / width, (float) availableHeight / height);
		return new float[]{width * fit, height * fit};
	}

	static UiRuntime.PreparedPage selectorPage() {
		return selectorPage;
	}

	static UiRuntime.PreparedPage settingsPage() {
		return settingsPage;
	}

	private PlatformUiSystem() {}
}
