package org.mtr.mod.ui;

import org.mtr.mod.block.PlatformDoorSettings;

import java.util.*;

/** Search and scroll model for the platform style picker, independent of Minecraft widgets. */
final class PlatformStyleList {
	static final int LIST_Y = 60, LIST_HEIGHT = 144;
	private static final int ROW_HEIGHT = 30, CATEGORY_HEIGHT = 14;
	private final List<Entry> entries = new ArrayList<>();

	PlatformStyleList(Map<String, String> styles, String query, String builtin, String custom) {
		final String search = query.trim().toLowerCase(Locale.ROOT);
		final String defaultStyle = styles.get(PlatformDoorSettings.DEFAULT_STYLE);
		if (defaultStyle != null && matches(PlatformDoorSettings.DEFAULT_STYLE, defaultStyle, search)) {
			entries.add(new Entry("", builtin, true));
			entries.add(new Entry(PlatformDoorSettings.DEFAULT_STYLE, defaultStyle, false));
		}
		final List<Map.Entry<String, String>> extras = new ArrayList<>();
		for (Map.Entry<String, String> style : styles.entrySet()) {
			if (!style.getKey().equals(PlatformDoorSettings.DEFAULT_STYLE) && matches(style.getKey(), style.getValue(), search)) extras.add(style);
		}
		extras.sort(Comparator.comparing((Map.Entry<String, String> entry) -> entry.getValue().toLowerCase(Locale.ROOT)).thenComparing(Map.Entry::getKey));
		if (!extras.isEmpty()) {
			entries.add(new Entry("", custom, true));
			extras.forEach(style -> entries.add(new Entry(style.getKey(), style.getValue(), false)));
		}
	}

	private static boolean matches(String id, String name, String query) {
		return id.toLowerCase(Locale.ROOT).contains(query) || name.toLowerCase(Locale.ROOT).contains(query);
	}

	int maxScroll() {
		int height = 0;
		int start = entries.size();
		while (start > 0 && height + entries.get(start - 1).height() <= LIST_HEIGHT) {
			height += entries.get(--start).height();
		}
		return start;
	}

	int clamp(int scroll) {
		return Math.max(0, Math.min(maxScroll(), scroll));
	}

	List<Map<String, Object>> rows(int scroll, String selected) {
		final List<Map<String, Object>> rows = new ArrayList<>();
		int y = LIST_Y;
		for (int i = clamp(scroll); i < entries.size(); i++) {
			final Entry entry = entries.get(i);
			if (y + entry.height() > LIST_Y + LIST_HEIGHT) break;
			final Map<String, Object> row = new HashMap<>();
			row.put("id", entry.id);
			row.put("name", entry.name);
			row.put("category", entry.category);
			row.put("selected", !entry.category && entry.id.equals(selected));
			row.put("y", (long) y);
			rows.add(row);
			y += entry.height();
		}
		return rows;
	}

	private static final class Entry {
		final String id, name;
		final boolean category;

		Entry(String id, String name, boolean category) {
			this.id = id;
			this.name = name;
			this.category = category;
		}

		int height() {
			return category ? CATEGORY_HEIGHT : ROW_HEIGHT;
		}
	}
}
