package org.mtr.mod.ui;

import org.mtr.libraries.ui.dev.cel.bundle.Cel;
import org.mtr.libraries.ui.dev.cel.bundle.CelFactory;
import org.mtr.libraries.ui.dev.cel.common.CelAbstractSyntaxTree;
import org.mtr.libraries.ui.dev.cel.common.CelOptions;
import org.mtr.libraries.ui.dev.cel.common.CelProtoAbstractSyntaxTree;
import org.mtr.libraries.ui.dev.cel.compiler.CelCompiler;
import org.mtr.libraries.ui.dev.cel.compiler.CelCompilerBuilder;
import org.mtr.libraries.ui.dev.cel.expr.CheckedExpr;
import org.mtr.libraries.ui.dev.cel.expr.ParsedExpr;
import org.mtr.libraries.ui.dev.cel.extensions.CelExtensions;
import org.mtr.libraries.ui.dev.cel.parser.CelStandardMacro;
import org.mtr.libraries.com.google.gson.*;
import org.mtr.mod.Init;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;

/** Owned by one client worker. The renderer only sees completed, immutable plans. */
final class UiCompiler {
	private static final String VERSION = "5/cel-0.16.0";
	private static final int MAX_SIZE = 4 << 20;

	static final class Diagnostic extends IllegalArgumentException {
		final String resource;
		final int start, end;

		Diagnostic(String resource, int start, int end, Throwable cause) {
			super(cause.getMessage(), cause);
			this.resource = resource;
			this.start = start;
			this.end = end;
		}
	}

	private static final class ExpressionError extends IllegalArgumentException {
		final int start, end;

		ExpressionError(JsonObject ir, int index, Throwable cause) {
			super(cause.getMessage(), cause);
			final JsonArray ranges = ir.getAsJsonArray("expressionRanges");
			final JsonArray range = ranges == null || index >= ranges.size() ? null : ranges.get(index).getAsJsonArray();
			start = range == null ? 0 : range.get(0).getAsInt();
			end = range == null ? 0 : range.get(1).getAsInt();
		}
	}
	private final Path directory;
	private final Cel cel;
	private final Map<String, UiComponent> memory = new LinkedHashMap<>(32, 0.75F, true);
	private final Map<String, UiComponent> definitions = new LinkedHashMap<>(32, .75F, true);
	private final Map<String, JsonObject> pending = new LinkedHashMap<>();

	// Standalone pack compiler. Import paths are resolved against the same assets root.
	public static void main(String[] args) throws Exception {
		if (args.length != 3 || !args[1].endsWith(".mtrui") || !args[2].endsWith(".ir.json")) {
			throw new IllegalArgumentException("Expected: assets namespace:path.mtrui output.ir.json");
		}
		final Path assets = Paths.get(args[0]).toRealPath();
		final UiCompiler compiler = new UiCompiler(null);
		final UiPage page = compiler.load(args[1], id -> {
			try {
				final Path file = assets.resolve(id.replace(':', '/')).toRealPath();
				if (!file.startsWith(assets) || Files.size(file) > MAX_SIZE) throw new IOException("Invalid input " + id);
				return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
		final String bundle = page.export();
		compiler.load(args[2], ignored -> bundle);
		Files.write(Paths.get(args[2]), bundle.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE_NEW);
	}

	UiCompiler(Path directory) {
		this.directory = directory;
		cel = CelFactory.plannerCelBuilder()
				.setStandardMacros(CelStandardMacro.STANDARD_MACROS)
				.setOptions(CelOptions.current().maxParseRecursionDepth(64).maxExpressionCodePointSize(8192)
						.maxParseExpressionNodeCount(2048).comprehensionMaxIterations(4096).maxRegexProgramSize(4096).build())
				.addFunctionDeclarations(UiCollectionFunctions.declaration())
				.addFunctionBindings(UiCollectionFunctions.binding())
				.addCompilerLibraries(CelExtensions.strings(), CelExtensions.math(), CelExtensions.lists(),
						CelExtensions.sets(), CelExtensions.optional(), CelExtensions.regex(), CelExtensions.encoders(CelOptions.DEFAULT),
						CelExtensions.comprehensions(), CelExtensions.protos(), CelExtensions.bindings())
				.addRuntimeLibraries(CelExtensions.strings(), CelExtensions.math(), CelExtensions.lists(),
						CelExtensions.sets(), CelExtensions.optional(), CelExtensions.regex(), CelExtensions.encoders(CelOptions.DEFAULT),
						CelExtensions.comprehensions()).build();
	}

	UiPage load(String entry, Function<String, String> read) throws Exception {
		if (entry.endsWith(".ir.json")) {
			final JsonObject bundle = parse(read.apply(entry));
			final JsonObject files = bundle.getAsJsonObject("files");
			return link(bundle.get("entry").getAsString(), id -> files.getAsJsonObject(id).toString(), true);
		}
		return link(entry, read, false);
	}

	private UiPage link(String entry, Function<String, String> read, boolean external) throws Exception {
		final Map<String, UiComponent> files = new LinkedHashMap<>();
		visit(entry, read, external, files, new HashSet<>());
		return new UiPage(entry, files);
	}

	// Link imports afresh on every reload. Parent plans contain names, never child instances.
	private void visit(String id, Function<String, String> read, boolean external, Map<String, UiComponent> files, Set<String> path) throws Exception {
		if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+\\.mtrui") || id.contains("..") || !path.add(id) || path.size() > 24 || files.size() >= 128) {
			throw new IllegalArgumentException("Invalid or circular UI import: " + id);
		}
		if (!files.containsKey(id)) {
			final String source;
			try {
				source = read.apply(id);
				if (source == null || source.isEmpty() || source.length() > MAX_SIZE) throw new IllegalArgumentException("Missing or oversized UI: " + id);
			} catch (Exception e) {
				throw new Diagnostic(id, 0, 0, e);
			}
			final String key = fingerprint((external ? "ir" : "source") + source);
			UiComponent component = memory.get(key);
			if (component == null) {
				try {
					component = external ? compile(parse(source), true) : fromSource(key, source);
				} catch (ExpressionError e) {
					throw new Diagnostic(id, e.start, e.end, e);
				} catch (Exception e) {
					throw new Diagnostic(id, 0, 0, e);
				}
				final String definition = fingerprint(component.canonical());
				final UiComponent shared = definitions.get(definition);
				if (shared != null) component = shared;
				else {
					definitions.put(definition, component);
					if (definitions.size() > 256) definitions.remove(definitions.keySet().iterator().next());
				}
				memory.put(key, component);
				if (memory.size() > 256) memory.remove(memory.keySet().iterator().next());
			}
			files.put(id, component);
			for (String child : component.imports.values()) visit(UiPage.resolve(id, child), read, external, files, path);
		}
		path.remove(id);
	}

	private UiComponent fromSource(String key, String source) throws Exception {
		if (directory == null) return compile(UiComponent.encode(source), false);
		final Path file = directory.resolve(key + ".json");
		try {
			if (Files.isRegularFile(file) && Files.size(file) <= MAX_SIZE) {
				final JsonObject saved = parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
				final JsonObject ir = saved.getAsJsonObject("ir");
				if (fingerprint(key + ir).equals(saved.get("checksum").getAsString())) return compile(ir, false);
			}
		} catch (Exception ignored) {
			// An unreadable cache is a miss. The resource pack remains authoritative.
		}
		final JsonObject ir = UiComponent.encode(source);
		final UiComponent component = compile(ir, false);
		pending.put(key, ir);
		return component;
	}

	private UiComponent compile(JsonObject ir, boolean external) throws Exception {
		final UiComponent component = new UiComponent(ir);
		final JsonArray expressions = ir.getAsJsonArray("expressions");
		component.compile((index, scope) -> {
			try {
				final JsonElement value = expressions.get(index);
				final CelAbstractSyntaxTree ast;
				if (external || value.isJsonPrimitive()) {
					final CelCompilerBuilder builder = cel.toCompilerBuilder().setTypeProvider(component.types);
					scope.forEach(builder::addVar);
					final CelCompiler compiler = builder.build();
					if (value.isJsonPrimitive()) ast = compiler.compile(value.getAsString()).getAst();
					else {
						final CheckedExpr proto = CheckedExpr.parseFrom(Base64.getDecoder().decode(value.getAsJsonObject().get("ast").getAsString()));
						final ParsedExpr parsed = ParsedExpr.newBuilder().setExpr(proto.getExpr()).build();
						ast = compiler.check(CelProtoAbstractSyntaxTree.fromParsedExpr(parsed).getAst()).getAst();
					}
					final JsonObject checked = new JsonObject();
					checked.addProperty("ast", Base64.getEncoder().encodeToString(CelProtoAbstractSyntaxTree.fromCelAst(ast).toCheckedExpr().toByteArray()));
					expressions.set(index, checked);
				} else {
					final CheckedExpr proto = CheckedExpr.parseFrom(Base64.getDecoder().decode(value.getAsJsonObject().get("ast").getAsString()));
					ast = CelProtoAbstractSyntaxTree.fromCheckedExpr(proto).getAst();
				}
				component.addExpression(index, ast, cel.createProgram(ast), scope);
				return ast.getResultType();
			} catch (Exception e) {
				throw new ExpressionError(ir, index, e);
			}
		});
		ir.addProperty("compiled", true);
		return component;
	}

	private static JsonObject parse(String json) {
		if (json.length() > MAX_SIZE) throw new IllegalArgumentException("Oversized UI IR");
		final JsonObject object = JsonParser.parseString(json).getAsJsonObject();
		if (!VERSION.equals(object.get("version").getAsString())) throw new IllegalArgumentException("Incompatible UI IR");
		return object;
	}

	static JsonObject object() {
		final JsonObject object = new JsonObject();
		object.addProperty("version", VERSION);
		return object;
	}

	private static String fingerprint(String text) throws Exception {
		final byte[] hash = MessageDigest.getInstance("SHA-256").digest((VERSION + "\n" + text).getBytes(StandardCharsets.UTF_8));
		return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
	}

	void flush() {
		try {
			if (pending.isEmpty()) return;
			Files.createDirectories(directory);
			for (Map.Entry<String, JsonObject> entry : pending.entrySet()) {
				final JsonObject saved = object();
				saved.add("ir", entry.getValue());
				saved.addProperty("checksum", fingerprint(entry.getKey() + entry.getValue()));
				final byte[] bytes = saved.toString().getBytes(StandardCharsets.UTF_8);
				if (bytes.length > MAX_SIZE) continue;
				final Path temp = Files.createTempFile(directory, "ui-", ".tmp");
				try {
					Files.write(temp, bytes);
					Files.move(temp, directory.resolve(entry.getKey() + ".json"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
				} finally {
					Files.deleteIfExists(temp);
				}
			}
			trimCache();
		} catch (Exception e) {
			Init.LOGGER.warn("Could not save UI cache", e);
		} finally {
			pending.clear();
		}
	}

	private void trimCache() throws IOException {
		try (Stream<Path> entries = Files.list(directory)) {
			final Path[] files = entries.filter(path -> path.getFileName().toString().matches("[A-Za-z0-9_-]{43}\\.json"))
					.sorted(Comparator.comparingLong((Path path) -> path.toFile().lastModified()).reversed()).toArray(Path[]::new);
			long bytes = 0;
			for (int i = 0; i < files.length; i++) {
				bytes += Files.size(files[i]);
				if (i >= 1024 || bytes > 64L << 20) Files.deleteIfExists(files[i]);
			}
		}
	}
}
