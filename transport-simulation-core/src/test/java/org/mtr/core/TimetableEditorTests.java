package org.mtr.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mtr.core.data.Route;
import org.mtr.core.data.TransportMode;

import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class TimetableEditorTests {
    @Test
    void opensConfirmedGameRoutesDirectlyInEditor(@TempDir Path world) throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        Main main = new Main(world, port, true, false, null, "overworld");
        try {
            var simulator = main.getSimulator("overworld");
            var routeIds = new CompletableFuture<long[]>();
            simulator.run(() -> {
                Route first = new Route(TransportMode.TRAIN, simulator);
                first.setName("L1||Local");
                Route second = new Route(TransportMode.TRAIN, simulator);
                second.setName("L2||Express");
                simulator.routes.add(first);
                simulator.routes.add(second);
                simulator.sync();
                routeIds.complete(new long[]{first.getId(), second.getId()});
            });

            long[] ids = routeIds.get(10, TimeUnit.SECONDS);
            String firstId = Long.toUnsignedString(ids[0]);
            String secondId = Long.toUnsignedString(ids[1]);
            String base = "http://localhost:" + port + "/timetable/";
            HttpClient client = HttpClient.newHttpClient();

            assertEquals(200, get(client, base, "").statusCode());
            assertEquals(404, get(client, base + "scope.html", "").statusCode());
            assertEquals(401, get(client, base + "api/workspace", "invalid").statusCode());
            assertThrows(java.util.concurrent.ExecutionException.class, () ->
                    main.timetable.openSelectedRoutes(simulator, "").get(10, TimeUnit.SECONDS));

            String selectedRouteLink = main.timetable.openSelectedRoutes(simulator, secondId).get(10, TimeUnit.SECONDS);
            assertTrue(selectedRouteLink.startsWith("/timetable/launch/"));
            assertFalse(selectedRouteLink.contains("#"), "The external launcher receives a fragment-free URL");
            String token = launch(client, port, selectedRouteLink);
            JsonObject selected = JsonParser.parseString(get(client, base + "api/workspace", token).body()).getAsJsonObject();
            assertEquals("L2", selected.get("line").getAsString());
            assertEquals(1, selected.getAsJsonArray("routes").size());
            assertEquals(200, get(client, base + "api/updates", token).statusCode());

            String multipleRouteLink = main.timetable.openSelectedRoutes(simulator, firstId + "," + secondId).get(10, TimeUnit.SECONDS);
            String multipleToken = launch(client, port, multipleRouteLink);
            JsonObject multiple = JsonParser.parseString(get(client, base + "api/workspace", multipleToken).body()).getAsJsonObject();
            assertEquals("L1,L2", multiple.get("line").getAsString());
            assertEquals(2, multiple.getAsJsonArray("routes").size());
        } finally {
            main.stop();
        }
    }

    private static String launch(HttpClient client, int port, String link) throws Exception {
        var redirect = get(client, "http://localhost:" + port + link, "");
        assertEquals(302, redirect.statusCode());
        URI target = URI.create(redirect.headers().firstValue("Location").orElseThrow());
        assertEquals("/timetable/", target.getPath());
        assertTrue(target.getFragment().startsWith("session="));
        return target.getFragment().substring("session=".length());
    }

    private static HttpResponse<String> get(HttpClient client, String url, String token) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(url)).header("X-Editor-Session", token).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
