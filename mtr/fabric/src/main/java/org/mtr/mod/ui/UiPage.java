package org.mtr.mod.ui;

import org.mtr.libraries.com.google.gson.JsonObject;
import org.w3c.dom.Element;
import org.mtr.libraries.ui.dev.cel.common.types.CelType;
import org.mtr.libraries.ui.dev.cel.common.types.SimpleType;

import java.awt.Color;
import java.awt.AlphaComposite;
import java.awt.Rectangle;
import java.awt.Font;
import java.awt.Polygon;
import java.awt.geom.AffineTransform;
import java.awt.font.FontRenderContext;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.*;
import java.util.List;
import java.util.function.Function;

final class UiPage {
	final String entry;
	final Map<String, UiComponent> files;
	final Set<String> inputs = new HashSet<>();
	final Set<String> dependencies = new TreeSet<>();
	private final Map<String, Object> assets = new HashMap<>();

	UiPage(String entry, Map<String, UiComponent> files) {
		this.entry = entry;
		this.files = Collections.unmodifiableMap(new LinkedHashMap<>(files));
		files.forEach((id, component) -> {
			try {
				validateCalls(id, component.root);
			} catch (IllegalArgumentException e) {
				throw new UiCompiler.Diagnostic(id, 0, 0, e);
			}
		});
		final UiComponent root = files.get(entry);
		for (Set<String> names : root.inputs) inputs.addAll(names);
		inputs.retainAll(root.parameters);
		for (Set<String> paths : root.dependencies) {
			for (String path : paths) if (inputs.contains(path.split("\\.", 2)[0])) dependencies.add(path);
		}
	}

	/** Check the entry against the typed inputs provided by its render host. */
	void validateHostInputs(Function<String, String> hostType) {
		final UiComponent root = files.get(entry);
		for (String input : root.parameters) {
			final String type = input.equals("clock") ? "Clock" : hostType.apply(input);
			if (type == null || type.isEmpty() || !root.types.accepts(root.variables.get(input), root.types.type(type), root.types)) {
				throw new IllegalArgumentException("Invalid UI host input " + input);
			}
		}
	}

	int measureText(String text, String fontId, int size) {
		final Object asset = assets.get("font:" + fontId);
		final Font font = asset instanceof Font ? (Font) asset : new Font(Font.SANS_SERIF, Font.PLAIN, 1);
		return (int) Math.ceil(font.deriveFont((float) Math.max(1, size)).getStringBounds(text, new FontRenderContext(new AffineTransform(), true, true)).getWidth());
	}

	void loadAssets(UiAssets loader) {
		files.forEach((id, component) -> loadAssets(id, component.root, loader));
	}

	private void loadAssets(String file, Element parent, UiAssets loader) {
		for (Element node : UiComponent.children(parent)) {
			final boolean font = node.getTagName().equals("String");
			if (font || node.getTagName().equals("Image")) {
				final String path = node.getAttribute(font ? "font" : "source");
				if (!path.isEmpty()) {
					final String id = resolve(file, path);
					assets.put((font ? "font:" : "image:") + id, loader.get(id, font));
				} else if (!font) throw new IllegalArgumentException("Image.source is required");
			}
			loadAssets(file, node, loader);
		}
	}

	private void validateCalls(String file, Element parent) {
		final UiComponent source = files.get(file);
		for (Element node : UiComponent.children(parent)) {
			final String importPath = source.imports.get(node.getTagName());
			if (importPath != null) {
				final UiComponent target = files.get(resolve(file, importPath));
				for (String param : target.parameters) {
					if (!node.hasAttribute(param)) throw new IllegalArgumentException("Missing " + node.getTagName() + "." + param);
					final String raw = node.getAttribute(param);
					final CelType actual = raw.startsWith(UiComponent.MARK) ? source.results.get(Integer.parseInt(raw.substring(UiComponent.MARK.length()))) : SimpleType.STRING;
					final CelType expected = target.variables.get(param);
					if (!target.types.accepts(expected, actual, source.types)) {
						throw new IllegalArgumentException("Type mismatch for " + node.getTagName() + "." + param);
					}
				}
			}
			validateCalls(file, node);
		}
	}

	static String resolve(String parent, String path) {
		if (path.contains(":")) return path;
		final int split = Math.max(parent.lastIndexOf('/'), parent.indexOf(':'));
		return parent.substring(0, split + 1) + (path.startsWith("./") ? path.substring(2) : path);
	}

	String export() {
		final JsonObject bundle = UiCompiler.object();
		bundle.addProperty("entry", entry);
		final JsonObject components = new JsonObject();
		files.forEach((id, component) -> components.add(id, component.ir));
		bundle.add("files", components);
		return bundle.toString();
	}

	// An instance owns only values. Programs are shared even across different trains.
	final class Instance {
		private final Map<String, Object> values = new HashMap<>();
		private final Map<String, List<Object>> previous = new HashMap<>();
		private final Set<String> visited = new HashSet<>();
		private String context;
		private final List<List<Object>> commands = new ArrayList<>();
		private int remaining;

		private Object value(String file, String raw, Map<String, Object> scope) throws Exception {
			if (!raw.startsWith(UiComponent.MARK)) return raw;
			final UiComponent component = files.get(file);
			final int index = Integer.parseInt(raw.substring(UiComponent.MARK.length()));
			final String key = context + "#" + index;
			visited.add(key);
			final Map<String, Object> args = new HashMap<>();
			for (String name : component.inputs.get(index)) {
				if (!scope.containsKey(name)) throw new IllegalArgumentException("Undefined UI variable " + name);
				args.put(name, scope.get(name));
			}
			final List<Object> dependencies = UiDependencies.values(component.dependencies.get(index), scope);
			if (!dependencies.equals(previous.get(key))) {
				final Object result = component.programs.get(index).eval(args);
				UiTexturePool.expressionEvaluated();
				component.types.validate(result, component.bindings.get(index));
				values.put(key, result);
				previous.put(key, dependencies);
			}
			return values.get(key);
		}

		private String text(String file, String raw, Map<String, Object> scope) throws Exception {
			final java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(UiComponent.MARK + "[0-9]+").matcher(raw);
			final StringBuffer text = new StringBuffer();
			while (matcher.find()) matcher.appendReplacement(text, java.util.regex.Matcher.quoteReplacement(String.valueOf(value(file, matcher.group(), scope))));
			matcher.appendTail(text);
			return text.toString();
		}

		List<List<Object>> evaluate(Map<String, Object> snapshot, int width, int height) throws Exception {
			remaining = 16384;
			commands.clear();
			visited.clear();
			visit(entry, files.get(entry).root, new HashMap<>(snapshot), 0, 0, width, height, entry, null);
			values.keySet().retainAll(visited);
			previous.keySet().retainAll(visited);
			return new ArrayList<>(commands);
		}

		private void visit(String file, Element parent, Map<String, Object> scope, int x, int y, int width, int height, String path, Flow flow) throws Exception {
			int ordinal = 0;
			for (Element element : UiComponent.children(parent)) {
				context = path + "/" + ordinal++;
				final String childPath = context;
				if (--remaining < 0) throw new IllegalArgumentException("UI expansion limit");
				final String tag = element.getTagName();
				if (tag.equals("Import") || tag.equals("Type")) continue;
				if (tag.equals("Let")) {
					final String binding = element.getAttribute("name");
					final Object result = value(file, element.getAttribute("value"), scope);
					files.get(file).types.validate(result, files.get(file).annotations.get(binding));
					scope.put(UiComponent.name(binding), result);
					continue;
				}
				if (tag.equals("If")) {
					if (Boolean.TRUE.equals(value(file, element.getAttribute("test"), scope))) {
						visit(file, element, new HashMap<>(scope), x, y, width, height, childPath, flow);
					}
					continue;
				}
				if (tag.equals("For")) {
					final List<?> list = (List<?>) value(file, element.getAttribute("of"), scope);
					if (list.size() > 1024) throw new IllegalArgumentException("UI loop limit");
					for (int i = 0; i < list.size(); i++) {
						final Map<String, Object> local = new HashMap<>(scope);
						local.put(UiComponent.name(element.getAttribute("each")), list.get(i));
						if (element.hasAttribute("index")) local.put(UiComponent.name(element.getAttribute("index")), (long) i);
						visit(file, element, local, x, y, width, height, childPath + "/" + i, flow);
					}
					continue;
				}
				final int[] pos = vector(value(file, element.getAttribute("position"), scope), 0, 0);
				final int[] size = vector(value(file, element.getAttribute("size"), scope),
						flow != null && flow.row ? flow.itemSize : width, flow != null && !flow.row ? flow.itemSize : height);
				final int left = x + pos[0] + (flow != null && flow.row ? flow.offset : 0), top = y + pos[1] + (flow != null && !flow.row ? flow.offset : 0);
				final int w = pos.length == 4 ? pos[2] : size[0], h = pos.length == 4 ? pos[3] : size[1];
				if (flow != null) flow.offset += (flow.row ? w : h) + flow.gap;
				if (tag.equals("Group") || tag.equals("Row") || tag.equals("Column") || tag.equals("Clip")) {
					final boolean clip = tag.equals("Clip");
					final Flow childFlow = tag.equals("Row") || tag.equals("Column") ? new Flow(tag.equals("Row"),
							number(value(file, element.getAttribute("gap"), scope), 0),
							number(value(file, element.getAttribute("itemSize"), scope), tag.equals("Row") ? 100 : 30)) : null;
					final double rotate = decimal(value(file, element.getAttribute("rotate"), scope), 0);
					if (rotate != 0) commands.add(Arrays.asList("Rotate", left, top, rotate));
					if (clip) commands.add(Arrays.asList("Clip", left, top, w, h));
					visit(file, element, new HashMap<>(scope), left, top, w, h, childPath, childFlow);
					if (clip) commands.add(Collections.singletonList("EndClip"));
					if (rotate != 0) commands.add(Collections.singletonList("EndClip"));
				} else if (tag.equals("Hit")) {
					commands.add(Arrays.asList(tag, left, top, String.valueOf(value(file, element.getAttribute("action"), scope)), w, h));
				} else if (tag.equals("Image")) {
					final Object image = assets.get("image:" + resolve(file, element.getAttribute("source")));
					if (!(image instanceof BufferedImage)) throw new IllegalArgumentException("Missing image " + element.getAttribute("source"));
					if (element.hasAttribute("sourceArea")) {
						final BufferedImage bitmap = (BufferedImage) image;
						final int[] area = vector(value(file, element.getAttribute("sourceArea"), scope), 0, 0);
						final int[] atlas = vector(value(file, element.getAttribute("sourceSize"), scope), bitmap.getWidth(), bitmap.getHeight());
						final int[] slice = vector(value(file, element.getAttribute("slice"), scope), 0, 0);
						UiImage.append(commands, bitmap, left, top, w, h, area, atlas, slice);
					} else commands.add(Arrays.asList(tag, left, top, image, w, h));
				} else if (tag.equals("Polygon")) {
					final Object points = value(file, element.getAttribute("points"), scope);
					if (!(points instanceof List) || ((List<?>) points).size() < 3 || ((List<?>) points).size() > 256) throw new IllegalArgumentException("Invalid Polygon points");
					final List<Integer> coords = new ArrayList<>();
					for (Object point : (List<?>) points) {
						final int[] pair = vector(point, 0, 0);
						if (pair.length != 2) throw new IllegalArgumentException("Expected polygon coordinate pair");
						coords.add(left + pair[0]);
						coords.add(top + pair[1]);
					}
					commands.add(Arrays.asList(tag, left, top, value(file, element.getAttribute("color"), scope), coords));
				} else if (tag.equals("Rect") || tag.equals("String")) {
					final Object color = value(file, element.getAttribute("color"), scope);
					if (tag.equals("Rect")) {
						commands.add(Arrays.asList(tag, left, top, color, w, h, number(value(file, element.getAttribute("radius"), scope), 0)));
					} else {
						final Object text = text(file, element.getTextContent().trim(), scope);
						final Object font = value(file, element.getAttribute("fontSize"), scope);
						final String fontPath = element.getAttribute("font");
						final Object fontAsset = fontPath.isEmpty() ? null : assets.get("font:" + resolve(file, fontPath));
						final List<Object> command = Arrays.asList(tag, left, top, color, String.valueOf(text), font,
								value(file, element.getAttribute("align"), scope), fontAsset, fontPath.isEmpty() ? "" : resolve(file, fontPath), number(value(file, element.getAttribute("maxWidth"), scope), 0));
						if (Boolean.parseBoolean(String.valueOf(value(file, element.getAttribute("native"), scope)))) {
							final List<Object> nativeCommand = new ArrayList<>(command);
							nativeCommand.add(true);
							nativeCommand.add(Boolean.parseBoolean(String.valueOf(value(file, element.getAttribute("shadow"), scope))));
							commands.add(nativeCommand);
						} else commands.add(command);
					}
				} else {
					final String child = resolve(file, files.get(file).imports.get(tag));
					final UiComponent target = files.get(child);
					final Map<String, Object> local = new HashMap<>();
					for (String param : target.parameters) {
						if (!element.hasAttribute(param)) throw new IllegalArgumentException("Missing " + tag + "." + param);
						final Object argument = value(file, element.getAttribute(param), scope);
						target.types.validate(argument, target.annotations.get(param));
						local.put(param, argument);
					}
					visit(child, target.root, local, left, top, w, h, childPath, null);
				}
			}
		}
	}

	private static final class Flow {
		final boolean row;
		final int gap, itemSize;
		int offset;

		Flow(boolean row, int gap, int itemSize) {
			this.row = row;
			this.gap = gap;
			this.itemSize = itemSize;
		}
	}

	private static double decimal(Object value, double fallback) {
		return "".equals(value) ? fallback : Double.parseDouble(value.toString());
	}

	private static int number(Object value, int fallback) {
		return (int) Math.round(decimal(value, fallback));
	}

	private static int[] vector(Object value, int x, int y) {
		if ("".equals(value)) return new int[]{x, y};
		final List<?> parts = value instanceof List ? (List<?>) value : Arrays.asList(value.toString().trim().split("\\s+"));
		if (parts.size() != 2 && parts.size() != 4) throw new IllegalArgumentException("Expected 2 or 4 coordinates");
		final int[] result = new int[parts.size()];
		for (int i = 0; i < result.length; i++) result[i] = (int) Math.round(Double.parseDouble(parts.get(i).toString()));
		return result;
	}

	static BufferedImage paint(List<List<Object>> commands, int width, int height) {
		return paint(commands, width, height, null, new Rectangle(0, 0, width, height));
	}

	static BufferedImage paint(List<List<Object>> commands, int width, int height, BufferedImage previous, Rectangle dirty) {
		final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		if (previous != null) {
			final int[] source = ((DataBufferInt) previous.getRaster().getDataBuffer()).getData();
			final int[] target = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
			System.arraycopy(source, 0, target, 0, target.length);
			if (dirty.isEmpty()) return image;
		}
		Graphics2D graphics = image.createGraphics();
		final Deque<Graphics2D> clips = new ArrayDeque<>();
		try {
			configureGraphics(graphics);
			if (previous != null) {
				graphics.clip(dirty);
				graphics.setComposite(AlphaComposite.Clear);
				graphics.fill(dirty);
				graphics.setComposite(AlphaComposite.SrcOver);
			}
			for (List<Object> cmd : commands) {
				if ("Hit".equals(cmd.get(0))) continue;
				if ("EndClip".equals(cmd.get(0))) {
					graphics.dispose();
					graphics = clips.pop();
					continue;
				}
				final int left = (int) cmd.get(1), top = (int) cmd.get(2);
				if ("Rotate".equals(cmd.get(0))) {
					clips.push(graphics);
					graphics = (Graphics2D) graphics.create();
					graphics.rotate(Math.toRadians((double) cmd.get(3)), left, top);
					continue;
				}
				if ("Clip".equals(cmd.get(0))) {
					clips.push(graphics);
					graphics = (Graphics2D) graphics.create();
					graphics.clipRect(left, top, (int) cmd.get(3), (int) cmd.get(4));
					continue;
				}
				if ("Image".equals(cmd.get(0))) {
					if (cmd.size() >= 10) {
						graphics.drawImage((BufferedImage) cmd.get(3), left, top, left + (int) cmd.get(4), top + (int) cmd.get(5),
								(int) cmd.get(6), (int) cmd.get(7), (int) cmd.get(8), (int) cmd.get(9), null);
					} else graphics.drawImage((BufferedImage) cmd.get(3), left, top, (int) cmd.get(4), (int) cmd.get(5), null);
					continue;
				}
				final String color = cmd.get(3).toString();
				// A transparent fill or glyph removes pixels, as on the original PSD signs.
				final boolean transparent = "transparent".equals(color);
				graphics.setComposite(transparent ? AlphaComposite.DstOut : AlphaComposite.SrcOver);
				graphics.setColor(transparent ? Color.BLACK : color.isEmpty() || "white".equals(color) ? Color.WHITE : "black".equals(color) ? Color.BLACK : Color.decode(color));
				if ("Polygon".equals(cmd.get(0))) {
					final Polygon polygon = new Polygon();
					final List<?> coords = (List<?>) cmd.get(4);
					for (int i = 0; i < coords.size(); i += 2) polygon.addPoint((int) coords.get(i), (int) coords.get(i + 1));
					graphics.fillPolygon(polygon);
				} else if ("Rect".equals(cmd.get(0))) {
					final int radius = cmd.size() > 6 ? Math.max(0, (int) cmd.get(6)) : 0;
					if (radius > 0) graphics.fillRoundRect(left, top, (int) cmd.get(4), (int) cmd.get(5), radius * 2, radius * 2);
					else graphics.fillRect(left, top, (int) cmd.get(4), (int) cmd.get(5));
				} else {
					final String text = (String) cmd.get(4);
					graphics.setFont(font(cmd));
					final int length = graphics.getFontMetrics().stringWidth(text);
					final int offset = textOffset(cmd, length);
					final int maxWidth = cmd.size() > 9 ? (int) cmd.get(9) : 0;
					if (maxWidth > 0 && length > maxWidth) {
						final AffineTransform transform = graphics.getTransform();
						graphics.translate(left, top);
						graphics.scale((double) maxWidth / length, 1);
						graphics.drawString(text, -offset, 0);
						graphics.setTransform(transform);
					} else graphics.drawString(text, left - offset, top);
				}
				if (transparent) graphics.setComposite(AlphaComposite.SrcOver);
			}
		} finally {
			graphics.dispose();
			clips.forEach(Graphics2D::dispose);
		}
		return image;
	}
	static void configureGraphics(Graphics2D graphics) {
		graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
	}

	static Font font(List<Object> command) {
		final float size = "".equals(command.get(5)) ? 16 : Float.parseFloat(command.get(5).toString());
		final float fontSize = Math.max(1, Math.min(size, 512));
		final Font custom = command.size() > 7 ? (Font) command.get(7) : null;
		return custom == null ? new Font(Font.SANS_SERIF, Font.PLAIN, 1).deriveFont(fontSize) : custom.deriveFont(fontSize);
	}

	static int textOffset(List<Object> command, int width) {
		return "center".equals(command.get(6)) ? width / 2 : "right".equals(command.get(6)) ? width : 0;
	}

}
