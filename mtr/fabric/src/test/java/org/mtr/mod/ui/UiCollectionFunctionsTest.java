package org.mtr.mod.ui;

import org.junit.jupiter.api.Test;
import org.mtr.core.data.Route;
import org.mtr.core.data.TransportMode;
import org.mtr.mod.client.MinecraftClientData;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class UiCollectionFunctionsTest {
	@Test
	void largeRouteListsUseGenericFieldMatchingAndReuseComputedValues() throws Exception {
		final UiPage page = new UiCompiler(null).load("test:ui/routes.mtrui", id ->
				"<UI params=\"allRoutes: List<RouteInfo>\">" +
						"<Let name=\"matches\" value={allRoutes.filterText(['name.raw','number'],['Express'],['Airport '])}/>" +
						"<String>{matches.map(r,r.number).join(',')}</String></UI>");
		page.validateHostInputs(UiTypes::defaultInputType);
		final List<Map<String, Object>> routes = new ArrayList<>();
		for (int i = 0; i < 6000; i++) routes.add(route(i, "Local " + i, "L" + i));
		routes.add(route(6000, "Airport West", "A"));
		routes.add(route(6001, "Express", "E"));
		routes.add(route(6002, "Airport Express", "Express"));
		final Map<String, Object> data = Collections.singletonMap("allRoutes", Collections.unmodifiableList(routes));
		final UiPage.Instance instance = page.new Instance();
		final List<List<Object>> first = instance.evaluate(data, 320, 120);
		assertEquals("A,E,Express", first.get(0).get(4));
		final long expressions = UiTexturePool.statistics()[0];
		assertEquals(first, instance.evaluate(data, 320, 120));
		assertEquals(expressions, UiTexturePool.statistics()[0]);
	}

	@Test
	void dashboardDataRequestsAreCoalescedAndRejectStaleResponses() {
		final MinecraftClientData data = new MinecraftClientData();
		assertTrue(data.beginListDataRequest(-1));
		assertFalse(data.beginListDataRequest(-2));
		assertTrue(data.acceptsListDataResponse(-1));
		assertFalse(data.acceptsListDataResponse(-2));
		data.markListDataLoaded();
		assertFalse(data.acceptsListDataResponse(-1));
		assertFalse(data.beginListDataRequest(-3));
		assertTrue(new MinecraftClientData().beginListDataRequest(-4));
	}

	@Test
	void routeInputPreservesRawMetadataAndStableSnapshotIdentity() {
		MinecraftClientData.reset();
		try {
			final MinecraftClientData data = MinecraftClientData.getDashboardInstance();
			data.markListDataLoaded();
			final Route route = new Route(TransportMode.TRAIN, data);
			route.setName("Airport|Airport||arbitrary;description");
			route.setRouteNumber("X/Y");
			route.setColor(0x123456);
			data.routes.add(route);
			data.sync();
			final List<Map<String, Object>> first = UiInputs.allRoutes();
			assertEquals("arbitrary;description", ((Map<?, ?>) first.get(0).get("name")).get("description"));
			assertEquals("X/Y", first.get(0).get("number"));
			data.sync();
			assertSame(first, UiInputs.allRoutes());
			route.setColor(0xabcdef);
			data.sync();
			assertEquals("#abcdef", UiInputs.allRoutes().get(0).get("color"));
			assertEquals("#123456", first.get(0).get("color"));
		} finally {
			MinecraftClientData.reset();
		}
	}

	private static Map<String, Object> route(long id, String name, String number) {
		return Map.of("id", id, "name", UiInputs.translate(name), "number", number, "color", "#123456", "hidden", false);
	}
}
