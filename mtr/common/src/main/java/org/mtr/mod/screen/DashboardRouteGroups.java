package org.mtr.mod.screen;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class DashboardRouteGroups {

    private DashboardRouteGroups() {}

    record Row(int dataIndex, @Nullable String group, int groupSize) {
        boolean isHeader() {
            return groupSize > 0;
        }
    }

    static List<Row> rows(List<DashboardListItem> data, String search, boolean grouped, Set<String> expanded) {
        final List<Row> result = new ArrayList<>();
        if (!grouped) {
            for (int i = 0; i < data.size(); i++) {
                if (matches(data.get(i), search)) result.add(new Row(i, null, 0));
            }
            return result;
        }

        // Group the full list before filtering so search results keep their family.
        final Map<String, List<Integer>> families = new LinkedHashMap<>();
        for (int i = 0; i < data.size(); i++) {
            families.computeIfAbsent(lineName(data.get(i).getName(false)), key -> new ArrayList<>()).add(i);
        }
        families.forEach((name, members) -> {
            final List<Integer> matching = members.stream().filter(index -> matches(data.get(index), search)).toList();
            if (matching.isEmpty()) return;
            if (name.isEmpty() || members.size() == 1 && !data.get(members.get(0)).getName(false).contains("||")) {
                matching.forEach(index -> result.add(new Row(index, null, 0)));
                return;
            }
            result.add(new Row(members.get(0), name, matching.size()));
            if (expanded.contains(name)) {
                matching.forEach(index -> result.add(new Row(index, name, 0)));
            }
        });
        return result;
    }

    static String lineName(String name) {
        int separator = name.indexOf("||");
        return (separator < 0 ? name : name.substring(0, separator)).strip();
    }

    static String childName(String name) {
        int separator = name.indexOf("||");
        if (separator < 0) return name;
        String suffix = name.substring(separator + 2).strip();
        return suffix.isEmpty() ? name : suffix;
    }

    private static boolean matches(DashboardListItem item, String search) {
        return item.getSearchText().toLowerCase(Locale.ROOT).contains(search);
    }
}
