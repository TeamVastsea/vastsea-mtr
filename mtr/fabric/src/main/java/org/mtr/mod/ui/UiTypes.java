package org.mtr.mod.ui;

import org.mtr.libraries.ui.com.google.common.collect.ImmutableList;
import org.mtr.libraries.ui.com.google.common.collect.ImmutableSet;
import org.mtr.libraries.ui.dev.cel.common.types.*;
import org.w3c.dom.Element;

import java.util.*;

import static org.mtr.libraries.ui.dev.cel.common.types.SimpleType.*;

/** Read-only records are maps at runtime and named structures in CEL's type checker. */
final class UiTypes implements CelTypeProvider {
	private final Map<String, CelType> records = new LinkedHashMap<>();
	private final Map<String, Map<String, String>> fields = new LinkedHashMap<>();

	UiTypes(Element root) {
		fields.put("Translatable", fields("raw: String, variants: List<String>, description: String?"));
		fields.put("Route", fields("nextStation: Translatable, currentStation: Translatable, interchanges: List<Interchange>, etas: List<Long?>, exits: List<Exit>, id: Long, name: Translatable, terminal: Translatable, color: Color, stationCount: Int, nextIndex: Int"));
		fields.put("Clock", fields("seconds: Long, millis: Long"));
		fields.put("Status", fields("atStation: Boolean, speed: Double, doorsOpen: Boolean, doorLeftOpen: Boolean, doorRightOpen: Boolean, direction: Int, onRoute: Boolean, stationMillis: Long"));
		fields.put("Car", fields("index: Int, count: Int, reversed: Boolean"));
		fields.put("Vehicle", fields("status: Status, car: Car"));
		fields.put("Exit", fields("name: Translatable, destinations: List<Translatable>"));
		fields.put("Interchange", fields("name: Translatable, color: Color, station: Translatable"));
		fields.put("Station", fields("name: Translatable, id: Long, interchanges: List<Interchange>"));
		fields.put("PlatformDisplay", fields("id: Long, variant: String, number: String, name: Translatable, namePrimary: String, nameSecondary: String, destination: Translatable, destinationPrimary: String, destinationSecondary: String, colors: List<Color>, routes: List<PlatformRoute>, segments: List<PlatformSegment>, nodes: List<PlatformNode>, fontSize: Int, labelWidth: Int, width: Int, height: Int, transparent: Boolean, direction: Int, arrowLeft: Boolean, arrowRight: Boolean, terminating: Boolean"));
		fields.put("RouteInfo", fields("id: Long, name: Translatable, number: String, color: Color, hidden: Boolean"));
		fields.put("PlatformRoute", fields("name: Translatable, color: Color, currentIndex: Int, destination: Translatable, stations: List<Station>"));
		fields.put("PlatformSegment", fields("color: Color, points: List<List<Int>>"));
		fields.put("PlatformNode", fields("x: Int, y: Int, markerHeight: Int, labelY: Int, below: Boolean, current: Boolean, passed: Boolean, primary: String, secondary: String, transfer: String, transferColors: List<Color>"));
		fields.put("PlatformSettings", fields("apg: Boolean, style: String, styleId: String, index: Int, count: Int, direction: Int, title: String, styleLabel: String, directionLabel: String, platformLabel: String, routeLabel: String, platformSelection: String, routeSelection: String, choices: List<String>, saveLabel: String, cancelLabel: String, hover: String, chooseLabel: String"));
		fields.put("PlatformStyleSelection", fields("title: String, current: String, rows: List<PlatformStyleRow>, hover: String, chooseLabel: String, selectedLabel: String, emptyLabel: String, backLabel: String, searchLabel: String, scroll: Int, maxScroll: Int"));
		fields.put("PlatformStyleRow", fields("id: String, name: String, category: Boolean, selected: Boolean, y: Int"));
		for (Element child : UiComponent.children(root)) {
			if (!child.getTagName().equals("Type")) continue;
			final String name = child.getAttribute("name");
			if (!name.matches("[A-Z][A-Za-z0-9_]*") || fields.containsKey(name) || isScalar(name)) {
				throw new IllegalArgumentException("Invalid or duplicate UI type " + name);
			}
			fields.put(name, fields(child.getAttribute("fields")));
		}
		fields.forEach((name, definition) -> records.put(name,
				StructType.create(name, ImmutableSet.copyOf(definition.keySet()), field -> Optional.ofNullable(definition.get(field)).map(this::type))));
		fields.values().forEach(definition -> definition.values().forEach(this::type));
	}

	private static Map<String, String> fields(String source) {
		final Map<String, String> result = new LinkedHashMap<>();
		for (String field : source.split(",")) {
			final String[] parts = field.trim().split(":", 2);
			if (parts.length != 2 || !parts[0].trim().matches("[A-Za-z_][A-Za-z_0-9]*") ||
					result.putIfAbsent(parts[0].trim(), parts[1].trim()) != null) {
				throw new IllegalArgumentException("Invalid UI field " + field);
			}
		}
		return Collections.unmodifiableMap(result);
	}

	CelType type(String name) {
		name = name.trim();
		if (name.endsWith("?")) return NullableType.create(type(name.substring(0, name.length() - 1)));
		if (name.startsWith("List<") && name.endsWith(">")) return ListType.create(type(name.substring(5, name.length() - 1)));
		switch (name) {
			case "String": case "Color": return STRING;
			case "Boolean": return BOOL;
			case "Int": case "Long": return INT;
			case "Double": return DOUBLE;
			case "": return DYN;
			default:
				final CelType record = records.get(name);
				if (record == null) throw new IllegalArgumentException("Unknown UI type " + name);
				return record;
		}
	}

	private static boolean isScalar(String name) {
		return Arrays.asList("String", "Color", "Boolean", "Int", "Long", "Double").contains(name);
	}

	static String defaultInputType(String name) {
		switch (name) {
			case "route": return "Route";
			case "clock": return "Clock";
			case "status": return "Status";
			case "car": return "Car";
			case "vehicle": return "Vehicle";
			case "stations": return "List<Station>";
			case "allRoutes": return "List<RouteInfo>";
			default: return "";
		}
	}

	// Checked CEL ASTs can represent named records as references. Compare list element
	// types and the declaring components' record schemas across import boundaries.
	boolean accepts(CelType expected, CelType actual, UiTypes source) {
		return accepts(expected, actual, source, new HashSet<>());
	}

	private boolean accepts(CelType expected, CelType actual, UiTypes source, Set<String> checkedRecords) {
		if (expected.kind().isDyn() || actual.kind().isDyn()) return true;
		if (expected instanceof NullableType) {
			if (actual instanceof NullableType) return accepts(((NullableType) expected).targetType(), ((NullableType) actual).targetType(), source, checkedRecords);
			return expected.isAssignableFrom(actual) || accepts(((NullableType) expected).targetType(), actual, source, checkedRecords);
		}
		if (expected instanceof ListType && actual instanceof ListType) {
			return accepts(((ListType) expected).elemType(), ((ListType) actual).elemType(), source, checkedRecords);
		}
		if (expected.kind() == CelKind.STRUCT && actual.kind() == CelKind.STRUCT) {
			final String name = expected.name();
			if (!name.equals(actual.name())) return false;
			if (!checkedRecords.add(name)) return true;
			final Map<String, String> required = fields.get(name);
			final Map<String, String> supplied = source.fields.get(name);
			if (required == null || supplied == null || !required.keySet().equals(supplied.keySet())) return false;
			for (String field : required.keySet()) {
				// CEL uses one integer type for both host widths. Keep their declared binding constraints.
				if (!required.get(field).equals(supplied.get(field)) ||
						!accepts(type(required.get(field)), source.type(supplied.get(field)), source, checkedRecords)) return false;
			}
			return true;
		}
		return expected.isAssignableFrom(actual) || expected.kind() == CelKind.STRUCT && actual.kind() == CelKind.MAP;
	}

	/** JSON numbers have no declared host width. Convert preview inputs using the schema. */
	Object coerceSnapshot(Object value, String annotation) {
		if (annotation == null || annotation.isEmpty()) return value;
		if (annotation.endsWith("?")) {
			return value == null || value == org.mtr.libraries.ui.dev.cel.common.values.NullValue.NULL_VALUE
					? value : coerceSnapshot(value, annotation.substring(0, annotation.length() - 1));
		}
		if (annotation.equals("Double") && value instanceof Long) return ((Long) value).doubleValue();
		if (annotation.startsWith("List<") && annotation.endsWith(">") && value instanceof List) {
			final List<Object> converted = new ArrayList<>();
			for (Object item : (List<?>) value) converted.add(coerceSnapshot(item, annotation.substring(5, annotation.length() - 1)));
			return converted;
		}
		final Map<String, String> definition = fields.get(annotation);
		if (definition != null && value instanceof Map) {
			final Map<String, Object> converted = new LinkedHashMap<>();
			((Map<?, ?>) value).forEach((name, field) -> converted.put((String) name, coerceSnapshot(field, definition.get(name))));
			return converted;
		}
		return value;
	}

	void validate(Object value, String annotation) {
		if (annotation == null || annotation.isEmpty()) return;
		if (annotation.endsWith("?")) {
			if (value == null || value == org.mtr.libraries.ui.com.google.protobuf.NullValue.NULL_VALUE || value == org.mtr.libraries.ui.dev.cel.common.values.NullValue.NULL_VALUE) return;
			validate(value, annotation.substring(0, annotation.length() - 1));
			return;
		}
		if (annotation.startsWith("List<") && annotation.endsWith(">") && value instanceof List) {
			for (Object item : (List<?>) value) validate(item, annotation.substring(5, annotation.length() - 1));
			return;
		}
		final Map<String, String> definition = fields.get(annotation);
		if (definition != null && value instanceof Map) {
			definition.forEach((name, type) -> validate(((Map<?, ?>) value).get(name), type));
			return;
		}
		final boolean valid;
		switch (annotation) {
			case "String": case "Color": valid = value instanceof String; break;
			case "Boolean": valid = value instanceof Boolean; break;
			case "Int": valid = value instanceof Long && (long) value >= Integer.MIN_VALUE && (long) value <= Integer.MAX_VALUE; break;
			case "Long": valid = value instanceof Long; break;
			case "Double": valid = value instanceof Double; break;
			default: valid = false;
		}
		if (!valid) throw new IllegalArgumentException("Expected UI value of type " + annotation + ", got " + (value == null ? "null" : value.getClass().getName()));
	}

	@Override
	public ImmutableList<CelType> types() {
		return ImmutableList.copyOf(records.values());
	}

	@Override
	public Optional<CelType> findType(String name) {
		return Optional.ofNullable(records.get(name));
	}
}
