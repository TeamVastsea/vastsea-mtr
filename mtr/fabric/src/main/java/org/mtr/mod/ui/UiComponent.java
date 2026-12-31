package org.mtr.mod.ui;

import org.mtr.libraries.ui.dev.cel.common.CelAbstractSyntaxTree;
import org.mtr.libraries.ui.dev.cel.common.types.CelType;
import org.mtr.libraries.ui.dev.cel.runtime.CelRuntime;
import org.mtr.libraries.com.google.gson.JsonArray;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.*;

final class UiComponent {
	static final String MARK = "__mtr_expr_";
	final JsonObject ir;
	final Element root;
	final Map<String, String> imports = new LinkedHashMap<>();
	final Map<String, CelType> variables = new LinkedHashMap<>();
	final Map<String, String> annotations = new LinkedHashMap<>();
	final UiTypes types;
	final List<CelType> results = new ArrayList<>();
	final List<String> bindings = new ArrayList<>();
	final Set<String> parameters = new LinkedHashSet<>();
	final List<CelRuntime.Program> programs = new ArrayList<>();
	final List<Set<String>> inputs = new ArrayList<>();
	final List<Set<String>> dependencies = new ArrayList<>();

	// Replace CEL islands before parsing XML, so comparison operators and && remain valid.
	static JsonObject encode(String source) {
		if (source.contains(MARK)) throw new IllegalArgumentException("Reserved expression marker");
		final JsonObject ir = UiCompiler.object();
		final JsonArray expressions = new JsonArray();
		final JsonArray ranges = new JsonArray();
		final StringBuilder xml = new StringBuilder();
		for (int i = 0; i < source.length(); i++) {
			final char c = source.charAt(i);
			if (source.startsWith("<!--", i)) {
				final int end = source.indexOf("-->", i + 4);
				if (end < 0) throw new IllegalArgumentException("Unclosed UI comment");
				i = end + 2;
			} else if (c == '{') {
				final int start = i + 1;
				int depth = 1;
				char quote = 0;
				while (++i < source.length()) {
					final char ch = source.charAt(i);
					if (quote != 0) {
						if (ch == '\\') i++;
						else if (ch == quote) quote = 0;
					} else if (ch == '\'' || ch == '"') quote = ch;
					else if (ch == '{') depth++;
					else if (ch == '}' && --depth == 0) break;
				}
				if (depth != 0 || i - start > 8192) throw new IllegalArgumentException("Invalid UI expression");
				int previous = start - 2;
				while (previous >= 0 && Character.isWhitespace(source.charAt(previous))) previous--;
				final boolean attribute = previous >= 0 && source.charAt(previous) == '=';
				if (attribute) xml.append('"');
				xml.append(MARK).append(expressions.size());
				if (attribute) xml.append('"');
				expressions.add(source.substring(start, i).trim());
				final JsonArray range = new JsonArray();
				range.add(start - 1);
				range.add(i + 1);
				ranges.add(range);
			} else if (c == '"' && xml.lastIndexOf("<") > xml.lastIndexOf(">")) {
				final int end = source.indexOf('"', i + 1);
				if (end < 0) throw new IllegalArgumentException("Unclosed attribute");
				xml.append(source.substring(i, end + 1).replace("<", "&lt;").replace(">", "&gt;"));
				i = end;
			} else xml.append(c);
		}
		ir.addProperty("template", xml.toString());
		ir.add("expressions", expressions);
		ir.add("expressionRanges", ranges);
		return ir;
	}

	UiComponent(JsonObject ir) throws Exception {
		this.ir = ir;
		final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
		factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
		factory.setExpandEntityReferences(false);
		final String template = ir.get("template").getAsString();
		root = factory.newDocumentBuilder().parse(new InputSource(new StringReader(template))).getDocumentElement();
		if (!root.getTagName().equals("UI")) throw new IllegalArgumentException("Expected UI root");
		types = new UiTypes(root);
		for (String param : root.getAttribute("params").split(",")) {
			if (param.trim().isEmpty()) continue;
			final String name = declare(param, UiTypes.defaultInputType(param.split(":", 2)[0].trim()));
			annotations.put(name, annotations.get(param));
			if (!parameters.add(name)) throw new IllegalArgumentException("Duplicate UI parameter " + name);
		}
		for (Element child : children(root)) {
			if ("Import".equals(child.getTagName())) {
				final String name = child.getAttribute("name");
				if (!name.matches("[A-Z][A-Za-z0-9_]*") || Arrays.asList("UI", "Type", "Import", "Let", "For", "If", "Group", "Rect", "String", "Row", "Column", "Image", "Clip", "Polygon", "Hit").contains(name) ||
						imports.put(name, child.getAttribute("source")) != null) throw new IllegalArgumentException("Invalid or duplicate import " + name);
			}
		}
		final int count = ir.getAsJsonArray("expressions").size();
		if (count > 1024) throw new IllegalArgumentException("Too many UI expressions");
		for (int i = 0; i < count; i++) {
			programs.add(null);
			inputs.add(null);
			dependencies.add(null);
			results.add(null);
			bindings.add("");
		}
	}

	String canonical() throws Exception {
		final List<String> asts = new ArrayList<>();
		for (org.mtr.libraries.com.google.gson.JsonElement expression : ir.getAsJsonArray("expressions")) {
			final org.mtr.libraries.ui.dev.cel.expr.CheckedExpr ast = org.mtr.libraries.ui.dev.cel.expr.CheckedExpr.parseFrom(Base64.getDecoder().decode(expression.getAsJsonObject().get("ast").getAsString()));
			asts.add(Base64.getEncoder().encodeToString(ast.toBuilder().clearSourceInfo().build().toByteArray()));
		}
		return canonicalNode(root, asts).toString();
	}

	private static String canonicalValue(String value, List<String> asts) {
		final java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(MARK + "([0-9]+)").matcher(value);
		final StringBuffer result = new StringBuffer();
		while (matcher.find()) {
			matcher.appendReplacement(result, java.util.regex.Matcher.quoteReplacement(MARK + asts.get(Integer.parseInt(matcher.group(1))) + "!"));
		}
		matcher.appendTail(result);
		return result.toString();
	}

	private static JsonObject canonicalNode(Element element, List<String> asts) {
		final JsonObject result = new JsonObject();
		result.addProperty("tag", element.getTagName());
		final TreeMap<String, String> sorted = new TreeMap<>();
		for (int i = 0; i < element.getAttributes().getLength(); i++) {
			final Node attribute = element.getAttributes().item(i);
			sorted.put(attribute.getNodeName(), canonicalValue(attribute.getNodeValue(), asts));
		}
		final JsonObject attributes = new JsonObject();
		sorted.forEach(attributes::addProperty);
		result.add("attributes", attributes);
		if (element.getTagName().equals("String")) result.addProperty("text", canonicalValue(element.getTextContent().trim(), asts));
		final JsonArray elements = new JsonArray();
		children(element).forEach(child -> elements.add(canonicalNode(child, asts)));
		result.add("children", elements);
		return result;
	}

	static String name(String binding) {
		return binding.split(":", 2)[0].trim();
	}

	private String declare(String binding, String fallback) {
		final String[] parts = binding.split(":", 2);
		final String name = parts[0].trim();
		if (!name.matches("[A-Za-z_][A-Za-z_0-9]*")) throw new IllegalArgumentException("Invalid binding " + binding);
		final String annotation = parts.length == 2 ? parts[1].trim() : fallback;
		annotations.putIfAbsent(binding, annotation);
		variables.putIfAbsent(name, types.type(annotation));
		return name;
	}

	interface ExpressionCompiler {
		CelType compile(int index, Map<String, CelType> scope) throws Exception;
	}

	void compile(ExpressionCompiler compiler) throws Exception {
		final Map<String, CelType> scope = new LinkedHashMap<>();
		for (String param : parameters) scope.put(param, variables.get(param));
		scan(root, 0, scope, compiler);
		if (programs.contains(null)) throw new IllegalArgumentException("Unused or misplaced UI expression");
	}

	private CelType expression(String raw, Map<String, CelType> scope, ExpressionCompiler compiler) throws Exception {
		if (!raw.startsWith(MARK)) return org.mtr.libraries.ui.dev.cel.common.types.SimpleType.STRING;
		final int index = Integer.parseInt(raw.substring(MARK.length()));
		if (index < 0 || index >= programs.size() || programs.get(index) != null) throw new IllegalArgumentException("Invalid UI expression reference");
		return compiler.compile(index, scope);
	}

	private void scan(Element parent, int depth, Map<String, CelType> scope, ExpressionCompiler compiler) throws Exception {
		if (depth > 48) throw new IllegalArgumentException("UI nesting limit");
		for (Element node : children(parent)) {
			final String tag = node.getTagName();
			if (tag.equals("Import") || tag.equals("Type")) {
				if (parent != root) throw new IllegalArgumentException(tag + " must be a direct child of UI");
				continue;
			}
			if (tag.equals("Let")) {
				final String binding = node.getAttribute("name");
				final String name = declare(binding, "");
				if (scope.containsKey(name)) throw new IllegalArgumentException("Duplicate binding " + name);
				if (!node.hasAttribute("value")) throw new IllegalArgumentException("Missing Let.value");
				final CelType result = expression(node.getAttribute("value"), scope, compiler);
				final String annotation = annotations.get(binding);
				final CelType expected = types.type(annotation);
				if (!annotation.isEmpty() && !types.accepts(expected, result, types)) {
					throw new IllegalArgumentException("Type mismatch for " + binding + ": " + result);
				}
				if (node.getAttribute("value").startsWith(MARK)) bindings.set(Integer.parseInt(node.getAttribute("value").substring(MARK.length())), annotation);
				scope.put(name, annotation.isEmpty() ? result : expected);
				continue;
			}
			final Map<String, CelType> nested = new LinkedHashMap<>(scope);
			if (tag.equals("For")) {
				if (!node.hasAttribute("of")) throw new IllegalArgumentException("Missing For.of");
				final CelType list = expression(node.getAttribute("of"), scope, compiler);
				if (!(list instanceof org.mtr.libraries.ui.dev.cel.common.types.ListType) && !list.kind().isDyn()) throw new IllegalArgumentException("For.of must be a List");
				final CelType item = list instanceof org.mtr.libraries.ui.dev.cel.common.types.ListType ? ((org.mtr.libraries.ui.dev.cel.common.types.ListType) list).elemType() : org.mtr.libraries.ui.dev.cel.common.types.SimpleType.DYN;
				final String each = declare(node.getAttribute("each"), "");
				final String annotation = annotations.get(node.getAttribute("each"));
				final CelType expected = types.type(annotation);
				if (!annotation.isEmpty() && !types.accepts(expected, item, types)) throw new IllegalArgumentException("Type mismatch for loop binding " + each);
				if (nested.putIfAbsent(each, annotation.isEmpty() ? item : expected) != null) throw new IllegalArgumentException("Duplicate loop binding " + each);
				if (node.hasAttribute("index")) {
					final String index = declare(node.getAttribute("index"), "Int");
					if (nested.putIfAbsent(index, org.mtr.libraries.ui.dev.cel.common.types.SimpleType.INT) != null) throw new IllegalArgumentException("Duplicate loop binding " + index);
				}
			} else {
				if (tag.equals("Hit") && (!node.hasAttribute("action") || !node.hasAttribute("size"))) throw new IllegalArgumentException("Hit requires action and size");
				if (tag.equals("If") && !node.hasAttribute("test")) throw new IllegalArgumentException("Missing If.test");
				if (!Arrays.asList("Rect", "String", "Group", "If", "Row", "Column", "Image", "Clip", "Polygon", "Hit").contains(tag) && !imports.containsKey(tag)) throw new IllegalArgumentException("Unknown UI node " + tag);
				for (int i = 0; i < node.getAttributes().getLength(); i++) {
					final Node attribute = node.getAttributes().item(i);
					if ((tag.equals("Image") && attribute.getNodeName().equals("source") || tag.equals("String") && attribute.getNodeName().equals("font")) && attribute.getNodeValue().startsWith(MARK)) {
					throw new IllegalArgumentException("UI resource references must be constant");
				}
				final CelType result = expression(attribute.getNodeValue(), scope, compiler);
					if (tag.equals("If") && attribute.getNodeName().equals("test") && !org.mtr.libraries.ui.dev.cel.common.types.SimpleType.BOOL.isAssignableFrom(result) && !result.kind().isDyn()) {
						throw new IllegalArgumentException("If.test must be Boolean");
					}
				}
			}
			if (tag.equals("String")) {
				final java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(MARK + "[0-9]+").matcher(node.getTextContent());
				while (matcher.find()) expression(matcher.group(), scope, compiler);
			}
			scan(node, depth + 1, nested, compiler);
		}
	}

	static List<Element> children(Element parent) {
		final List<Element> result = new ArrayList<>();
		for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
			if (child instanceof Element) result.add((Element) child);
		}
		return result;
	}

	void addExpression(int index, CelAbstractSyntaxTree ast, CelRuntime.Program program, Map<String, CelType> scope) {
		final Set<String> paths = UiDependencies.collect(org.mtr.libraries.ui.dev.cel.common.CelProtoAbstractSyntaxTree.fromCelAst(ast).toCheckedExpr().getExpr(), scope.keySet());
		final Set<String> names = new HashSet<>();
		for (String path : paths) names.add(path.split("\\.", 2)[0]);
		dependencies.set(index, paths);
		programs.set(index, program);
		inputs.set(index, names);
		results.set(index, ast.getResultType());
	}
}
