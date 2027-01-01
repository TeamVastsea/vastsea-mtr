package org.mtr.mod.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mtr.core.data.SimplifiedRoute;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.TransportMode;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.core.data.SimplifiedRoutePlatform;
import org.mtr.core.serializer.JsonReader;
import org.mtr.libraries.com.google.gson.JsonParser;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectIntImmutablePair;
import org.mtr.mod.client.RouteMapLayout;
import org.mtr.mod.client.RouteMapGenerator;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.block.PlatformDoorSettings;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class PlatformDoorUiTest {
	private static UiPage load(UiCompiler compiler, String name, UiAssets assets) throws Exception {
		final UiPage page = compiler.load("mtr:ui/platform_door/" + name + ".mtrui", id -> {
			try (InputStream input = resource(id)) {
				return new String(input.readAllBytes(), StandardCharsets.UTF_8);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
		page.loadAssets(assets);
		return page;
	}

	private static InputStream resource(String id) {
		return Objects.requireNonNull(PlatformDoorUiTest.class.getClassLoader().getResourceAsStream("assets/" + id.replace(':', '/')), id);
	}

	private static UiAssets assets() {
		return new UiAssets((id, consumer) -> {
			try (InputStream input = resource(id)) {
				consumer.accept(input);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
	}

	@Test
	void builtInPagesRenderAndSettingsHitRegionsWork() throws Exception {
		final UiCompiler compiler = new UiCompiler(null);
		final UiAssets assets = assets();
		final Map<String, Object> platform = new HashMap<>();
		platform.put("id", 1L);
		platform.put("variant", "psd_arrow");
		platform.put("number", "2");
		platform.put("name", UiInputs.translate("中央|Central"));
		platform.put("namePrimary", "中央");
		platform.put("nameSecondary", "Central");
		platform.put("destination", UiInputs.translate("往終點|To Terminus"));
		platform.put("destinationPrimary", "往終點");
		platform.put("destinationSecondary", "To Terminus");
		platform.put("colors", Arrays.asList("#336699", "#992244"));
		platform.put("routes", Collections.emptyList());
		platform.put("segments", Collections.singletonList(Map.of("color", "#336699", "points", Arrays.asList(Arrays.asList(20L, 60L), Arrays.asList(300L, 60L), Arrays.asList(300L, 68L), Arrays.asList(20L, 68L)))));
		platform.put("nodes", Collections.singletonList(Map.ofEntries(
				Map.entry("x", 160L), Map.entry("y", 64L), Map.entry("markerHeight", 8L), Map.entry("labelY", 90L), Map.entry("below", true),
				Map.entry("current", false), Map.entry("passed", false), Map.entry("primary", "中央"), Map.entry("secondary", "Central"),
				Map.entry("transfer", "Line 2"), Map.entry("transferColors", Collections.singletonList("#992244")))));
		platform.put("fontSize", 18L);
		platform.put("labelWidth", 80L);
		platform.put("width", 320L);
		platform.put("height", 128L);
		platform.put("transparent", true);
		platform.put("direction", 3L);
		platform.put("arrowLeft", true);
		platform.put("arrowRight", true);
		platform.put("terminating", false);
		for (String name : Arrays.asList("arrow", "route", "station_name", "color_strip")) {
			final UiPage page = load(compiler, name, assets);
			page.validateHostInputs(input -> input.equals("platform") ? "PlatformDisplay" : null);
			final List<List<Object>> commands = page.new Instance().evaluate(Collections.singletonMap("platform", platform), 320, 128);
			assertFalse(commands.isEmpty(), name);
			final BufferedImage image = UiPage.paint(commands, 320, 128);
			assertEquals(320, image.getWidth());
		}

		final UiPage settings = load(compiler, "settings", assets);
		settings.validateHostInputs(input -> input.equals("settings") ? "PlatformSettings" : null);
		final Map<String, Object> data = new HashMap<>();
		data.put("apg", false);
		data.put("title", "PSD display settings");
		data.put("style", "Default");
		data.put("styleId", "mtr:default");
		data.put("index", 1L);
		data.put("count", 2L);
		data.put("direction", 2L);
		data.put("styleLabel", "Display style");
		data.put("directionLabel", "Arrow direction");
		data.put("platformLabel", "Platform");
		data.put("routeLabel", "Routes");
		data.put("platformSelection", "Automatic");
		data.put("routeSelection", "All routes");
		data.put("choices", Arrays.asList("None", "Left", "Right", "Both"));
		data.put("saveLabel", "Apply");
		data.put("cancelLabel", "Cancel");
		data.put("hover", "choose_style");
		data.put("chooseLabel", "Choose");
		final UiPage.Instance instance = settings.new Instance();
		final List<List<Object>> commands = instance.evaluate(Collections.singletonMap("settings", data), 320, 230);
		assertEquals("choose_style", UiHitTest.action(commands, 120, 50, 320, 230));
		assertEquals("choose_style", UiHitTest.action(commands, 277, 50, 320, 230));
		assertEquals("right", UiHitTest.action(commands, 200, 102, 320, 230));
		assertEquals("choose_platform", UiHitTest.action(commands, 277, 140, 320, 230));
		assertEquals("choose_routes", UiHitTest.action(commands, 277, 180, 320, 230));
		assertEquals("save", UiHitTest.action(commands, 234, 214, 320, 230));
		assertNull(UiHitTest.action(commands, 10, 10, 320, 230));
		assertTrue(commands.stream().anyMatch(UiNativeText::isNative));
		assertTrue(commands.stream().anyMatch(command -> command.get(0).equals("Image") && command.size() >= 10));
		final BufferedImage original = UiPage.paint(commands, 320, 230);
		data.put("direction", 1L);
		final List<List<Object>> updated = instance.evaluate(Collections.singletonMap("settings", data), 320, 230);
		final BufferedImage partial = UiPage.paint(updated, 320, 230, original, UiDirtyRegion.between(commands, updated, 320, 230));
		assertArrayEquals(UiPage.paint(updated, 320, 230).getRGB(0, 0, 320, 230, null, 0, 320), partial.getRGB(0, 0, 320, 230, null, 0, 320));
	}

	@Test
	void stylePickerSearchScrollPreviewAndActions() throws Exception {
		final Map<String, String> styles = new LinkedHashMap<>();
		styles.put(PlatformDoorSettings.DEFAULT_STYLE, "Default");
		styles.put("test:blue", "Blue Platform");
		for (int i = 0; i < 12; i++) styles.put("test:line_" + i, "Line " + i);

		final PlatformStyleList filtered = new PlatformStyleList(styles, "BLUE", "Built-in", "Resource packs");
		final List<Map<String, Object>> rows = filtered.rows(0, "mtr:default");
		assertEquals(2, rows.size());
		assertEquals("test:blue", rows.get(1).get("id"));
		assertEquals(2, new PlatformStyleList(styles, "test:blue", "Built-in", "Resource packs").rows(0, "mtr:default").size());
		assertTrue(new PlatformStyleList(styles, "no matches", "Built-in", "Resource packs").rows(0, "mtr:default").isEmpty());

		final PlatformStyleList all = new PlatformStyleList(styles, "", "Built-in", "Resource packs");
		assertTrue(all.maxScroll() > 0);
		assertEquals(all.maxScroll(), all.clamp(999));
		assertEquals(0, all.clamp(-5));
		assertFalse(all.rows(all.maxScroll(), "mtr:default").isEmpty());

		final UiCompiler compiler = new UiCompiler(null);
		final UiAssets assets = assets();
		final UiPage selector = load(compiler, "style_selector", assets);
		selector.validateHostInputs(input -> input.equals("selection") ? "PlatformStyleSelection" : null);
		final Map<String, Object> selection = new HashMap<>();
		selection.put("title", "Display styles");
		selection.put("current", "Default");
		selection.put("rows", all.rows(0, "mtr:default"));
		selection.put("hover", "");
		selection.put("chooseLabel", "Choose");
		selection.put("selectedLabel", "Selected");
		selection.put("emptyLabel", "No matching styles");
		selection.put("backLabel", "Back");
		selection.put("searchLabel", "Search styles…");
		selection.put("scroll", 0L);
		selection.put("maxScroll", (long) all.maxScroll());
		final List<List<Object>> commands = selector.new Instance().evaluate(Collections.singletonMap("selection", selection), 360, 238);
		assertEquals("preview:mtr:default", UiHitTest.action(commands, 40, 84, 360, 238));
		assertNull(UiHitTest.action(commands, 290, 84, 360, 238));
		assertEquals("choose:test:blue", UiHitTest.action(commands, 290, 128, 360, 238));
		assertEquals("scroll_down", UiHitTest.action(commands, 340, 190, 360, 238));
		assertEquals("back", UiHitTest.action(commands, 180, 220, 360, 238));
		assertEquals(360, UiPage.paint(commands, 360, 238).getWidth());

		assertEquals(PlatformUiSystem.PSD_ARROW, PlatformDoorSettings.DisplayType.ARROW.variant(false));
		assertEquals(PlatformUiSystem.PSD_ROUTE, PlatformDoorSettings.DisplayType.ROUTE.variant(false));
		assertEquals(PlatformUiSystem.APG_ARROW, PlatformDoorSettings.DisplayType.ARROW.variant(true));
		assertEquals(PlatformUiSystem.APG_ROUTE, PlatformDoorSettings.DisplayType.ROUTE.variant(true));
		for (String variant : Arrays.asList(PlatformDoorSettings.DisplayType.ARROW.variant(false), PlatformDoorSettings.DisplayType.ROUTE.variant(false),
				PlatformDoorSettings.DisplayType.ROUTE.variant(true), "apg_station_name", PlatformDoorSettings.DisplayType.NONE.variant(false))) {
			final String page = variant.endsWith("arrow") ? "arrow" : variant.endsWith("route") ? "route" : variant.equals("color_strip") ? "color_strip" : "station_name";
			final UiPage preview = load(compiler, page, assets);
			final List<List<Object>> previewCommands = preview.new Instance().evaluate(Collections.singletonMap("platform", PlatformUiData.preview(variant, 2, 144, 40)), 144, 40);
			assertFalse(previewCommands.isEmpty(), variant);
			if (variant.endsWith("route")) {
				assertTrue(previewCommands.stream().anyMatch(command -> command.get(0).equals("String") && command.get(4).equals("中央")), variant);
			}
			assertEquals(144, UiPage.paint(previewCommands, 144, 40).getWidth());
		}
	}

	@Test
	void defaultRouteMarkerKeepsOriginalPsdTransparency() throws Exception {
		final Map<String, Object> platform = new HashMap<>(PlatformUiData.preview("psd_route", 2, 320, 128));
		final UiPage page = load(new UiCompiler(null), "route", assets());
		final BufferedImage image = UiPage.paint(page.new Instance().evaluate(Collections.singletonMap("platform", platform), 320, 128), 320, 128);
		assertEquals(0, image.getRGB(40, 64) >>> 24);
		platform.put("transparent", false);
		final BufferedImage opaque = UiPage.paint(page.new Instance().evaluate(Collections.singletonMap("platform", platform), 320, 128), 320, 128);
		assertEquals(0xffffffff, opaque.getRGB(40, 64));
	}

	@Test
	void thumbnailsPreserveWorldTextureAspect() throws Exception {
		assertArrayEquals(new float[]{74, 9.25F}, PlatformUiSystem.fitPreview(1024, 128, 74, 20), .0001F);
		assertArrayEquals(new float[]{40, 20}, PlatformUiSystem.fitPreview(256, 128, 74, 20), .0001F);
		final int[] size = {1024, 128};
		final UiPage arrow = load(new UiCompiler(null), "arrow", assets());
		final List<List<Object>> commands = arrow.new Instance().evaluate(Collections.singletonMap("platform",
				PlatformUiData.preview("psd_arrow", 0, size[0], size[1])), size[0], size[1]);
		assertTrue(commands.stream().anyMatch(command -> command.get(0).equals("String") && command.get(4).equals("往終點") &&
				Integer.parseInt(command.get(5).toString()) == size[1] / 2 * 3 / 5));
		assertEquals(size[0], UiPage.paint(commands, size[0], size[1]).getWidth());
	}

	@Test
	void hitRegionsRespectClipAndRotation() throws Exception {
		final UiPage page = new UiCompiler(null).load("mtr:ui/hit.mtrui", id -> "<UI><Clip size='10 10'><Group rotate='90' position='10 0'><Hit size='20 20' action='test'/></Group></Clip></UI>");
		final List<List<Object>> commands = page.new Instance().evaluate(Collections.emptyMap(), 30, 30);
		assertEquals("test", UiHitTest.action(commands, 5, 5, 30, 30));
		assertNull(UiHitTest.action(commands, 5, 15, 30, 30));
	}
	@Test
	void registeredStyleUsesSharedReloadAndFallsBackPerVariant(@TempDir Path cache) throws Exception {
		Path root = Paths.get("").toAbsolutePath();
		while (root != null && !Files.isDirectory(root.resolve("docs/examples/platform-door-ui"))) root = root.getParent();
		assertNotNull(root);
		final Path example = root.resolve("docs/examples/platform-door-ui/assets");
		final UiRuntime.Reload reload = new UiRuntime.Reload(() -> cache, id -> {
			try {
				if (id.startsWith("vastsea_platform:")) return Files.readString(example.resolve(id.replace(':', '/')));
				try (InputStream input = resource(id)) {
					return new String(input.readAllBytes(), StandardCharsets.UTF_8);
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}, PlatformDoorUiTest::assets);
		final PlatformUiSystem.Reload platform = new PlatformUiSystem.Reload(reload);
		platform.collect(JsonParser.parseString(Files.readString(example.resolve("mtr/mtr_custom_resources.json"))).getAsJsonObject());
		reload.finish().get(20, TimeUnit.SECONDS);
		assertNotNull(PlatformUiSystem.settingsPage());
		assertNotNull(PlatformUiSystem.selectorPage());
		assertEquals("Blue platform signs", PlatformUiSystem.availableStyles(false).get("vastsea_platform:blue"));
		assertTrue(PlatformUiSystem.hasDisplay("vastsea_platform:blue", PlatformUiSystem.PSD_ARROW));
		assertTrue(PlatformUiSystem.hasDisplay("vastsea_platform:blue", PlatformUiSystem.APG_STATION_NAME));
		assertTrue(PlatformUiSystem.hasDisplay("missing:pack", PlatformUiSystem.PSD_ROUTE));
		assertTrue(PlatformUiSystem.hasDisplay(PlatformDoorSettings.DEFAULT_STYLE, PlatformUiSystem.COLOR_STRIP));
		assertFalse(PlatformUiSystem.hasDisplay("vastsea_platform:blue", "unsupported"));
		assertFalse(PlatformDoorSettings.isStyleId("../invalid"));
	}

	@Test
	void routeLayoutSharesCommonStationsAndReversesBranches() {
		final SimplifiedRoute first = route(1, 0x336699, 1, 2, 3, 5);
		final SimplifiedRoute second = route(2, 0x992244, 1, 2, 4, 5);
		final ObjectArrayList<ObjectIntImmutablePair<SimplifiedRoute>> routes = new ObjectArrayList<>();
		routes.add(new ObjectIntImmutablePair<>(first, 1));
		routes.add(new ObjectIntImmutablePair<>(second, 1));
		final RouteMapLayout normal = new RouteMapLayout(routes, false);
		final RouteMapLayout reverse = new RouteMapLayout(routes, true);
		assertTrue(normal.positions.get(0).get(0).isCommon);
		assertFalse(normal.positions.get(0).get(1).isCommon);
		assertTrue(normal.positions.get(0).get(2).isCommon);
		assertEquals(normal.positions.get(0).get(2).x, normal.positions.get(1).get(2).x);
		assertEquals(-normal.positions.get(0).get(1).x, reverse.positions.get(0).get(1).x);
		assertNotEquals(normal.positions.get(0).get(1).y, normal.positions.get(1).get(1).y);
	}

	@Test
	void selectedRoutesFilterSharedPlatformAndTerminatingColors() {
		final MinecraftClientData data = MinecraftClientData.getInstance();
		final ObjectArrayList<SimplifiedRoute> original = new ObjectArrayList<>(data.simplifiedRoutes);
		final SimplifiedRoute first = route(10, 0x336699, 1, 2, 3);
		final SimplifiedRoute second = route(20, 0x992244, 1, 2, 4);
		final SimplifiedRoute terminating = route(30, 0x229944, 5, 2);
		try {
			data.simplifiedRoutes.clear();
			data.simplifiedRoutes.addAll(Arrays.asList(first, second, terminating));
			final List<Long> displayed = new ArrayList<>();
			assertEquals(Arrays.asList(0x336699, 0x992244), RouteMapGenerator.getRouteStream(2, Collections.emptySet(), (route, index) -> displayed.add(route.getId())));
			assertEquals(Arrays.asList(10L, 20L), displayed);
			displayed.clear();
			assertEquals(Collections.singletonList(0x992244), RouteMapGenerator.getRouteStream(2, Collections.singleton(20L), (route, index) -> displayed.add(route.getId())));
			assertEquals(Collections.singletonList(20L), displayed);
			displayed.clear();
			assertEquals(Collections.singletonList(0x229944), RouteMapGenerator.getRouteStream(2, Collections.singleton(30L), (route, index) -> displayed.add(route.getId())));
			assertTrue(displayed.isEmpty());
			assertTrue(RouteMapGenerator.getRouteStream(3, Collections.singleton(20L), (route, index) -> fail("Unexpected route")).isEmpty());
		} finally {
			data.simplifiedRoutes.clear();
			data.simplifiedRoutes.addAll(original);
		}
	}

	@Test
	void nearbyPlatformMissIsRetriedAfterClientDataArrives() {
		final MinecraftClientData data = MinecraftClientData.getInstance();
		final BlockPos center = new BlockPos(12000, 64, 12000);
		final Platform platform = new Platform(new Position(12000, 64, 12000), new Position(12004, 64, 12000), TransportMode.TRAIN, data);
		final List<Platform> found = new ArrayList<>();
		PlatformUiSystem.findPlatform(center, 0, found::add);
		assertTrue(found.isEmpty());
		try {
			// Simulate data becoming available without a revision change.
			final long revision = data.getDataRevision();
			data.platforms.add(platform);
			data.platformIdMap.put(platform.getId(), platform);
			assertEquals(revision, data.getDataRevision());
			PlatformUiSystem.findPlatform(center, 0, found::add);
			assertEquals(Collections.singletonList(platform), found);

			// The cached ID can also disappear without a revision change.
			data.platforms.remove(platform);
			data.platformIdMap.remove(platform.getId());
			found.clear();
			PlatformUiSystem.findPlatform(center, 0, found::add);
			assertTrue(found.isEmpty());
			data.platforms.add(platform);
			data.platformIdMap.put(platform.getId(), platform);
			PlatformUiSystem.findPlatform(center, 0, found::add);
			assertEquals(Collections.singletonList(platform), found);
		} finally {
			data.platforms.remove(platform);
			data.platformIdMap.remove(platform.getId());
			data.sync();
		}
		found.clear();
		PlatformUiSystem.findPlatform(center, 0, found::add);
		assertTrue(found.isEmpty());
	}

	private static SimplifiedRoute route(long id, int color, long... stations) {
		final SimplifiedRoute route = new SimplifiedRoute(new JsonReader(JsonParser.parseString("{\"id\":" + id + ",\"name\":\"Line\",\"color\":" + color + "}")));
		for (long station : stations) route.getPlatforms().add(new SimplifiedRoutePlatform(station, station, "Terminus", "Station " + station));
		return route;
	}

}
