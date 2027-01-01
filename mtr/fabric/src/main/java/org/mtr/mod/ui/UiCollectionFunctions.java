package org.mtr.mod.ui;

import org.mtr.libraries.ui.dev.cel.common.CelFunctionDecl;
import org.mtr.libraries.ui.dev.cel.common.CelOverloadDecl;
import org.mtr.libraries.ui.dev.cel.common.types.ListType;
import org.mtr.libraries.ui.dev.cel.common.types.SimpleType;
import org.mtr.libraries.ui.dev.cel.common.types.TypeParamType;
import org.mtr.libraries.ui.dev.cel.runtime.CelFunctionBinding;

import java.util.*;

/** Collection operations that can work directly on immutable host snapshots. */
final class UiCollectionFunctions {
	private static final String FILTER_TEXT = "list_filter_text";

	static CelFunctionDecl declaration() {
		final ListType items = ListType.create(TypeParamType.create("T"));
		final ListType strings = ListType.create(SimpleType.STRING);
		return CelFunctionDecl.newFunctionDeclaration("filterText", CelOverloadDecl.newMemberOverload(FILTER_TEXT, items, items, strings, strings, strings));
	}

	static CelFunctionBinding binding() {
		return CelFunctionBinding.from(FILTER_TEXT, Arrays.asList(List.class, List.class, List.class, List.class), args ->
				filterText((List<?>) args[0], (List<?>) args[1], (List<?>) args[2], (List<?>) args[3]));
	}

	/** Match any text field by exact value or prefix, returning each matching record once in input order. */
	static List<?> filterText(List<?> items, List<?> fields, List<?> exact, List<?> prefixes) {
		if (exact.isEmpty() && prefixes.isEmpty()) return Collections.emptyList();
		final List<String[]> paths = new ArrayList<>();
		for (Object field : fields) paths.add(((String) field).split("\\."));
		final Set<?> exactValues = new HashSet<>(exact);
		final List<Object> result = new ArrayList<>();
		for (Object item : items) {
			for (String[] path : paths) {
				Object value = item;
				for (String key : path) value = value instanceof Map ? ((Map<?, ?>) value).get(key) : null;
				if (!(value instanceof String)) continue;
				final String text = ((String) value).trim();
				if (exactValues.contains(text) || startsWithAny(text, prefixes)) {
					result.add(item);
					break;
				}
			}
		}
		return Collections.unmodifiableList(result);
	}

	private static boolean startsWithAny(String text, List<?> prefixes) {
		for (Object prefix : prefixes) if (text.startsWith((String) prefix)) return true;
		return false;
	}

	private UiCollectionFunctions() {}
}
