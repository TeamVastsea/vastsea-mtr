package org.mtr.core.timetable;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.LinkedHashSet;

/** Stores timetable documents in the world save, partitioned by dimension. */
final class TaskStore {
    private static final Gson JSON = new Gson();
    private final Path file;
    private final JsonObject root;

    record Imported(String taskId, Set<String> tripIds) {}
    record Refresh(List<JsonObject> active, List<JsonObject> latest) {}

    private TaskStore(Path file, JsonObject root) {
        this.file = file;
        this.root = root;
    }

    static TaskStore open(Path worldRoot) throws IOException {
        Path file = worldRoot.resolve("data").resolve("mtr_timetable_tasks.json");
        Files.createDirectories(file.getParent());
        JsonObject root;
        if (Files.exists(file)) {
            try {
                JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
                root = parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
            } catch (RuntimeException exception) {
                throw new IOException("无法读取运行图任务存档。", exception);
            }
        } else {
            root = new JsonObject();
        }
        return new TaskStore(file, root);
    }

    synchronized List<JsonObject> officialTasks(String dimension, String depotId) {
        var official = latest(dimension);
        if (depotId != null) {
            Set<String> activeLines = new LinkedHashSet<>();
            enabled(dimension, depotId).forEach(task -> activeLines.add(task.get("line").getAsString()));
            official.forEach((line, task) -> {
                if (activeLines.contains(line)) {
                    if (!task.has("enabledDepots")) task.add("enabledDepots", new JsonObject());
                    task.getAsJsonObject("enabledDepots").addProperty(depotId, true);
                }
            });
        }
        return List.copyOf(official.values());
    }

    synchronized List<JsonObject> enabled(String dimension, String depotId) {
        List<JsonObject> result = new ArrayList<>();
        for (JsonElement element : tasks(dimension)) {
            JsonObject task = element.getAsJsonObject();
            if (enabledAt(task, depotId)) result.add(copy(task));
        }
        return result;
    }

    synchronized boolean hasEnabled(String dimension, String depotId) {
        JsonObject modes = root.getAsJsonObject("_timetableModes");
        if (modes != null && modes.has(dimension) && modes.getAsJsonObject(dimension).has(depotId)) return true;
        for (JsonElement element : tasks(dimension)) {
            if (enabledAt(element.getAsJsonObject(), depotId)) return true;
        }
        return false;
    }

    synchronized Map<String, JsonObject> latest(String dimension) {
        Map<String, JsonObject> lines = new LinkedHashMap<>();
        for (var element : tasks(dimension)) {
            var task = element.getAsJsonObject();
            lines.put(task.get("line").getAsString(), task);
        }
        lines.replaceAll((line, task) -> task.deepCopy());
        return lines;
    }

    static boolean enabledAt(JsonObject task, String depotId) {
        return task.has("enabledDepots") && task.getAsJsonObject("enabledDepots").has(depotId);
    }

    synchronized List<JsonObject> applicable(String dimension, String depotId) {
        Map<String, JsonObject> byLine = new LinkedHashMap<>();
        for (var task : latest(dimension).values()) {
            if (usesDepot(task, depotId)) byLine.put(task.get("line").getAsString(), task);
        }
        for (var task : enabled(dimension, depotId)) {
            if (usesDepot(task, depotId)) byLine.put(task.get("line").getAsString(), task);
        }
        return List.copyOf(byLine.values());
    }

    synchronized boolean setDepotEnabled(String dimension, String depotId, boolean enable) throws IOException {
        List<JsonObject> selected = enable ? applicable(dimension, depotId) : List.of();
        return setActiveVersions(dimension, depotId, selected, enable);
    }

    synchronized Refresh prepareRefresh(String dimension, String depotId) {
        return new Refresh(enabled(dimension, depotId),
                latest(dimension).values().stream().filter(task -> usesDepot(task, depotId)).toList());
    }

    synchronized boolean hasPendingVersion(String dimension, String depotId) {
        // Status is polled by the dashboard, so avoid copying full timetable documents here.
        Map<String, JsonObject> latest = new LinkedHashMap<>();
        List<JsonObject> active = new ArrayList<>();
        for (var item : tasks(dimension)) {
            var task = item.getAsJsonObject();
            latest.put(task.get("line").getAsString(), task);
            if (enabledAt(task, depotId)) active.add(task);
        }
        return hasEnabled(dimension, depotId) && !versionIds(active).equals(versionIds(
                latest.values().stream().filter(task -> usesDepot(task, depotId)).toList()));
    }

    synchronized void applyRefresh(String dimension, String depotId, Refresh selected) throws IOException {
        if (!hasEnabled(dimension, depotId)) throw new IllegalArgumentException("发车计划已切换，请重新刷新。");
        Refresh current = prepareRefresh(dimension, depotId);
        if (!versionIds(current.active()).equals(versionIds(selected.active()))
                || !versionIds(current.latest()).equals(versionIds(selected.latest()))) {
            throw new IllegalArgumentException("准备刷新期间正式运行图已更新，请重新刷新。");
        }
        setActiveVersions(dimension, depotId, selected.latest(), true);
    }

    private static Set<String> versionIds(List<JsonObject> tasks) {
        return tasks.stream().map(task -> task.get("id").getAsString()).collect(java.util.stream.Collectors.toSet());
    }

    private boolean setActiveVersions(String dimension, String depotId, List<JsonObject> selected, boolean enabled) throws IOException {
        var otherDepots = new ArrayList<JsonObject>();
        for (var item : tasks(dimension)) {
            var task = item.getAsJsonObject();
            if (!enabledSomewhere(task)) continue;
            for (String otherDepot : task.getAsJsonObject("enabledDepots").keySet()) {
                if (!depotId.equals(otherDepot)) otherDepots.add(forDepot(task, otherDepot));
            }
        }
        SharedTimetables.check(selected.stream().map(task -> forDepot(task, depotId)).toList(), otherDepots);
        Set<String> selectedIds = versionIds(selected);
        JsonArray archive = tasks(dimension);
        JsonArray snapshot = archive.deepCopy();
        JsonElement modesSnapshot = root.has("_timetableModes") ? root.get("_timetableModes").deepCopy() : null;
        boolean modeChanged = hasEnabled(dimension, depotId) != enabled;
        Set<String> changedLines = new LinkedHashSet<>();
        for (var item : archive) {
            JsonObject task = item.getAsJsonObject();
            boolean wanted = selectedIds.contains(task.get("id").getAsString());
            if (enabledAt(task, depotId) == wanted) continue;
            changedLines.add(task.get("line").getAsString());
            if (wanted) {
                if (!task.has("enabledDepots")) task.add("enabledDepots", new JsonObject());
                task.getAsJsonObject("enabledDepots").addProperty(depotId, true);
            } else {
                task.getAsJsonObject("enabledDepots").remove(depotId);
            }
        }
        if (changedLines.isEmpty() && !modeChanged) return false;
        JsonObject modes = root.getAsJsonObject("_timetableModes");
        if (modes == null) {
            modes = new JsonObject();
            root.add("_timetableModes", modes);
        }
        JsonObject dimensionModes = modes.getAsJsonObject(dimension);
        if (dimensionModes == null) {
            dimensionModes = new JsonObject();
            modes.add(dimension, dimensionModes);
        }
        if (enabled) dimensionModes.addProperty(depotId, true);
        else dimensionModes.remove(depotId);
        try {
            retainOfficialAndActive(archive, changedLines);
            write();
            return true;
        } catch (IOException exception) {
            root.add(dimension, snapshot);
            if (modesSnapshot == null) root.remove("_timetableModes");
            else root.add("_timetableModes", modesSnapshot);
            throw exception;
        }
    }

    synchronized void setEnabled(String dimension, String depotId, String taskId, boolean enabled) throws IOException {
        JsonObject official = latest(dimension).values().stream()
                .filter(task -> taskId.equals(task.get("id").getAsString())).findFirst().orElseThrow(
                        () -> new IllegalArgumentException("正式运行图已更新，请重新打开任务列表。"));
        String line = official.get("line").getAsString();
        var selected = new ArrayList<>(enabled(dimension, depotId));
        selected.removeIf(task -> line.equals(task.get("line").getAsString()));
        if (enabled) selected.add(official);
        setActiveVersions(dimension, depotId, selected, enabled || hasEnabled(dimension, depotId));
    }

    synchronized List<JsonObject> save(String dimension, JsonObject document, Map<String, String> routeLines,
                            Map<String, Imported> imported, Map<String, String> opened) throws IOException {
        Map<String, JsonObject> byLine = new LinkedHashMap<>();
        Map<String, JsonObject> trips = new LinkedHashMap<>();
        for (JsonElement element : document.getAsJsonArray("trips")) {
            JsonObject trip = element.getAsJsonObject();
            String id = trip.get("id").getAsString();
            String line = routeLines.get(trip.get("routeId").getAsString());
            if (line == null || trips.putIfAbsent(id, trip) != null) {
                throw new IllegalArgumentException("有班次引用了范围外的交路，或班次 ID 重复。");
            }
            byLine.computeIfAbsent(line, name -> lineTask(document, name)).getAsJsonArray("trips").add(trip);
        }
        if (trips.isEmpty()) throw new IllegalArgumentException("运行图没有班次。");
        for (JsonElement element : document.getAsJsonArray("operations")) {
            JsonObject operation = element.getAsJsonObject();
            String depotId = operation.get("depotId").getAsString();
            RailNetwork.parseId(depotId);
            Map<String, JsonObject> perLine = new LinkedHashMap<>();
            for (JsonElement item : operation.getAsJsonArray("outings")) {
                JsonObject outing = item.getAsJsonObject();
                RailNetwork.parseId(outing.get("sidingId").getAsString());
                outing.get("depotDepartureSeconds").getAsBigDecimal().longValueExact();
                outing.get("sidingReturnSeconds").getAsBigDecimal().longValueExact();
                Map<String, JsonArray> idsByLine = new LinkedHashMap<>();
                for (JsonElement id : outing.getAsJsonArray("tripIds")) {
                    JsonObject trip = trips.get(id.getAsString());
                    if (trip == null) throw new IllegalArgumentException("运用引用了不存在的班次。");
                    idsByLine.computeIfAbsent(routeLines.get(trip.get("routeId").getAsString()), key -> new JsonArray()).add(id);
                }
                String firstLine = idsByLine.keySet().stream().findFirst().orElseThrow(
                        () -> new IllegalArgumentException("出入库安排没有班次。"));
                idsByLine.forEach((line, ids) -> {
                    JsonObject lineOuting = outing.deepCopy();
                    lineOuting.add("tripIds", ids);
                    if (idsByLine.size() > 1) {
                        lineOuting.add("throughTripIds", outing.getAsJsonArray("tripIds").deepCopy());
                        lineOuting.addProperty("departureLine", firstLine);
                    }
                    perLine.computeIfAbsent(line, key -> {
                        JsonObject lineOperation = operation.deepCopy();
                        lineOperation.add("outings", new JsonArray());
                        return lineOperation;
                    }).getAsJsonArray("outings").add(lineOuting);
                });
            }
            perLine.forEach((line, operationPart) -> byLine.get(line).getAsJsonArray("operations").add(operationPart));
        }
        imported.keySet().forEach(line -> byLine.computeIfAbsent(line, name -> lineTask(document, name)));
        JsonArray archive = tasks(dimension);
        JsonArray snapshot = archive.deepCopy();
        Map<String, JsonObject> latest = latest(dimension);
        for (String line : byLine.keySet()) {
            var previous = latest.get(line);
            String latestId = previous == null ? "" : previous.get("id").getAsString();
            String expected = opened.get(line);
            if (expected != null && !expected.equals(latestId)) {
                throw new IllegalArgumentException("「" + line + "」已被其他会话更新，请重新打开后合并。");
            }
        }
        String submission = UUID.randomUUID().toString();
        for (JsonObject task : byLine.values()) {
            if (document.has("sections")) {
                var sectionIds = new java.util.HashSet<String>();
                for (JsonElement trip : task.getAsJsonArray("trips")) {
                    var tripSections = trip.getAsJsonObject().getAsJsonArray("sectionIds");
                    if (tripSections != null) tripSections.forEach(id -> sectionIds.add(id.getAsString()));
                }
                JsonArray sections = new JsonArray();
                document.getAsJsonArray("sections").forEach(section -> {
                    if (sectionIds.contains(section.getAsJsonObject().get("id").getAsString())) sections.add(section);
                });
                task.add("sections", sections);
            }
            String line = task.get("line").getAsString();
            Imported source = imported.get(line);
            if (source != null) {
                var previous = latest.get(line);
                if (previous == null || !source.taskId().equals(previous.get("id").getAsString())) {
                    throw new IllegalArgumentException("「" + line + "」的共享区间已更新，请重新打开后再加载。");
                }
                JsonObject preserved = SharedTimetables.project(previous, source.tripIds(), false);
                for (String field : List.of("trips", "operations", "sections")) {
                    if (!task.has(field)) task.add(field, new JsonArray());
                    if ("trips".equals(field) || "sections".equals(field)) {
                        Set<String> present = new LinkedHashSet<>();
                        task.getAsJsonArray(field).forEach(item -> present.add(item.getAsJsonObject().get("id").getAsString()));
                        for (var item : preserved.getAsJsonArray(field)) {
                            if (present.add(item.getAsJsonObject().get("id").getAsString())) task.getAsJsonArray(field).add(item);
                        }
                        continue;
                    }
                    task.getAsJsonArray(field).addAll(preserved.getAsJsonArray(field));
                }
            }
            task.addProperty("id", UUID.randomUUID().toString());
            task.addProperty("submissionId", submission);
            task.addProperty("status", "未启用");
            task.addProperty("savedAt", Instant.now().toString());
        }
        var other = new ArrayList<JsonObject>();
        latest.forEach((line, task) -> { if (!byLine.containsKey(line)) other.add(task); });
        for (var element : archive) {
            var task = element.getAsJsonObject();
            if (!byLine.containsKey(task.get("line").getAsString()) && enabledSomewhere(task)
                    && other.stream().noneMatch(current -> current.get("id").equals(task.get("id")))) other.add(task);
        }
        SharedTimetables.check(new ArrayList<>(byLine.values()), other);
        byLine.values().forEach(archive::add);
        try {
            retainOfficialAndActive(archive, byLine.keySet());
            write();
        } catch (IOException exception) {
            root.add(dimension, snapshot);
            throw exception;
        }
        return byLine.values().stream().map(JsonObject::deepCopy).toList();
    }

    private static void retainOfficialAndActive(JsonArray archive, Set<String> changedLines) {
        // A deployed timetable remains available until the depot applies the saved timetable.
        Set<String> seen = new LinkedHashSet<>();
        for (int index = archive.size() - 1; index >= 0; index--) {
            var task = archive.get(index).getAsJsonObject();
            String line = task.get("line").getAsString();
            if (changedLines.contains(line) && !seen.add(line) && !enabledSomewhere(task)) archive.remove(index);
        }
    }

    private static boolean enabledSomewhere(JsonObject task) {
        return task.has("enabledDepots") && task.getAsJsonObject("enabledDepots").size() > 0;
    }

    private static JsonObject forDepot(JsonObject task, String depotId) {
        JsonObject view = new JsonObject();
        view.add("line", task.get("line"));
        JsonArray operations = new JsonArray();
        for (var operation : task.getAsJsonArray("operations")) {
            if (depotId.equals(operation.getAsJsonObject().get("depotId").getAsString())) operations.add(operation);
        }
        view.add("operations", operations);
        return view;
    }

    private static JsonObject lineTask(JsonObject document, String line) {
        JsonObject task = new JsonObject();
        for (String key : List.of("format", "version", "timeUnit", "railTiming")) {
            if (document.has(key)) task.add(key, document.get(key));
        }
        task.addProperty("line", line);
        task.add("trips", new JsonArray());
        task.add("operations", new JsonArray());
        return task;
    }

    private JsonArray tasks(String dimension) {
        JsonElement value = root.get(dimension);
        if (value != null && value.isJsonArray()) return value.getAsJsonArray();
        JsonArray tasks = new JsonArray();
        root.add(dimension, tasks);
        return tasks;
    }

    private static boolean usesDepot(JsonObject task, String depotId) {
        JsonArray operations = task.getAsJsonArray("operations");
        if (operations == null) return false;
        for (JsonElement element : operations) {
            if (depotId.equals(element.getAsJsonObject().get("depotId").getAsString())) return true;
        }
        return false;
    }

    private void write() throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, JSON.toJson(root) + "\n", StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static JsonObject copy(JsonObject object) {
        return JsonParser.parseString(object.toString()).getAsJsonObject();
    }
}
