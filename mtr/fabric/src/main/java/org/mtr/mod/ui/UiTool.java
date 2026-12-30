package org.mtr.mod.ui;

import org.mtr.libraries.com.google.gson.*;
import org.mtr.libraries.ui.dev.cel.common.values.NullValue;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Headless entry point used by the editor and repeatable compile/raster benchmarks. */
public final class UiTool {
	private UiTool() {}

	public static void main(String[] args) throws Exception {
		if (args.length == 1 && args[0].equals("serve")) {
			final UiCompiler compiler = new UiCompiler(null);
			final PreviewCache previews = new PreviewCache();
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
				String line;
				while ((line = reader.readLine()) != null) {
					try {
						System.out.println(execute(JsonParser.parseString(line).getAsJsonObject(), compiler, previews));
					} catch (Exception e) {
						System.out.println(error(new JsonObject(), e));
					}
				}
			}
			return;
		}
		if (args.length != 1) throw new IllegalArgumentException("Expected: request.json or serve");
		final JsonObject request = JsonParser.parseString(new String(Files.readAllBytes(Paths.get(args[0])), StandardCharsets.UTF_8)).getAsJsonObject();
		final JsonObject result = execute(request, null, null);
		System.out.println(result);
		if (!result.get("ok").getAsBoolean()) System.exit(1);
	}

	private static JsonObject execute(JsonObject request, UiCompiler shared, PreviewCache previews) {
		final JsonObject result = new JsonObject();
		if (request.has("id")) result.add("id", request.get("id"));
		try (Resources resources = new Resources(request)) {
			final String entry = request.get("entry").getAsString();
			final String action = request.get("action").getAsString();
			if ("benchmark".equals(action)) {
				result.add("benchmark", benchmark(request, resources, entry));
			} else {
				final UiCompiler compiler = shared == null ? new UiCompiler(null) : shared;
				if ("preview".equals(action)) {
					final int width = dimension(request, "width"), height = dimension(request, "height");
					if (width * height > 4194304) throw new IllegalArgumentException("Preview canvas too large");
					final PreviewFrame frame;
					final boolean cached = previews != null && request.has("previewSession") && request.has("previewRevision") && !request.has("output");
					if (cached) {
						frame = previews.frame(request, entry, width, height, compiler, resources);
					} else {
						final UiPage page = compiler.load(entry, resources::readText);
						page.loadAssets(new UiAssets(resources::read));
						frame = new PreviewFrame(page, width, height);
					}
					final Map<String, Object> data = snapshot(request.getAsJsonObject("snapshot"), frame.page);
					final List<List<Object>> commands = frame.instance.evaluate(data, width, height);
					if (cached && request.has("previewFrame") && request.get("previewFrame").getAsLong() == frame.frameId && commands.equals(frame.previous)) {
						result.addProperty("unchanged", true);
					} else {
						final BufferedImage image = UiPage.paint(commands, width, height);
						if (request.has("output")) {
							ImageIO.write(image, "png", Paths.get(request.get("output").getAsString()).toFile());
						} else {
							final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
							ImageIO.write(image, "png", buffer);
							result.addProperty("png", Base64.getEncoder().encodeToString(buffer.toByteArray()));
						}
						frame.previous = commands;
						if (cached) frame.frameId = ++previews.nextFrame;
					}
					if (cached) result.addProperty("frameId", frame.frameId);
				} else if ("check".equals(action)) {
					compiler.load(entry, resources::readText);
				} else throw new IllegalArgumentException("Unknown action " + action);
			}
			result.addProperty("ok", true);
			return result;
		} catch (Exception e) {
			return error(result, e);
		}
	}

	/** One editor resource revision shares decoded assets and page plans across artboards. */
	private static final class PreviewCache {
		private final Map<String, UiPage> pages = new LinkedHashMap<String, UiPage>(8, .75F, true) {
			@Override protected boolean removeEldestEntry(Map.Entry<String, UiPage> eldest) { return size() > 8; }
		};
		private final Map<String, PreviewFrame> frames = new LinkedHashMap<String, PreviewFrame>(16, .75F, true) {
			@Override protected boolean removeEldestEntry(Map.Entry<String, PreviewFrame> eldest) { return size() > 16; }
		};
		private String revision;
		private long nextFrame;

		PreviewFrame frame(JsonObject request, String entry, int width, int height, UiCompiler compiler, Resources resources) throws Exception {
			final String nextRevision = request.get("previewRevision").getAsString() + "\n" + request.get("assets") + "\n" + request.get("fallbackAssets");
			if (!nextRevision.equals(revision)) {
				revision = nextRevision;
				frames.clear();
				pages.clear();
			}
			final String session = request.get("previewSession").getAsString();
			PreviewFrame frame = frames.get(session);
			if (frame != null && frame.page.entry.equals(entry) && frame.width == width && frame.height == height) return frame;
			UiPage page = pages.get(entry);
			if (page == null) {
				page = compiler.load(entry, resources::readText);
				page.loadAssets(new UiAssets(resources::read));
				pages.put(entry, page);
			}
			frame = new PreviewFrame(page, width, height);
			frames.put(session, frame);
			return frame;
		}
	}

	private static final class PreviewFrame {
		final UiPage page;
		final UiPage.Instance instance;
		final int width, height;
		List<List<Object>> previous;
		long frameId;
		PreviewFrame(UiPage page, int width, int height) {
			this.page = page;
			this.instance = page.new Instance();
			this.width = width;
			this.height = height;
		}
	}

	private static JsonObject error(JsonObject result, Exception e) {
		result.addProperty("ok", false);
		result.addProperty("message", e.getMessage() == null ? e.toString() : e.getMessage());
		if (e instanceof UiCompiler.Diagnostic) {
			final UiCompiler.Diagnostic diagnostic = (UiCompiler.Diagnostic) e;
			result.addProperty("resource", diagnostic.resource);
			result.addProperty("start", diagnostic.start);
			result.addProperty("end", diagnostic.end);
		}
		return result;
	}

	private static int dimension(JsonObject request, String field) {
		final int n = request.get(field).getAsInt();
		if (n < 1 || n > 4096) throw new IllegalArgumentException("Invalid " + field);
		return n;
	}

	private static Map<String, Object> snapshot(JsonObject input, UiPage page) {
		final Map<String, Object> result = new LinkedHashMap<>();
		if (input != null) input.entrySet().forEach(e -> result.put(e.getKey(), convert(e.getValue())));
		final UiComponent root = page.files.get(page.entry);
		for (String param : root.parameters) {
			if (!result.containsKey(param)) throw new IllegalArgumentException("Snapshot is missing " + param);
			final String annotation = root.annotations.get(param);
			result.put(param, root.types.coerceSnapshot(result.get(param), annotation));
			root.types.validate(result.get(param), annotation);
		}
		return result;
	}

	private static Object convert(JsonElement value) {
		if (value.isJsonNull()) return NullValue.NULL_VALUE;
		if (value.isJsonObject()) {
			final Map<String, Object> result = new LinkedHashMap<>();
			value.getAsJsonObject().entrySet().forEach(e -> result.put(e.getKey(), convert(e.getValue())));
			return result;
		}
		if (value.isJsonArray()) {
			final List<Object> result = new ArrayList<>();
			value.getAsJsonArray().forEach(e -> result.add(convert(e)));
			return result;
		}
		final JsonPrimitive primitive = value.getAsJsonPrimitive();
		if (primitive.isBoolean()) return primitive.getAsBoolean();
		if (primitive.isString()) return primitive.getAsString();
		final String number = primitive.getAsString();
		if (number.matches("-?[0-9]+")) return Long.parseLong(number);
		return Double.parseDouble(number);
	}

	private static JsonObject benchmark(JsonObject request, Resources resources, String entry) throws Exception {
		final int rounds = request.has("rounds") ? Math.max(3, Math.min(50, request.get("rounds").getAsInt())) : 10;
		final Path cache = Files.createTempDirectory("mtrui-benchmark-");
		final JsonObject result = new JsonObject();
		final List<Double> cold = new ArrayList<>(), disk = new ArrayList<>(), memory = new ArrayList<>(), ir = new ArrayList<>();
		try {
			long start = System.nanoTime();
			final UiCompiler seeded = new UiCompiler(cache);
			final UiPage page = seeded.load(entry, resources::readText);
			result.addProperty("firstColdMs", elapsed(start));
			start = System.nanoTime();
			seeded.flush();
			result.addProperty("cacheWriteMs", elapsed(start));
			final String exported = page.export();
			for (int i = 0; i < rounds; i++) {
				start = System.nanoTime();
				new UiCompiler(null).load(entry, resources::readText);
				cold.add(elapsed(start));
				start = System.nanoTime();
				new UiCompiler(cache).load(entry, resources::readText);
				disk.add(elapsed(start));
				start = System.nanoTime();
				seeded.load(entry, resources::readText);
				memory.add(elapsed(start));
				start = System.nanoTime();
				new UiCompiler(null).load("benchmark.ir.json", ignored -> exported);
				ir.add(elapsed(start));
			}
			result.add("coldSourceMs", summary(cold));
			result.add("diskCacheMs", summary(disk));
			result.add("memoryCacheMs", summary(memory));
			result.add("externalIrMs", summary(ir));
			result.addProperty("rounds", rounds);
			if (request.has("snapshot")) {
				page.loadAssets(new UiAssets(resources::read));
				final int width = dimension(request, "width"), height = dimension(request, "height");
				if (width * height > 4194304) throw new IllegalArgumentException("Benchmark canvas too large");
				final Map<String, Object> data = snapshot(request.getAsJsonObject("snapshot"), page);
				final UiPage.Instance instance = page.new Instance();
				final Map<String, Object> clock = (Map<String, Object>) data.get("clock");
				List<List<Object>> previous = instance.evaluate(data, width, height);
				BufferedImage previousImage = UiPage.paint(previous, width, height);
				final List<Double> full = new ArrayList<>(), partial = new ArrayList<>();
				long changedPixels = 0, fullPixels = 0;
				final int frames = request.has("frames") ? Math.max(1, Math.min(300, request.get("frames").getAsInt())) : 60;
				final long stepMillis = request.has("stepMillis") ? Math.max(1, Math.min(60000, request.get("stepMillis").getAsLong())) : 1000;
				if (clock != null) for (int i = 1; i <= frames; i++) {
					final Map<String, Object> nextClock = new HashMap<>(clock);
					nextClock.put("seconds", i * stepMillis / 1000);
					nextClock.put("millis", i * stepMillis);
					data.put("clock", nextClock);
					final List<List<Object>> next = instance.evaluate(data, width, height);
					if (next.equals(previous)) continue;
					start = System.nanoTime();
					final BufferedImage expected = UiPage.paint(next, width, height);
					full.add(elapsed(start));
					start = System.nanoTime();
					final Rectangle dirty = UiDirtyRegion.between(previous, next, width, height);
					final BufferedImage actual = (long) dirty.width * dirty.height < (long) width * height ? UiPage.paint(next, width, height, previousImage, dirty) : UiPage.paint(next, width, height);
					partial.add(elapsed(start));
					if (!Arrays.equals(((java.awt.image.DataBufferInt) expected.getRaster().getDataBuffer()).getData(),
							((java.awt.image.DataBufferInt) actual.getRaster().getDataBuffer()).getData())) {
						throw new IllegalStateException("Partial raster mismatch at second " + i);
					}
					changedPixels += (long) dirty.width * dirty.height;
					fullPixels += (long) width * height;
					previous = next;
					previousImage = actual;
				}
				result.add("fullRasterMs", summary(full));
				result.add("partialRasterMs", summary(partial));
				result.addProperty("fullRasterPixels", fullPixels);
				result.addProperty("dirtyRasterPixels", changedPixels);
				result.addProperty("changedFrames", full.size());
			}
			return result;
		} finally {
			try (java.util.stream.Stream<Path> paths = Files.walk(cache)) {
				for (Path file : (Iterable<Path>) paths.sorted(Comparator.reverseOrder())::iterator) Files.deleteIfExists(file);
			}
		}
	}

	private static double elapsed(long start) {
		return (System.nanoTime() - start) / 1e6;
	}

	private static JsonObject summary(List<Double> samples) {
		final JsonObject result = new JsonObject();
		result.addProperty("count", samples.size());
		if (!samples.isEmpty()) {
			Collections.sort(samples);
			result.addProperty("p50", samples.get((samples.size() - 1) / 2));
			result.addProperty("p95", samples.get(Math.min(samples.size() - 1, (int) Math.ceil(samples.size() * .95) - 1)));
		}
		return result;
	}

	private static final class Resources implements AutoCloseable {
		final List<Path> roots = new ArrayList<>();
		final List<ZipFile> packs = new ArrayList<>();
		final JsonObject overlays;

		Resources(JsonObject request) throws IOException {
			roots.add(Paths.get(request.get("assets").getAsString()).toRealPath());
			overlays = request.has("sources") ? request.getAsJsonObject("sources") : new JsonObject();
			if (request.has("fallbackAssets")) {
				for (JsonElement item : request.getAsJsonArray("fallbackAssets")) {
					final Path path = Paths.get(item.getAsString()).toRealPath();
					if (Files.isDirectory(path)) roots.add(path);
					else packs.add(new ZipFile(path.toFile()));
				}
			}
		}

		String readText(String resource) {
			if (overlays.has(resource)) return overlays.get(resource).getAsString();
			final String[] source = {null};
			read(resource, input -> {
				try {
					final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
					final byte[] chunk = new byte[8192];
					int length;
					while ((length = input.read(chunk)) != -1) {
						if (buffer.size() + length > 4 << 20) throw new IOException("UI source too large " + resource);
						buffer.write(chunk, 0, length);
					}
					source[0] = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			});
			return source[0];
		}

		void read(String resource, Consumer<InputStream> consumer) {
			if (!resource.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || resource.contains("..")) throw new IllegalArgumentException("Invalid resource " + resource);
			final String relative = resource.replace(':', '/');
			try {
				for (Path root : roots) {
					final Path candidate = root.resolve(relative);
					if (!Files.isRegularFile(candidate)) continue;
					final Path file = candidate.toRealPath();
					if (!file.startsWith(root)) throw new IOException("Resource leaves assets root " + resource);
					try (InputStream input = Files.newInputStream(file)) {
						consumer.accept(input);
						return;
					}
				}
				for (ZipFile pack : packs) {
					final ZipEntry entry = pack.getEntry("assets/" + relative);
					if (entry != null) try (InputStream input = pack.getInputStream(entry)) {
						consumer.accept(input);
						return;
					}
				}
				throw new IOException("Missing resource " + resource);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		@Override
		public void close() throws IOException {
			for (ZipFile pack : packs) pack.close();
		}
	}
}
