package org.mtr.core.timetable;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import org.mtr.core.data.Route;
import org.mtr.core.data.TransportMode;
import org.mtr.core.simulation.Simulator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.CompletionException;

public final class EditorServer extends org.mtr.libraries.javax.servlet.http.HttpServlet {
    private static final long serialVersionUID = 1L;
    private static final org.apache.logging.log4j.Logger LOGGER = org.mtr.core.Main.LOGGER;
    private static final Gson JSON = new Gson();
    private static final int MAX_SESSIONS = 32;
    private static volatile long editorActivity;
    private static final List<String> ASSETS = List.of("rail-graph.html", "editor.js", "operations.js",
            "graph-model.js", "timetable-tools.js", "deadheads.js", "auto-assign.js", "workspace-sync.js",
            "occupancy/board.js", "occupancy/diagram.js");

    private record Session(Simulator simulator, String line, String depotId, Instant created,
                           Map<String, TaskStore.Imported> imported, Map<String, String> opened) {
        Session(Simulator simulator, String line, String depotId, Instant created) {
            this(simulator, line, depotId, created, new LinkedHashMap<>(), new LinkedHashMap<>());
        }

        synchronized String scope() {
            return imported.isEmpty() ? line : line + "," + String.join(",", imported.keySet());
        }
    }

    private final Map<String, Session> sessions = new LinkedHashMap<>();

    private TaskStore tasks;
    private final String worldKey;


    private Path devAssets;

    public EditorServer(Path world) {
        worldKey = UUID.nameUUIDFromBytes(world.toAbsolutePath().toString().getBytes(StandardCharsets.UTF_8)).toString();
        try {
            String assets = System.getProperty("mtrtimetable.editor.devAssets");
            devAssets = assets == null ? null : Path.of(assets).toRealPath();
            tasks = TaskStore.open(world);
            DepotTimetables.store = tasks;
        } catch (IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    public void stop() {
        editorActivity = 0;
        if (DepotTimetables.store == tasks) {
            DepotTimetables.store = null;
            DepotTimetables.resetDeploymentStatus();
        }
        tasks = null;
        synchronized (sessions) {
            sessions.clear();
        }
    }

    public java.util.concurrent.CompletableFuture<String> openSelectedRoutes(Simulator simulator, String routeIds) {
        return RailNetwork.onSimulator(simulator, () -> {
            if (routeIds.isBlank()) throw new IllegalArgumentException("请至少选择一条铁路路线。");
            var lines = new java.util.LinkedHashSet<String>();
            for (String id : routeIds.split(",")) {
                Route route = simulator.routeIdMap.get(Long.parseUnsignedLong(id));
                if (route == null || !route.isTransportMode(TransportMode.TRAIN)) {
                    throw new IllegalArgumentException("所选路线已不存在，请重新选择。");
                }
                String line = RailNetwork.lineName(route.getName());
                if (line.isEmpty()) throw new IllegalArgumentException("所选路线尚未命名。");
                lines.add(line);
            }
            return createLaunchLink(simulator, String.join(",", lines));
        });
    }

    // The operating system receives a regular URL. The HTTP redirect adds the
    // session fragment inside the browser, which avoids launchers dropping it.
    private String createLaunchLink(Simulator simulator, String line) {
        noteEditorActivity();
        String token = UUID.randomUUID().toString();
        synchronized (sessions) {
            if (sessions.size() == MAX_SESSIONS) {
                sessions.remove(sessions.keySet().iterator().next());
            }
            sessions.put(token, new Session(simulator, line, null, Instant.now()));
        }
        return "/timetable/launch/" + token;
    }

    private String createTaskLink(Simulator simulator, String depotId) {
        String token = UUID.randomUUID().toString();
        synchronized (sessions) {
            if (sessions.size() == MAX_SESSIONS) sessions.remove(sessions.keySet().iterator().next());
            sessions.put(token, new Session(simulator, "", depotId, Instant.now()));
        }
        return "/timetable/#session=" + token + "&view=tasks";
    }

    @Override
    protected void service(org.mtr.libraries.javax.servlet.http.HttpServletRequest request,
                           org.mtr.libraries.javax.servlet.http.HttpServletResponse response) throws IOException {

        try {
            response.setHeader("Cache-Control", "no-store");
            response.setHeader("X-Content-Type-Options", "nosniff");
            String path = request.getPathInfo() == null ? "/" : request.getPathInfo();
            String method = request.getMethod();
            if ("GET".equals(method) && path.startsWith("/launch/")) {
                String token = path.substring("/launch/".length());
                if (session(token) == null) {
                    json(response, 401, Map.of("error", "会话已失效，请从游戏重新打开编辑器。"));
                    return;
                }
                response.setHeader("Referrer-Policy", "no-referrer");
                response.sendRedirect("/timetable/#session=" + token);
                return;
            }
            String asset = "/".equals(path) ? "rail-graph.html" : path.substring(1);
            if ("GET".equals(method) && ASSETS.contains(asset)) {
                serveAsset(response, asset);
                return;
            }
            if (devAssets != null && "GET".equals(method)) {
                if ("/dev/revision".equals(path)) {
                    json(response, 200, Map.of("revision", revision()));
                    return;
                }
                if ("/live-reload.js".equals(path)) {
                    serveAsset(response, asset);
                    return;
                }
            }
            if (!path.startsWith("/api/")) {
                json(response, 404, Map.of("error", "找不到资源。"));
                return;
            }
            String token = request.getHeader("X-Editor-Session");
            Session session = session(token);
            if (session == null) {
                json(response, 401, Map.of("error", "会话已失效，请从游戏重新打开编辑器。"));
                return;
            }
            noteEditorActivity();
            if ("GET".equals(method) && "/api/updates".equals(path)) {
                json(response, 200, Map.of("revision", WorkspaceUpdates.revision(session.simulator())));
                return;
            }
            try {
                Object result;
                if ("GET".equals(method) && "/api/workspace".equals(path)) {
                    result = workspace(session);
                } else if ("GET".equals(method) && "/api/depots".equals(path)) {
                    result = RailNetwork.depots(session.simulator()).join();
                } else if ("GET".equals(method) && "/api/tasks".equals(path)) {
                    synchronized (session) {
                        var official = tasks.officialTasks(session.simulator().dimension, session.depotId()).stream()
                                .filter(task -> session.line().isEmpty() || RailNetwork.inScope(session.line(), task.get("line").getAsString()))
                                .toList();
                        if (session.depotId() == null) {
                            Map<String, String> opened = new LinkedHashMap<>();
                            RailNetwork.selectedLines(session.line()).forEach(line -> opened.put(line, ""));
                            for (JsonObject task : official) opened.put(task.get("line").getAsString(), task.get("id").getAsString());
                            opened.forEach(session.opened()::putIfAbsent);
                        }
                        result = official;
                    }
                } else if ("GET".equals(method) && "/api/shared-trips".equals(path) && !session.line().isEmpty()) {
                    result = tasks.latest(session.simulator().dimension).values().stream()
                            .filter(task -> !RailNetwork.inScope(session.line(), task.get("line").getAsString()))
                            .flatMap(task -> SharedTimetables.references(task).stream()).toList();
                } else if ("POST".equals(method) && "/api/shared-section".equals(path) && !session.line().isEmpty()) {
                    result = importSection(session, body(request));
                } else if ("POST".equals(method) && "/api/tasks".equals(path)) {
                    JsonObject body = body(request, 2 * 1024 * 1024);
                    JsonObject document = body.getAsJsonObject("document");
                    validateTask(document, session.line());
                    synchronized (session) {
                        Map<String, TaskStore.Imported> appliedImports = confirmedImports(session, body.getAsJsonObject("shared"));
                        var routeLines = RailNetwork.routeLines(session.simulator(), session.scope()).join();
                        SharedTimetables.checkSidings(document, RailNetwork.depots(session.simulator()).join());
                        for (var trip : document.getAsJsonArray("trips")) {
                            String line = routeLines.get(trip.getAsJsonObject().get("routeId").getAsString());
                            if (session.imported().containsKey(line) && !appliedImports.containsKey(line)) {
                                throw new IllegalArgumentException("请先完成「" + line + "」共享区间的加载。");
                            }
                        }
                        var saved = tasks.save(session.simulator().dimension, document,
                                routeLines, appliedImports, session.opened());
                        for (var task : saved) {
                            String line = task.get("line").getAsString();
                            String id = task.get("id").getAsString();
                            session.opened().put(line, id);
                            var source = appliedImports.get(line);
                            if (source != null) {
                                var visible = new java.util.HashSet<>(source.tripIds());
                                for (var item : document.getAsJsonArray("trips")) {
                                    var trip = item.getAsJsonObject();
                                    if (line.equals(routeLines.get(trip.get("routeId").getAsString()))) {
                                        visible.add(trip.get("id").getAsString());
                                    }
                                }
                                session.imported().put(line, new TaskStore.Imported(id, Set.copyOf(visible)));
                            }
                        }
                        WorkspaceUpdates.changed(session.simulator());
                        result = saved;
                    }
                } else if ("GET".equals(method) && "/api/task-mode".equals(path) && session.depotId() != null) {
                    result = RailNetwork.onSimulator(session.simulator(), () -> {
                        var depot = taskDepot(session);
                        return Map.of("depot", depot.getName(), "depotId", depot.getHexId(),
                                "nativeSchedule", DepotTimetables.hasNativeSchedule(depot),
                                "enabled", DepotTimetables.enabled(session.simulator(), depot));
                    }).join();
                } else if ("POST".equals(method) && "/api/task-mode".equals(path) && session.depotId() != null) {
                    JsonObject body = body(request);
                    String taskId = body.get("id").getAsString();
                    boolean enabled = body.get("enabled").getAsBoolean();
                    result = RailNetwork.onSimulator(session.simulator(), () -> {
                        var depot = taskDepot(session);
                        DepotTimetables.setEnabled(session.simulator(), depot, taskId, enabled);
                        return Map.of("enabled", DepotTimetables.enabled(session.simulator(), depot));
                    }).join();
                } else if ("POST".equals(method) && "/api/route".equals(path)) {
                    JsonObject body = body(request);
                    var platforms = body.getAsJsonArray("platforms").asList().stream()
                            .map(element -> element.getAsString()).toList();
                    Map<Integer, List<String>> passPlatforms = new LinkedHashMap<>();
                    if (body.has("passPlatforms")) {
                        body.getAsJsonObject("passPlatforms").entrySet().forEach(entry ->
                                passPlatforms.put(Integer.parseInt(entry.getKey()), entry.getValue().getAsJsonArray()
                                        .asList().stream().map(element -> element.getAsString()).toList()));
                    }
                    result = RailNetwork.override(session.simulator(), session.scope(), body.get("routeId").getAsString(),
                            platforms, passPlatforms).join();
                } else if ("POST".equals(method) && "/api/connection".equals(path)) {
                    JsonObject body = body(request);
                    result = RailNetwork.depotPath(session.simulator(), body.get("depotId").getAsString(),
                            body.get("sidingId").getAsString(), body.get("platformId").getAsString(),
                            body.get("outbound").getAsBoolean()).join();
                } else if ("POST".equals(method) && "/api/transfer".equals(path)) {
                    JsonObject body = body(request);
                    result = RailNetwork.transferPath(session.simulator(), body.get("fromPlatformId").getAsString(),
                            body.get("toPlatformId").getAsString(),
                            body.has("sidingId") ? body.get("sidingId").getAsString() : "").join();
                } else {
                    json(response, 404, Map.of("error", "找不到 API。"));
                    return;
                }
                json(response, 200, result);
            } catch (CompletionException exception) {
                Throwable cause = exception.getCause();
                if (cause instanceof IllegalArgumentException) {
                    json(response, 422, Map.of("error", cause.getMessage()));
                } else {
                    LOGGER.warn("Could not read timetable editor data", cause);
                    json(response, 503, Map.of("error", "暂时无法读取 MTR 数据，请重试。"));
                }
            } catch (IllegalArgumentException exception) {
                json(response, 400, Map.of("error", exception.getMessage() == null ? "请求参数无效。" : exception.getMessage()));
            } catch (JsonParseException | IllegalStateException | NullPointerException | ClassCastException | ArithmeticException exception) {
                json(response, 400, Map.of("error", "请求参数无效。"));
            }
        } catch (RuntimeException exception) {
            json(response, 400, Map.of("error", "请求参数无效。"));
        }
    }

    private static void noteEditorActivity() {
        editorActivity = System.nanoTime();
    }

    public static boolean editorRecentlyActive() {
        long lastActivity = editorActivity;
        return lastActivity != 0 && System.nanoTime() - lastActivity < java.util.concurrent.TimeUnit.SECONDS.toNanos(30);
    }

    private Map<String, Object> workspace(Session session) {
        var workspace = RailNetwork.workspace(session.simulator(), session.scope()).join();
        return Map.of("line", session.line(), "routes", workspace.routes(), "depots", workspace.depots(),
                "timeZone", java.time.ZoneId.systemDefault().getId(),
                "draftScope", List.of(worldKey, session.simulator().dimension, session.line()));
    }

    private static Map<String, TaskStore.Imported> confirmedImports(Session session, JsonObject shared) {
        Map<String, TaskStore.Imported> result = new LinkedHashMap<>();
        if (shared == null) return result;
        for (var item : shared.entrySet()) {
            var imported = session.imported().get(item.getKey());
            Set<String> ids = new java.util.HashSet<>();
            item.getValue().getAsJsonArray().forEach(id -> ids.add(id.getAsString()));
            if (imported == null || !imported.tripIds().containsAll(ids) || ids.isEmpty()) {
                throw new IllegalArgumentException("共享区间与当前会话不一致，请重新加载。");
            }
            result.put(item.getKey(), new TaskStore.Imported(imported.taskId(), Set.copyOf(ids)));
        }
        return result;
    }

    private Map<String, Object> importSection(Session session, JsonObject body) {
        String line = body.get("line").getAsString();
        String taskId = body.get("taskId").getAsString();
        String tripId = body.get("tripId").getAsString();
        synchronized (session) {
            var task = tasks.latest(session.simulator().dimension).get(line);
            if (task == null || !task.get("id").getAsString().equals(taskId)) {
                throw new IllegalArgumentException("这份运行图已更新，请刷新共享车次后重试。");
            }
            if (RailNetwork.inScope(session.line(), line)) throw new IllegalArgumentException("此线路已在当前会话中。");
            var prior = session.imported().get(line);
            if (prior != null && !prior.taskId().equals(taskId)) {
                throw new IllegalArgumentException("此会话加载的共享区间已更新，请重新打开后再合并。");
            }
            // Return the full current selection, so a retried import can recover a lost response.
            var selected = SharedTimetables.select(task, tripId, prior == null ? Set.of() : prior.tripIds());
            session.imported().put(line, new TaskStore.Imported(taskId, selected));
            try {
                return Map.of("workspace", workspace(session),
                        "task", SharedTimetables.project(task, selected, true));
            } catch (RuntimeException exception) {
                if (prior == null) session.imported().remove(line);
                else session.imported().put(line, prior);
                throw exception;
            }
        }
    }

    private static org.mtr.core.data.Depot taskDepot(Session session) {
        var depot = session.simulator().depotIdMap.get(RailNetwork.parseId(session.depotId()));
        if (depot == null || !depot.isTransportMode(TransportMode.TRAIN)) {
            throw new IllegalArgumentException("当前维度找不到该铁路车厂。");
        }
        return depot;
    }

    private Session session(String token) {
        synchronized (sessions) {
            Session session = sessions.get(token);
            return session != null && session.created().plus(Duration.ofHours(8)).isAfter(Instant.now()) ? session : null;
        }
    }

    private void serveAsset(org.mtr.libraries.javax.servlet.http.HttpServletResponse response, String asset) throws IOException {
        boolean html = asset.endsWith(".html");
        byte[] bytes;
        if (devAssets == null) {
            try (var resource = EditorServer.class.getResourceAsStream("/timetable/" + asset)) {
                if (resource == null) {
                    send(response, 404, "text/plain", new byte[0]);
                    return;
                }
                bytes = resource.readAllBytes();
            }
        } else {
            bytes = Files.readAllBytes(devAssets.resolve(asset));
            if (html) {
                String tag = "<script src=\"live-reload.js\" data-revision=\"" + revision() + "\"></script>";
                bytes = new String(bytes, StandardCharsets.UTF_8).replace("</body>", tag + "</body>")
                        .getBytes(StandardCharsets.UTF_8);
            }
        }
        send(response, 200, html ? "text/html" : "text/javascript", bytes);
    }

    private String revision() throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String asset : ASSETS) {
                digest.update(Files.readAllBytes(devAssets.resolve(asset)));
            }
            digest.update(Files.readAllBytes(devAssets.resolve("live-reload.js")));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static JsonObject body(org.mtr.libraries.javax.servlet.http.HttpServletRequest request) throws IOException {
        return body(request, 16 * 1024);
    }

    private static JsonObject body(org.mtr.libraries.javax.servlet.http.HttpServletRequest request, int maxBytes) throws IOException {
        byte[] bytes = request.getInputStream().readNBytes(maxBytes + 1);
        if (bytes.length > maxBytes) {
            throw new IllegalArgumentException("Request body too large");
        }
        return JSON.fromJson(new String(bytes, StandardCharsets.UTF_8), JsonObject.class);
    }

    private static void validateTask(JsonObject document, String line) {
        String documentLine = document == null || !document.has("line") ? null : document.get("line").getAsString();
        String format = document == null || !document.has("format") ? null : document.get("format").getAsString();
        int version = document == null || !document.has("version") ? -1 : document.get("version").getAsInt();
        if (document == null || !"mtr-timetable".equals(format)
                || version != 1 || line.isEmpty() || !line.equals(documentLine)
                || document.getAsJsonArray("trips") == null || document.getAsJsonArray("operations") == null) {
            throw new IllegalArgumentException("运行图任务文件无效或不属于当前线路。");
        }
    }

    private static void json(org.mtr.libraries.javax.servlet.http.HttpServletResponse response, int status, Object value) throws IOException {
        send(response, status, "application/json", JSON.toJson(value).getBytes(StandardCharsets.UTF_8));
    }

    private static void send(org.mtr.libraries.javax.servlet.http.HttpServletResponse response, int status, String type, byte[] bytes) throws IOException {
        response.setHeader("Content-Type", type + "; charset=utf-8");
        response.setStatus(status);
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
    }
}
