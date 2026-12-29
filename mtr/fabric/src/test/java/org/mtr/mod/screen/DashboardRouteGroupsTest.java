package org.mtr.mod.screen;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DashboardRouteGroupsTest {
    private final List<DashboardListItem> routes = List.of(
            new DashboardListItem(11, "1号线|Line 1||Down", 0x123456),
            new DashboardListItem(12, "Airport Express", 0x123456),
            new DashboardListItem(13, "1号线|Line 1||Up", 0x123456),
            new DashboardListItem(14, "2号线||Branch", 0x123456)
    );

    @Test
    void expandsLineFamiliesWithoutChangingOriginalRouteIndices() {
        final var collapsed = DashboardRouteGroups.rows(routes, "", true, Set.of());
        assertEquals(3, collapsed.size());
        assertTrue(collapsed.get(0).isHeader());
        assertEquals("1号线|Line 1", collapsed.get(0).group());
        assertEquals(2, collapsed.get(0).groupSize());
        assertFalse(collapsed.get(1).isHeader());
        assertEquals(1, collapsed.get(1).dataIndex());
        assertTrue(collapsed.get(2).isHeader());

        final var expanded = DashboardRouteGroups.rows(routes, "", true, Set.of("1号线|Line 1"));
        assertEquals(List.of(0, 2, 1), expanded.stream().filter(row -> !row.isHeader()).map(DashboardRouteGroups.Row::dataIndex).toList());
        assertEquals("Up", DashboardRouteGroups.childName(routes.get(2).getName(false)));
    }

    @Test
    void filtersChildrenAndKeepsOrderedDepotInstructionsFlat() {
        final var filtered = DashboardRouteGroups.rows(routes, "up", true, Set.of("1号线|Line 1"));
        assertEquals(2, filtered.size());
        assertEquals(1, filtered.get(0).groupSize());
        assertEquals(2, filtered.get(1).dataIndex());

        final var remaining = DashboardRouteGroups.rows(List.of(routes.get(2)), "", true, Set.of());
        assertTrue(remaining.get(0).isHeader(), "Explicit line groups remain after selecting the other route");

        final var ordered = DashboardRouteGroups.rows(routes, "", false, Set.of());
        assertEquals(List.of(0, 1, 2, 3), ordered.stream().map(DashboardRouteGroups.Row::dataIndex).toList());
        assertTrue(ordered.stream().noneMatch(DashboardRouteGroups.Row::isHeader));
    }
}
