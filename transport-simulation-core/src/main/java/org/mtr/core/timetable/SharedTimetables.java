package org.mtr.core.timetable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class SharedTimetables {
    private static final long DAY = 86_400;

    record Reference(String taskId, String line, String tripId, String number,
                     String depotId, String formation, long startSeconds) {}
    private record Vehicle(String depot, String formation) {}
    private record Duty(String depot, String number) {}
    private record Outing(String line, Vehicle vehicle, String number, String siding,
                          List<String> trips, long start, long end) {}

    private SharedTimetables() {}

    static List<Reference> references(JsonObject task) {
        Map<String, JsonObject> trips = new HashMap<>();
        for (var trip : task.getAsJsonArray("trips")) trips.put(value(trip.getAsJsonObject(), "id"), trip.getAsJsonObject());
        List<Reference> result = new ArrayList<>();
        for (var element : task.getAsJsonArray("operations")) {
            JsonObject operation = element.getAsJsonObject();
            for (var item : operation.getAsJsonArray("outings")) {
                for (var id : item.getAsJsonObject().getAsJsonArray("tripIds")) {
                    JsonObject trip = trips.get(id.getAsString());
                    if (trip == null) continue;
                    result.add(new Reference(value(task, "id"), value(task, "line"), id.getAsString(),
                            value(trip, "number"), value(operation, "depotId"), value(operation, "formation"),
                            trip.get("startSeconds").getAsLong()));
                }
            }
        }
        return result;
    }

    static Set<String> select(JsonObject task, String tripId, Set<String> previous) {
        JsonArray trips = task.getAsJsonArray("trips");
        JsonObject anchor = trips.asList().stream().map(JsonElement::getAsJsonObject)
                .filter(trip -> value(trip, "id").equals(tripId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("运行图中找不到该车次。"));
        Set<String> sections = ids(anchor.getAsJsonArray("sectionIds"));
        Set<String> selected = new LinkedHashSet<>(previous);
        for (var element : trips) {
            JsonObject trip = element.getAsJsonObject();
            if (!java.util.Collections.disjoint(sections, ids(trip.getAsJsonArray("sectionIds")))
                    || (sections.isEmpty() && value(trip, "routeId").equals(value(anchor, "routeId")))) {
                selected.add(value(trip, "id"));
            }
        }
        // Keep each duty intact when one of its trips falls inside the selected section.
        int count;
        do {
            count = selected.size();
            for (var operation : task.getAsJsonArray("operations")) {
                for (var element : operation.getAsJsonObject().getAsJsonArray("outings")) {
                    Set<String> outing = ids(element.getAsJsonObject().getAsJsonArray("tripIds"));
                    if (!java.util.Collections.disjoint(outing, selected)) selected.addAll(outing);
                }
            }
        } while (count != selected.size());
        return Set.copyOf(selected);
    }

    static JsonObject project(JsonObject task, Set<String> tripIds, boolean include) {
        JsonObject result = task.deepCopy();
        JsonArray trips = new JsonArray();
        JsonArray operations = new JsonArray();
        Set<String> sections = new HashSet<>();
        for (var element : task.getAsJsonArray("trips")) {
            JsonObject trip = element.getAsJsonObject();
            if (tripIds.contains(value(trip, "id")) != include) continue;
            trips.add(trip.deepCopy());
            sections.addAll(ids(trip.getAsJsonArray("sectionIds")));
        }
        for (var element : task.getAsJsonArray("operations")) {
            JsonObject operation = element.getAsJsonObject().deepCopy();
            JsonArray outings = new JsonArray();
            for (var item : operation.getAsJsonArray("outings")) {
                var outing = item.getAsJsonObject();
                var ids = ids(outing.getAsJsonArray("tripIds"));
                boolean selected = ids.stream().anyMatch(tripId -> tripIds.contains(tripId) == include);
                if (selected) outings.add(outing);
            }
            if (outings.isEmpty()) continue;
            operation.add("outings", outings);
            operations.add(operation);
        }
        JsonArray projectedSections = new JsonArray();
        if (task.has("sections")) {
            for (var section : task.getAsJsonArray("sections")) {
                if (sections.contains(value(section.getAsJsonObject(), "id"))) projectedSections.add(section.deepCopy());
            }
        }
        result.add("trips", trips);
        result.add("operations", operations);
        result.add("sections", projectedSections);
        return result;
    }

    static void check(List<JsonObject> changed, List<JsonObject> existing) {
        List<Outing> proposed = changed.stream().flatMap(task -> outings(task).stream()).toList();
        List<Outing> all = new ArrayList<>(existing.stream().flatMap(task -> outings(task).stream()).toList());
        for (Outing candidate : proposed) {
            if (candidate.end() < candidate.start()) {
                throw new IllegalArgumentException(label(candidate) + "的回库时刻早于出库时刻。");
            }
            for (Outing other : all) {
                if (!candidate.vehicle().equals(other.vehicle())
                        && candidate.trips().stream().anyMatch(other.trips()::contains)) {
                    throw new IllegalArgumentException(label(candidate) + "与" + label(other) + "为同一班次分配了不同编组。");
                }
                if (!candidate.vehicle().depot().equals(other.vehicle().depot())) continue;
                boolean sameVehicle = candidate.vehicle().equals(other.vehicle());
                boolean sameDuty = candidate.number().equals(other.number());
                if (sameVehicle != sameDuty) {
                    throw new IllegalArgumentException(label(candidate) + "与" + label(other)
                            + "的运用番号和编组号绑定不一致。");
                }
                if (!sameVehicle) continue;
                if (candidate.trips().equals(other.trips())) {
                    if (candidate.siding().equals(other.siding()) && candidate.start() == other.start()
                            && candidate.end() == other.end()) continue;
                    throw new IllegalArgumentException(label(candidate) + "与" + label(other)
                            + "引用同一趟出入库安排，但侧线或时刻不一致。");
                }
                if (overlaps(candidate, other)) {
                    throw new IllegalArgumentException(label(candidate) + "与" + label(other)
                            + "的出入库时段重叠。");
                }
            }
            all.add(candidate);
        }
    }

    static void checkSidings(JsonObject document, List<RailNetwork.DepotInfo> depots) {
        Map<String, RailNetwork.DepotInfo> byId = new HashMap<>();
        depots.forEach(depot -> byId.put(depot.id(), depot));
        for (var operation : document.getAsJsonArray("operations")) {
            JsonObject duty = operation.getAsJsonObject();
            RailNetwork.DepotInfo depot = byId.get(value(duty, "depotId"));
            for (var item : duty.getAsJsonArray("outings")) {
                String sidingId = value(item.getAsJsonObject(), "sidingId");
                var siding = depot == null ? null : depot.sidings().stream()
                        .filter(candidate -> candidate.id().equals(sidingId)).findFirst().orElse(null);
                if (siding == null || siding.cars() == 0 || siding.vehicleLimit() == 0) {
                    throw new IllegalArgumentException("运用「" + value(duty, "number") + " / "
                            + value(duty, "formation") + "」指定的车厂或侧线无法自动出车。");
                }
            }
        }
    }

    private static boolean overlaps(Outing a, Outing b) {
        if (a.end() == a.start() || b.end() == b.start()) return false;
        long aStart = Math.floorMod(a.start(), DAY);
        long bStart = Math.floorMod(b.start(), DAY);
        long aEnd = aStart + Math.min(DAY, a.end() - a.start());
        long bEnd = bStart + Math.min(DAY, b.end() - b.start());
        for (long offset : new long[]{-DAY, 0, DAY}) {
            if (aStart < bEnd + offset && bStart + offset < aEnd) return true;
        }
        return false;
    }

    private static List<Outing> outings(JsonObject task) {
        List<Outing> result = new ArrayList<>();
        for (var item : task.getAsJsonArray("operations")) {
            JsonObject operation = item.getAsJsonObject();
            var vehicle = new Vehicle(value(operation, "depotId"), value(operation, "formation"));
            for (var element : operation.getAsJsonArray("outings")) {
                var outing = element.getAsJsonObject();
                var tripIds = outing.getAsJsonArray(outing.has("throughTripIds") ? "throughTripIds" : "tripIds");
                result.add(new Outing(value(task, "line"), vehicle, value(operation, "number"), value(outing, "sidingId"),
                        tripIds.asList().stream().map(JsonElement::getAsString).toList(),
                        outing.get("depotDepartureSeconds").getAsLong(), outing.get("sidingReturnSeconds").getAsLong()));
            }
        }
        return result;
    }

    private static Set<String> ids(JsonArray array) {
        Set<String> ids = new LinkedHashSet<>();
        if (array != null) array.forEach(value -> ids.add(value.getAsString()));
        return ids;
    }

    private static String label(Outing outing) {
        return "「" + outing.line() + " / " + outing.number() + " / " + outing.vehicle().formation() + "」";
    }

    private static String value(JsonObject object, String key) {
        return object.get(key).getAsString();
    }
}
