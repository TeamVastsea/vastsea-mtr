package org.mtr.mod.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

public class UiCompilerTest {
	private static final String ENTRY = "example:ui/screen.mtrui";
	private static final String LABEL = "example:ui/label.mtrui";

	@Test
	public void reuseReloadAndRestore(@TempDir Path cache) throws Exception {
		final UiCompiler compiler = new UiCompiler(cache);
		final Map<String, String> sources = new HashMap<>();
		sources.put(ENTRY, "<UI params=\"route: Route, clock: Clock\"><Import name=\"Label\" source=\"./label.mtrui\"/>" +
				"<Let name=\"names\" value={route.name.raw.split('||')[0].split('|')}/>" +
				"<Let name=\"second: Boolean\" value={names.size() > 1 && clock.seconds % 6 >= 3}/>" +
				"<Rect color=\"#336699\"/><Label title={second ? names[1] : names[0]}/></UI>");
		sources.put(LABEL, "<UI params=\"title: String\"><String position=\"2 12\">{title}</String></UI>");
		final UiPage first = compiler.load(ENTRY, sources::get);
		final UiPage.Instance instance = first.new Instance();
		final Map<String, Object> data = new HashMap<>();
		data.put("route", Collections.singletonMap("name", UiDisplay.translate("甲|A||备注")));
		data.put("clock", Collections.singletonMap("seconds", 0L));
		final List<List<Object>> initial = instance.evaluate(data, 64, 24);
		assertEquals("甲", initial.get(1).get(4));
		assertEquals(0xFF336699, UiPage.paint(initial, 64, 24).getRGB(63, 23));
		data.put("clock", Collections.singletonMap("seconds", 1L));
		assertEquals(initial, instance.evaluate(data, 64, 24));
		data.put("clock", Collections.singletonMap("seconds", 3L));
		assertEquals("A", instance.evaluate(data, 64, 24).get(1).get(4));

		final UiPage same = compiler.load(ENTRY, sources::get);
		assertSame(first.files.get(ENTRY), same.files.get(ENTRY));
		assertSame(first.files.get(LABEL), same.files.get(LABEL));
		sources.put(LABEL, sources.get(LABEL).replace("{title}", "{title + '!'}"));
		final UiPage changed = compiler.load(ENTRY, sources::get);
		assertSame(first.files.get(ENTRY), changed.files.get(ENTRY));
		assertNotSame(first.files.get(LABEL), changed.files.get(LABEL));
		assertEquals("A!", changed.new Instance().evaluate(data, 64, 24).get(1).get(4));

		compiler.flush();
		final UiCompiler restarted = new UiCompiler(cache);
		final UiPage restored = restarted.load(ENTRY, sources::get);
		assertEquals(changed.export(), restored.export());
		final String bundle = changed.export();
		final UiPage standalone = restarted.load("example:ui/screen.ir.json", id -> bundle);
		assertEquals("A!", standalone.new Instance().evaluate(data, 64, 24).get(1).get(4));
		try (Stream<Path> paths = Files.list(cache)) {
			for (Path file : (Iterable<Path>) paths::iterator) Files.write(file, new byte[]{0});
		}
		assertEquals(bundle, new UiCompiler(cache).load(ENTRY, sources::get).export());
	}

	@Test
	public void loopsAndInvalidImports(@TempDir Path cache) throws Exception {
		final UiCompiler compiler = new UiCompiler(cache);
		final UiPage page = compiler.load(ENTRY, id -> "<UI params=\"stations: List<Station>\">" +
				"<For each=\"station\" index=\"i\" of={stations}><If test={i < 2}>" +
				"<String position={[i * 20, 12]}>{station.name.raw}</String></If></For></UI>");
		final List<?> stops = Arrays.asList(Collections.singletonMap("name", UiDisplay.translate("A")), Collections.singletonMap("name", UiDisplay.translate("B")));
		final List<List<Object>> result = page.new Instance().evaluate(Collections.singletonMap("stations", stops), 64, 24);
		assertEquals(2, result.size());
		assertEquals("B", result.get(1).get(4));
		assertEquals(20, result.get(1).get(1));
		assertThrows(IllegalArgumentException.class, () -> compiler.load(ENTRY, id -> "<UI><Import name=\"A\" source=\"./screen.mtrui\"/></UI>"));
		assertThrows(Exception.class, () -> compiler.load(ENTRY, id -> "<UI><String>{unknown}</String></UI>"));
	}
	@Test
	public void lexicalScopeAndAnnotations(@TempDir Path cache) throws Exception {
		final UiCompiler compiler = new UiCompiler(cache);
		final String[] invalid = {
				"<UI><String>{later}</String><Let name=\"later\" value={1}/></UI>",
				"<UI><Group><Let name=\"local\" value={1}/></Group><String>{local}</String></UI>",
				"<UI><Let name=\"number: Int\" value={'bad'}/></UI>",
				"<UI><Let name=\"name\" value={1}/><String>{name.split('|')}</String></UI>",
				"<UI params=\"route\"><String>{route.missing}</String></UI>",
				"<UI params=\"route\"><String>{route.name.raw + 1}</String></UI>",
				"<UI><String>{java.lang.System.exit(0)}</String></UI>",
				"<UI><If test={1}><Rect/></If></UI>"
		};
		for (String source : invalid) assertThrows(Exception.class, () -> compiler.load(ENTRY, id -> source), source);
		final UiPage page = compiler.load(ENTRY, id -> "<UI><Group><Let name=\"label: String\" value={'A'}/><String>{label}</String></Group>" +
				"<Group><Let name=\"label: Int\" value={2}/><String>{label}</String></Group></UI>");
		final List<List<Object>> commands = page.new Instance().evaluate(Collections.emptyMap(), 64, 24);
		assertEquals("A", commands.get(0).get(4));
		assertEquals("2", commands.get(1).get(4));
		final UiPage overflow = compiler.load(ENTRY, id -> "<UI><Let name=\"number: Int\" value={2147483648}/><String>{number}</String></UI>");
		assertThrows(IllegalArgumentException.class, () -> overflow.new Instance().evaluate(Collections.emptyMap(), 64, 24));
	}

	@Test
	public void recordsNullableAndInterpolation(@TempDir Path cache) throws Exception {
		final UiCompiler compiler = new UiCompiler(cache);
		final UiPage page = compiler.load(ENTRY, id -> "<UI params=\"route\"><Type name=\"LabelData\" fields=\"text: String, count: Int\"/>" +
				"<Let name=\"label: LabelData\" value={{'text': route.name.raw.split('|')[0], 'count': 2}}/>" +
				"<Let name=\"desc: String?\" value={route.name.description}/><String>前往 {label.text} ({label.count}) {desc != null ? desc : ''}</String></UI>");
		final Map<String, Object> snapshot = Collections.singletonMap("route", Collections.singletonMap("name", UiDisplay.translate("甲|A")));
		assertEquals("前往 甲 (2) ", page.new Instance().evaluate(snapshot, 64, 24).get(0).get(4));
		compiler.flush();
		final String bundle = page.export();
		assertEquals("前往 甲 (2) ", new UiCompiler(cache).load("example:ui/screen.ir.json", id -> bundle)
				.new Instance().evaluate(snapshot, 64, 24).get(0).get(4));
	}

	@Test
	public void dependenciesAndHiddenBranches(@TempDir Path cache) throws Exception {
		final UiCompiler compiler = new UiCompiler(cache);
		final UiPage page = compiler.load(ENTRY, id -> "<UI params=\"status, clock\"><Let name=\"visible\" value={clock.seconds % 6 >= 3}/>" +
				"<If test={visible}><String>{status.atStation}</String></If>" +
				"<Let name=\"number\" value={10}/><String>{[1, 2].map(number, number * 2).size()}</String></UI>");
		assertEquals(new TreeSet<>(Arrays.asList("clock.seconds", "status.atStation")), page.dependencies);
		final Map<String, Object> snapshot = new HashMap<>();
		snapshot.put("clock", Collections.singletonMap("seconds", 0L));
		snapshot.put("status", Collections.singletonMap("atStation", false));
		final UiPage.Instance instance = page.new Instance();
		assertEquals(1, instance.evaluate(snapshot, 64, 24).size());
		snapshot.put("clock", Collections.singletonMap("seconds", 3L));
		assertEquals("false", instance.evaluate(snapshot, 64, 24).get(0).get(4));
		snapshot.put("clock", Collections.singletonMap("seconds", 0L));
		assertEquals(1, instance.evaluate(snapshot, 64, 24).size());
		snapshot.put("status", Collections.singletonMap("atStation", true));
		snapshot.put("clock", Collections.singletonMap("seconds", 9L));
		assertEquals("true", instance.evaluate(snapshot, 64, 24).get(0).get(4));
	}

	@Test
	public void checkedImportsAndExternalIr(@TempDir Path cache) throws Exception {
		final UiCompiler compiler = new UiCompiler(cache);
		final Map<String, String> sources = new HashMap<>();
		sources.put(LABEL, "<UI params=\"title: String\"><String>{title}</String></UI>");
		sources.put(ENTRY, "<UI><Import name=\"Label\" source=\"./label.mtrui\"/><Label title={1}/></UI>");
		assertThrows(IllegalArgumentException.class, () -> compiler.load(ENTRY, sources::get));
		sources.put(ENTRY, "<UI><Import name=\"Label\" source=\"./label.mtrui\"/><Label/></UI>");
		assertThrows(IllegalArgumentException.class, () -> compiler.load(ENTRY, sources::get));
		sources.put(ENTRY, "<UI><String>{'a|b|'.split('|').map(x, x.upperAscii()).join(' / ')}</String></UI>");
		final UiPage page = compiler.load(ENTRY, sources::get);
		assertEquals("A / B / ", page.new Instance().evaluate(Collections.emptyMap(), 64, 24).get(0).get(4));
		final org.mtr.libraries.com.google.gson.JsonObject bundle = org.mtr.libraries.com.google.gson.JsonParser.parseString(page.export()).getAsJsonObject();
		final org.mtr.libraries.com.google.gson.JsonObject component = bundle.getAsJsonObject("files").getAsJsonObject(ENTRY);
		component.addProperty("template", "<UI><String>" + UiComponent.MARK + "99</String></UI>");
		assertThrows(Exception.class, () -> compiler.load("example:ui/screen.ir.json", id -> bundle.toString()));
		bundle.addProperty("version", "unknown");
		assertThrows(Exception.class, () -> compiler.load("example:ui/screen.ir.json", id -> bundle.toString()));
	}

	@Test
	void normalizedDefinitionsAndSharedRaster(@TempDir Path cache) throws Exception {
		final UiCompiler compiler = new UiCompiler(cache);
		final UiPage first = compiler.load("sample:one.mtrui", id -> "<UI><Rect color={'#123456'} size={[16, 12]}/></UI>");
		final UiPage second = compiler.load("sample:two.mtrui", id -> "<UI>\n<!-- same --> <Rect size={[16,12]} color={'#123456'}/>\n</UI>");
		assertSame(first.files.get(first.entry), second.files.get(second.entry));
		final List<List<Object>> commands = first.new Instance().evaluate(Collections.emptyMap(), 16, 12);
		final UiTexturePool.Key key = new UiTexturePool.Key(1, 16, 12, commands);
		assertSame(UiTexturePool.paint(key), UiTexturePool.paint(new UiTexturePool.Key(1, 16, 12,
				second.new Instance().evaluate(Collections.emptyMap(), 16, 12))));
		assertNotSame(UiTexturePool.paint(key), UiTexturePool.paint(new UiTexturePool.Key(2, 16, 12, commands)));
		UiTexturePool.clearRaster();
	}

	@Test
	void layoutClipAndImage(@TempDir Path cache) throws Exception {
		final UiCompiler compiler = new UiCompiler(cache);
		final UiPage page = compiler.load(ENTRY, id -> "<UI params='clock'><Row gap='2' itemSize='6' size='32 8'>" +
				"<Rect color='#ff0000'/><If test={clock.seconds == 0}><Rect color='#00ff00'/></If>" +
				"<Image source='./dot.png'/></Row><Column position='0 8' size='8 8' itemSize='3' gap='1'>" +
				"<Rect color='white'/><Rect color='#123456'/></Column>" +
				"<Clip position='20 8' size='4 4'><Rect position='-2 -2' size='12 12' color='#abcdef'/></Clip></UI>");
		final java.awt.image.BufferedImage pixel = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		pixel.setRGB(0, 0, 0xFF0000FF);
		final java.io.ByteArrayOutputStream encoded = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(pixel, "png", encoded);
		page.loadAssets(new UiAssets((id, consumer) -> consumer.accept(new java.io.ByteArrayInputStream(encoded.toByteArray()))));
		final List<List<Object>> commands = page.new Instance().evaluate(Collections.singletonMap("clock", Collections.singletonMap("seconds", 0L)), 32, 16);
		final java.awt.image.BufferedImage image = UiPage.paint(commands, 32, 16);
		assertEquals(0xFFFF0000, image.getRGB(0, 0));
		assertEquals(0xFF00FF00, image.getRGB(8, 0));
		assertEquals(0xFF0000FF, image.getRGB(16, 0));
		assertEquals(0xFFFFFFFF, image.getRGB(0, 8));
		assertEquals(0xFF123456, image.getRGB(0, 12));
		assertEquals(0xFFABCDEF, image.getRGB(20, 8));
		assertEquals(0, image.getRGB(24, 8));
	}

	@Test
	void demoCompilesAndRenders(@TempDir Path cache) throws Exception {
		Path root = java.nio.file.Paths.get("").toAbsolutePath();
		while (root != null && !Files.isDirectory(root.resolve("docs/examples/vehicle-lcd"))) root = root.getParent();
		assertNotNull(root);
		final Path repo = root;
		final Path example = root.resolve("docs/examples/vehicle-lcd/assets");
		final UiCompiler compiler = new UiCompiler(cache);
		final UiPage page = compiler.load("vastsea_lcd:ui/door.mtrui", id -> {
			try {
				return new String(Files.readAllBytes(example.resolve(id.replace(':', '/'))), java.nio.charset.StandardCharsets.UTF_8);
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		});
		page.loadAssets(new UiAssets((id, consumer) -> {
			try (java.io.InputStream input = Files.newInputStream(repo.resolve("mtr/fabric/src/main/resources/assets").resolve(id.replace(':', '/')))) {
				consumer.accept(input);
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		}));
		final Map<String, Object> route = new HashMap<>();
		route.put("name", UiDisplay.translate("一號線|Line 1"));
		route.put("terminal", UiDisplay.translate("終點|Terminus"));
		route.put("currentStation", UiDisplay.translate("本站|Current"));
		route.put("nextStation", UiDisplay.translate("下一站|Next"));
		route.put("nextIndex", 1L);
		route.put("color", "#336699");
		final Map<String, Object> transfer = new HashMap<>();
		transfer.put("name", UiDisplay.translate("二號線|Line 2"));
		transfer.put("color", "#884422");
		route.put("interchanges", Collections.singletonList(transfer));
		final Map<String, Object> status = new HashMap<>();
		status.put("atStation", true);
		status.put("doorsOpen", true);
		status.put("doorLeftOpen", true);
		status.put("doorRightOpen", false);
		final Map<String, Object> clock = new HashMap<>();
		clock.put("seconds", 0L);
		clock.put("millis", 0L);
		final Map<String, Object> data = new HashMap<>();
		data.put("route", route);
		data.put("status", status);
		data.put("clock", clock);
		data.put("stations", Arrays.asList(Collections.singletonMap("name", UiDisplay.translate("本站|Current")), Collections.singletonMap("name", UiDisplay.translate("下一站|Next"))));
		final UiPage.Instance instance = page.new Instance();
		final List<List<Object>> commands = instance.evaluate(data, 1200, 300);
		assertEquals(0xFF336699, UiPage.paint(commands, 1200, 300).getRGB(0, 0));
		clock.put("millis", 60L);
		assertEquals(commands, instance.evaluate(data, 1200, 300));
		clock.put("millis", 500L);
		assertNotEquals(commands, instance.evaluate(data, 1200, 300));
	}

	@Test
	void ver3000NestedRecordListsRender(@TempDir Path cache) throws Exception {
		Path root = java.nio.file.Paths.get("").toAbsolutePath();
		while (root != null && !Files.isDirectory(root.resolve("docs/examples/ver3000-lcd"))) root = root.getParent();
		assertNotNull(root);
		final Path repo = root;
		final UiCompiler compiler = new UiCompiler(cache);
		final UiPage page = compiler.load("vastsea_ver3000:ui/screen.mtrui", id -> {
			try {
				return new String(Files.readAllBytes(repo.resolve("docs/examples/ver3000-lcd/ui").resolve(id.substring(id.lastIndexOf('/') + 1))),
						java.nio.charset.StandardCharsets.UTF_8);
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		});
		// The VER3000 ZIP is supplied locally; exercise the templates with the bundled MTR font.
		page.loadAssets(new UiAssets((id, consumer) -> {
			try (java.io.InputStream input = Files.newInputStream(repo.resolve("mtr/fabric/src/main/resources/assets/mtr/font/noto-sans-semibold.ttf"))) {
				consumer.accept(input);
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		}));
		final Map<String, Object> route = new HashMap<>();
		route.put("id", 1L);
		route.put("name", UiDisplay.translate("一號線|Line 1"));
		route.put("terminal", UiDisplay.translate("終點|Terminus"));
		route.put("currentStation", UiDisplay.translate("本站|Current"));
		route.put("nextStation", UiDisplay.translate("下一站|Next"));
		route.put("stationCount", 6L);
		route.put("nextIndex", 1L);
		route.put("color", "#336699");
		route.put("interchanges", Collections.emptyList());
		route.put("etas", Arrays.asList(0L, 1L, 2L, 3L, 4L, 5L));
		route.put("exits", Collections.emptyList());
		final List<Object> stations = new ArrayList<>();
		for (long i = 0; i < 6; i++) {
			final Map<String, Object> station = new HashMap<>();
			station.put("id", i);
			station.put("name", UiDisplay.translate("站 " + i + "|Station " + i));
			final Map<String, Object> interchange = new HashMap<>();
			interchange.put("name", UiDisplay.translate("中央綫|Chung Yang Line||ZY"));
			interchange.put("color", "#ff8000");
			interchange.put("station", station.get("name"));
			station.put("interchanges", i == 1 ? Collections.singletonList(interchange) : Collections.emptyList());
			stations.add(station);
		}
		final Map<String, Object> status = new HashMap<>();
		status.put("atStation", false);
		status.put("doorsOpen", false);
		status.put("doorLeftOpen", false);
		status.put("doorRightOpen", false);
		status.put("speed", 0D);
		status.put("direction", 1L);
		status.put("onRoute", true);
		status.put("stationMillis", 0L);
		final Map<String, Object> clock = new HashMap<>();
		clock.put("seconds", 0L);
		clock.put("millis", 0L);
		final Map<String, Object> data = new HashMap<>();
		data.put("route", route);
		data.put("stations", stations);
		data.put("status", status);
		data.put("clock", clock);
		final UiPage.Instance instance = page.new Instance();
		final List<List<Object>> fullMap = instance.evaluate(data, 2726, 240);
		assertTrue(fullMap.stream().anyMatch(command -> command.size() > 4 && "String".equals(command.get(0)) && "ZY".equals(command.get(4))));
		final java.awt.image.BufferedImage rendered = UiPage.paint(fullMap, 2726, 240);
		assertEquals(0xFF333333, rendered.getRGB(0, 0));
		assertEquals(0xFF333333, rendered.getRGB(1363, 0));
		assertEquals(0xFFF2F4F7, rendered.getRGB(300, 0));
		assertEquals(0xFFF2F4F7, rendered.getRGB(1663, 0));
		for (long seconds : new long[] {10, 20, 25}) {
			clock.put("seconds", seconds);
			final List<List<Object>> commands = instance.evaluate(data, 2726, 240);
			assertNotEquals(fullMap, commands);
			assertTrue(commands.stream().anyMatch(command -> command.size() > 4 && "String".equals(command.get(0)) && "ZY".equals(command.get(4))));
		}
		clock.put("seconds", 25L);
		final List<List<Object>> smallEnglish = instance.evaluate(data, 2726, 240);
		assertNotEquals(fullMap, smallEnglish);
		status.put("atStation", true);
		status.put("doorsOpen", true);
		for (long millis : new long[] {0, 5000}) {
			status.put("stationMillis", millis);
			assertTrue(instance.evaluate(data, 2726, 240).stream().anyMatch(command -> command.size() > 4 && "String".equals(command.get(0)) && "ZY".equals(command.get(4))));
		}
		final java.awt.image.BufferedImage arrival = UiPage.paint(instance.evaluate(data, 2726, 240), 2726, 240);
		assertEquals(0xFFF2F4F7, arrival.getRGB(0, 0));
		assertEquals(0xFF333333, arrival.getRGB(0, 239));
		assertEquals(0xFF336699, arrival.getRGB(80, 20));
		assertEquals(0xFFFFFFFF, arrival.getRGB(80, 96));
	}

	@Test
	void dirtyRasterMatchesFullFrame(@TempDir Path cache) throws Exception {
		final UiCompiler compiler = new UiCompiler(cache);
		final UiPage page = compiler.load(ENTRY, id -> "<UI params='clock'><Rect color='#112233'/>" +
				"<Rect position={[10 + clock.seconds * 10, 20, 35, 15]} color='#ff8800' radius='4'/>" +
				"<Clip position='70 20' size='70 45'><Group rotate='-22'><String position='8 28' fontSize='20' maxWidth='45' align='center' color='white'>{clock.seconds == 0 ? 'Long text' : '短'}</String></Group></Clip>" +
				"<Rect position='22 24' size='6 8' color='#00ff00'/><If test={clock.seconds > 0}><Rect position='125 30' size='8 9' color='white'/></If></UI>");
		final UiPage.Instance instance = page.new Instance();
		final List<List<Object>> first = instance.evaluate(Collections.singletonMap("clock", Collections.singletonMap("seconds", 0L)), 320, 180);
		final List<List<Object>> second = instance.evaluate(Collections.singletonMap("clock", Collections.singletonMap("seconds", 1L)), 320, 180);
		final java.awt.Rectangle dirty = UiDirtyRegion.between(first, second, 320, 180);
		assertTrue((long) dirty.width * dirty.height < 320L * 180);
		final java.awt.image.BufferedImage initial = UiPage.paint(first, 320, 180);
		final java.awt.image.BufferedImage partial = UiPage.paint(second, 320, 180, initial, dirty);
		final java.awt.image.BufferedImage expected = UiPage.paint(second, 320, 180);
		assertArrayEquals(expected.getRGB(0,0,320,180,null,0,320), partial.getRGB(0,0,320,180,null,0,320));
		assertEquals(0xFFFF8800, initial.getRGB(15, 27));
		assertTrue(UiDirtyRegion.between(second, second, 320, 180).isEmpty());
		final UiTexturePool.Key base = new UiTexturePool.Key(7,320,180,first);
		final UiTexturePool.Key next = new UiTexturePool.Key(7,320,180,second);
		UiTexturePool.paint(base);
		final UiTexturePool.Raster updated = UiTexturePool.paint(next, base);
		assertEquals(dirty, updated.dirty);
		assertArrayEquals(expected.getRGB(0,0,320,180,null,0,320), updated.image.getRGB(0,0,320,180,null,0,320));
		UiTexturePool.clearRaster();
	}

}
