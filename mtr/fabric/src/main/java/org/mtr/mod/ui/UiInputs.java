package org.mtr.mod.ui;

import java.util.*;

/** Common read-only values supplied by UI hosts. */
final class UiInputs {
	static Map<String, Object> clock(long now) {
		final Map<String, Object> clock = new HashMap<>();
		clock.put("seconds", now / 1000);
		clock.put("millis", now);
		return clock;
	}

	static Map<String, Object> translate(String raw) {
		final int separator = raw.indexOf("||");
		final Map<String, Object> name = new HashMap<>();
		name.put("raw", raw);
		name.put("variants", Arrays.asList((separator < 0 ? raw : raw.substring(0, separator)).split("\\|", -1)));
		name.put("description", separator < 0 ? org.mtr.libraries.ui.dev.cel.common.values.NullValue.NULL_VALUE : raw.substring(separator + 2));
		return name;
	}

	private UiInputs() {}
}
