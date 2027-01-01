package org.mtr.mod.ui;

import org.mtr.libraries.com.google.gson.JsonElement;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.core.data.Platform;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.Init;
import org.mtr.mod.block.PlatformDoorSettings;
import org.mtr.mod.config.Config;
import org.mtr.mod.config.LanguageDisplay;
import org.mtr.mod.data.IGui;
import org.mtr.mod.render.MainRenderer;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/** Resource-pack styles and logical surfaces for the five station-door display variants. */
public final class PlatformUiSystem {
	public static final String PSD_ARROW = "psd_arrow", PSD_ROUTE = "psd_route", APG_ARROW = "apg_arrow",
			APG_ROUTE = "apg_route", APG_STATION_NAME = "apg_station_name", COLOR_STRIP = "color_strip";
	private static final List<String> VARIANTS = Arrays.asList(PSD_ARROW, PSD_ROUTE, APG_ARROW, APG_ROUTE, APG_STATION_NAME, COLOR_STRIP);
	private static volatile Map<String, Style> styles = Collections.emptyMap();
	private static volatile UiRuntime.PreparedPage settingsPage, selectorPage;
	private static final AtomicLong dataRevision = new AtomicLong();
	private static long cachedRevision = -1;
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
			final List<Object> key = Arrays.asList("preview", variant, direction, width, height);
			return surface.sample(key, width, MainRenderer.getTimerMillis(), (state, inputs) -> {
				refreshDataCache();
				if (page.page.inputs.contains("allRoutes")) inputs.put("allRoutes", Collections.emptyList());
				if (page.page.inputs.contains("platform")) inputs.put("platform", snapshots.computeIfAbsent(key,
						ignored -> PlatformUiData.preview(variant, direction, width, height)));
			});
		}

		Identifier texture(long platform, String variant, int direction, int width, int height, double projectedSize) {
			final List<Integer> size = Arrays.asList(width, height);
			final UiSurface<Void> surface = surfaces.computeIfAbsent(size, ignored -> page.createSurface(width, height, fps, false, () -> null, () -> {}));
			final List<Object> key = Arrays.asList(platform, variant, direction, width, height, includeRoutes);
			return surface.sample(key, projectedSize, MainRenderer.getTimerMillis(), (state, inputs) -> {
				refreshDataCache();
				if (page.page.inputs.contains("allRoutes")) inputs.put("allRoutes", UiInputs.allRoutes());
				if (page.page.inputs.contains("platform")) inputs.put("platform", snapshots.computeIfAbsent(key, ignored -> PlatformUiData.snapshot(platform, variant, direction, width, height, includeRoutes)));
			});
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

	public static Identifier texture(String style, String variant, long platform, int direction, float aspect, double projectedSize) {
		final Display display = display(style, variant);
		if (display == null || aspect <= 0 || !Float.isFinite(aspect)) return null;
		if (variant.equals(COLOR_STRIP)) return display.texture(platform, variant, 0, 1, 64, projectedSize);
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
		return display.texture(platform, variant, direction, width, height, projectedSize);
	}

	/** The anchor/center is identical for every block of a connected display group. */
	public static void findPlatform(BlockPos center, Consumer<Platform> consumer) {
		refreshDataCache();
		final long key = center.asLong();
		if (!platformIds.containsKey(key)) {
			platformIds.put(key, null);
			InitClient.findClosePlatform(center, 5, platform -> platformIds.put(key, platform.getId()));
		}
		final Long id = platformIds.get(key);
		if (id != null) {
			final Platform platform = MinecraftClientData.getInstance().platformIdMap.get(id.longValue());
			if (platform != null) consumer.accept(platform);
		}
	}

	private static void refreshDataCache() {
		final long revision = dataRevision.get();
		if (cachedRevision != revision) {
			snapshots.clear();
			platformIds.clear();
			cachedRevision = revision;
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

	static Identifier preview(String style, boolean apg, int direction, int width, int height) {
		final Style selected = styles.get(style);
		if (selected == null) return null;
		final String[] variants = apg ? new String[]{APG_ARROW, APG_ROUTE, APG_STATION_NAME, COLOR_STRIP} :
				new String[]{PSD_ARROW, PSD_ROUTE, COLOR_STRIP};
		for (String variant : variants) {
			final Display display = selected.pages.get(variant);
			if (display != null) return display.preview(variant, direction, width, height);
		}
		return null;
	}

	/** Resolve the preview canvas in framebuffer pixels, with a bounded size for large GUI scales. */
	static int[] previewSize(int logicalWidth, int logicalHeight, double pixelScale) {
		final double density = Math.min(Math.max(2, pixelScale), Math.min(1024D / logicalWidth, 256D / logicalHeight));
		return new int[]{Math.max(1, (int) Math.ceil(logicalWidth * density)), Math.max(1, (int) Math.ceil(logicalHeight * density))};
	}

	static UiRuntime.PreparedPage selectorPage() {
		return selectorPage;
	}

	static UiRuntime.PreparedPage settingsPage() {
		return settingsPage;
	}

	private PlatformUiSystem() {}
}
