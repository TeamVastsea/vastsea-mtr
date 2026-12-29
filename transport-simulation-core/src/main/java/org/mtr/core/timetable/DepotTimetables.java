package org.mtr.core.timetable;

import com.google.gson.JsonObject;
import org.mtr.core.data.Depot;
import org.mtr.core.data.Position;
import org.mtr.core.data.Siding;
import org.mtr.core.data.Vehicle;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.core.data.VehiclePosition;
import org.mtr.core.simulation.Simulator;
import it.unimi.dsi.fastutil.objects.Object2ObjectAVLTreeMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class DepotTimetables {
    private static final ZoneId ZONE = ZoneId.systemDefault();
    private static final Map<Depot, Fleet> FLEETS = new ConcurrentHashMap<>();
    private static final Map<Siding, Fleet> CONTROLLED = new ConcurrentHashMap<>();
    static volatile TaskStore store;

    private static final class Fleet {
        final Simulator simulator;
        final Map<Siding, List<CompletableFuture<TimetableJourney>>> plans = new LinkedHashMap<>();
        final Map<Siding, Map<String, Running>> trains = new HashMap<>();
        final Map<Siding, Vehicle> parkedVehicles = new HashMap<>();
        final Map<TimetableJourney.Plan, Long> completed = new HashMap<>();
        final Map<Siding, Integer> clearingTicks = new HashMap<>();
        long deploymentTime;
        final List<CompletableFuture<TimetableJourney>> invalidPlans = new ArrayList<>();

        Fleet(Simulator simulator) { this.simulator = simulator; }

        java.util.stream.Stream<CompletableFuture<TimetableJourney>> preparations() {
            return java.util.stream.Stream.concat(plans.values().stream().flatMap(List::stream), invalidPlans.stream());
        }
    }

    private static final class Running {
        TimetableJourney journey;
        final Vehicle vehicle;
        final long occurrence;
        TimetableJourney.Frame frame;
        boolean manual;
        boolean reverseFormation;
        int nextCall;
        long platformArrivalAt;
        long time;
        long scheduledTime;
        long updatedAt;
        long doorReleaseAt;
        long arrivedAt;
        TimetableJourney.Point earlyAutomaticStop;
        double distance;
        double speed;
        double stop = Double.POSITIVE_INFINITY;

        Running(TimetableJourney journey, Vehicle vehicle, long occurrence) {
            this.journey = journey;
            this.vehicle = vehicle;
            this.occurrence = occurrence;
        }
    }

    public record Mode(boolean enabled, boolean realTime, boolean nativeSchedule, boolean available, boolean pendingVersion, String deployment) {}
    record Nearby(double distance, String message) {}

    private DepotTimetables() {}

    public static CompletableFuture<Mode> query(Simulator simulator, long depotId, Boolean enable, Boolean realTime, boolean reload, boolean mayManageTimetable) {
        if (simulator == null) return CompletableFuture.failedFuture(new IllegalArgumentException("MTR 模拟尚未就绪。"));
        return RailNetwork.onSimulator(simulator, () -> {
            Depot depot = simulator.depotIdMap.get(depotId);
            if (depot == null || !depot.isTransportMode(org.mtr.core.data.TransportMode.TRAIN) || store == null) throw new IllegalArgumentException("铁路车辆段或任务存档不可用。");
            boolean wasEnabled = enabled(simulator, depot);
            if (!mayManageTimetable && (Boolean.TRUE.equals(enable) || wasEnabled && (enable != null || reload))) {
                throw new IllegalArgumentException("需要管理员权限。");
            }
            if (reload) {
                if (!enabled(simulator, depot)) {
                    Depot.generateDepots(simulator, new ObjectArrayList<>(List.of(depot)));
                    return CompletableFuture.completedFuture(mode(simulator, depot, null, ""));
                }
                Fleet currentFleet = FLEETS.get(depot);
                var selection = store.prepareRefresh(simulator.dimension, depot.getHexId());
                Fleet candidate = buildFleet(simulator, depot, selection.latest());
                return CompletableFuture.allOf(candidate.preparations()
                                .toArray(CompletableFuture[]::new))
                        .handle((ignored, failure) -> {
                            if (failure != null) {
                                Throwable cause = failure;
                                while (cause instanceof java.util.concurrent.CompletionException && cause.getCause() != null) {
                                    cause = cause.getCause();
                                }
                                throw new IllegalArgumentException("刷新失败，车厂继续按当前运行图运行。" + cause.getMessage(), cause);
                            }
                            return ignored;
                        }).thenCompose(ignored -> RailNetwork.onSimulator(simulator, () -> {
                            if (currentFleet != FLEETS.get(depot)) {
                                throw new IllegalArgumentException("发车计划已切换，请重新刷新。");
                            }
                            try {
                                store.applyRefresh(simulator.dimension, depot.getHexId(), selection);
                            } catch (IOException exception) {
                                throw new UncheckedIOException(exception);
                            }
                            installFleet(depot, candidate, true);
                            return mode(simulator, depot, null, "已刷新运行图。");
                        }));
            }
            if (enable != null) {
                try {
                    boolean changed = store.setDepotEnabled(simulator.dimension, depot.getHexId(), enable);
                    if (realTime != null) {
                        depot.setUseRealTime(realTime);
                        depot.generatePlatformDirectionsAndWriteDeparturesToSidings();
                    }
                    if (changed) {
                        if (enable && !wasEnabled) installFleet(depot, buildFleet(simulator, depot, store.enabled(simulator.dimension, depot.getHexId())), true);
                        else refreshAndDeploy(simulator, depot);
                    }
                } catch (IOException exception) {
                    throw new UncheckedIOException(exception);
                }
            }
            return CompletableFuture.completedFuture(mode(simulator, depot, enable, ""));
        }).thenCompose(result -> result);
    }

    private static Mode mode(Simulator simulator, Depot depot, Boolean action, String feedback) {
        String dimension = simulator.dimension;
        String id = depot.getHexId();
        return new Mode(enabled(simulator, depot), depot.getUseRealTime(), hasNativeSchedule(depot), !store.applicable(dimension, id).isEmpty(),
                store.hasPendingVersion(dimension, id), feedback.isEmpty() ? status(FLEETS.get(depot), action) : feedback);
    }

    private static String status(Fleet fleet, Boolean action) {
        if (fleet == null) return Boolean.FALSE.equals(action) ? "运行图已停用。" : "";
        var plans = fleet.preparations().toList();
        long pending = plans.stream().filter(plan -> !plan.isDone()).count();
        long failures = plans.stream().filter(CompletableFuture::isCompletedExceptionally).count();
        int running = fleet.trains.values().stream().mapToInt(Map::size).sum();
        if (pending > 0) return "正在计算运行图路径 · 待完成 " + pending + " 项";
        if (plans.isEmpty()) return "运行图已启用｜暂无出库安排";
        if (failures == plans.size()) return "运行图路径不可用｜请检查出入库及站台";
        return (failures == 0 ? "运行图运行成功" : "运行图部分班次路径不可用")
                + "｜在途 " + running + " 列";
    }

    static boolean hasNativeSchedule(Depot depot) {
        if (!depot.getRealTimeDepartures().isEmpty() || depot.getRepeatInfinitely()) return true;
        for (int hour = 0; hour < 24; hour++) if (depot.getFrequency(hour) > 0) return true;
        return false;
    }

    public static boolean enabled(Simulator simulator, Depot depot) {
        TaskStore current = store;
        return current != null && current.hasEnabled(simulator.dimension, depot.getHexId());
    }

    static void setEnabled(Simulator simulator, Depot depot, String taskId, boolean enable) {
        try {
            store.setEnabled(simulator.dimension, depot.getHexId(), taskId, enable);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        refreshAndDeploy(simulator, depot);
    }

    static void resetDeploymentStatus() {
        CONTROLLED.clear();
        FLEETS.clear();
    }

    static void refreshAndDeploy(Simulator simulator, Depot depot) {
        installFleet(depot, enabled(simulator, depot)
                ? buildFleet(simulator, depot, store.enabled(simulator.dimension, depot.getHexId())) : null, false);
    }

    private static void installFleet(Depot depot, Fleet fleet, boolean restart) {
        Fleet previous = FLEETS.remove(depot);
        if (previous != null) {
            previous.plans.keySet().forEach(siding -> CONTROLLED.remove(siding, previous));
            if (fleet != null && !restart) {
                Map<TimetableJourney.Plan, TimetableJourney> ready = new HashMap<>();
                fleet.plans.values().stream().flatMap(List::stream)
                        .filter(future -> future.isDone() && !future.isCompletedExceptionally())
                        .map(future -> future.join()).forEach(journey -> ready.put(journey.plan, journey));
                previous.completed.forEach((plan, occurrence) -> {
                    if (ready.containsKey(plan)) fleet.completed.put(plan, occurrence);
                });
                previous.trains.forEach((siding, trains) -> trains.values().removeIf(running -> {
                    var replacement = ready.get(running.journey.plan);
                    if (replacement == null || !running.journey.sameDeployment(replacement)
                            || !sameVehicleSettings(running.vehicle.vehicleExtraData, siding)) return false;
                    running.journey = replacement;
                    fleet.trains.get(siding).put(replacement.plan.formation(), running);
                    return true;
                }));
            }
            previous.trains.values().forEach(trains -> trains.values().forEach(train -> retire(previous, train)));
            if (fleet != null) {
                previous.parkedVehicles.entrySet().removeIf(entry -> {
                    Siding siding = entry.getKey();
                    if (!fleet.plans.containsKey(siding) || !fleet.trains.get(siding).isEmpty()
                            || !entry.getValue().vehicleExtraData.immutableVehicleCars.equals(siding.getVehicleCars())) return false;
                    fleet.parkedVehicles.put(siding, entry.getValue());
                    return true;
                });
            }
            previous.parkedVehicles.values().forEach(vehicle -> retire(previous, vehicle));
            previous.parkedVehicles.clear();
        }
        if (fleet == null) {
            if (previous != null) WorkspaceUpdates.changed(previous.simulator);
            return;
        }
        if (restart) {
            fleet.deploymentTime = System.currentTimeMillis();
            fleet.plans.forEach((siding, plans) -> {
                if (siding.getIsManual() && plans.isEmpty()) return;
                var nativeVehicles = siding.getNativeVehicles();
                nativeVehicles.forEach(vehicle -> retire(fleet, vehicle));
                nativeVehicles.clear();
                // MTR rotates its occupancy buffers across simulation ticks.
                fleet.clearingTicks.put(siding, 2);
            });
        }
        fleet.plans.keySet().forEach(siding -> CONTROLLED.put(siding, fleet));
        FLEETS.put(depot, fleet);
        WorkspaceUpdates.changed(fleet.simulator);
    }

    private static boolean sameVehicleSettings(VehicleExtraData extra, Siding siding) {
        if (extra.getIsManualAllowed() != siding.getIsManual() || !extra.immutableVehicleCars.equals(siding.getVehicleCars())) {
            return false;
        }
        return !siding.getIsManual() || (extra.getMaxManualSpeed() == siding.getMaxManualSpeed()
                && extra.getManualToAutomaticTime() == siding.getManualToAutomaticTime());
    }

    private static Fleet buildFleet(Simulator simulator, Depot depot, List<JsonObject> tasks) {
        var fleet = new Fleet(simulator);
        for (Siding siding : depot.savedRails) {
            if (!siding.isTransportMode(org.mtr.core.data.TransportMode.TRAIN)) continue;
            fleet.plans.put(siding, new ArrayList<>());
            fleet.trains.put(siding, new LinkedHashMap<>());
        }
        Map<String, JsonObject> trips = new HashMap<>();
        for (var task : tasks) {
            for (var item : task.getAsJsonArray("trips")) {
                var trip = item.getAsJsonObject();
                trips.put(trip.get("id").getAsString(), trip);
            }
        }
        Map<TimetableJourney.LegKey, CompletableFuture<List<org.mtr.core.data.PathData>>> paths = new HashMap<>();
        for (var task : tasks) {
            String line = task.get("line").getAsString();
            for (var item : task.getAsJsonArray("operations")) {
                var operation = item.getAsJsonObject();
                if (!depot.getHexId().equals(operation.get("depotId").getAsString())) continue;
                for (var entry : operation.getAsJsonArray("outings")) {
                    var outing = entry.getAsJsonObject();
                    if (outing.has("departureLine") && !line.equals(outing.get("departureLine").getAsString())) continue;
                    long sidingId = RailNetwork.parseId(outing.get("sidingId").getAsString());
                    Siding siding = simulator.sidingIdMap.get(sidingId);
                    if (!fleet.plans.containsKey(siding) || siding.getVehicleCars().isEmpty()) {
                        fleet.invalidPlans.add(CompletableFuture.failedFuture(
                                new IllegalArgumentException("运行图引用的侧线已失效或未配车。")));
                        continue;
                    }
                    var ids = outing.getAsJsonArray(outing.has("throughTripIds") ? "throughTripIds" : "tripIds");
                    var ordered = ids.asList().stream().map(id -> trips.get(id.getAsString())).toList();
                    if (ordered.isEmpty() || ordered.stream().anyMatch(java.util.Objects::isNull)) {
                        fleet.plans.get(siding).add(CompletableFuture.failedFuture(new IllegalArgumentException("接续班次不完整。")));
                        continue;
                    }
                    var points = TimetableJourney.points(ordered);
                    if (points.isEmpty()) continue;
                    var plan = new TimetableJourney.Plan(line, operation.get("formation").getAsString(),
                            operation.get("number").getAsString(), sidingId,
                            outing.get("depotDepartureSeconds").getAsLong() * 1_000,
                            outing.get("sidingReturnSeconds").getAsLong() * 1_000, points, TimetableJourney.passes(ordered));
                    fleet.plans.get(siding).add(TimetableJourney.build(simulator, plan, siding, paths));
                }
            }
        }
        return fleet;
    }

    public static void restore(Simulator simulator) {
        if (store == null) return;
        for (Depot depot : simulator.depots) {
            if (enabled(simulator, depot) && !FLEETS.containsKey(depot)) refreshAndDeploy(simulator, depot);
        }
    }

    public static boolean controls(Siding siding) {
        Fleet fleet = CONTROLLED.get(siding);
        return fleet != null && (!siding.getIsManual() || !fleet.plans.get(siding).isEmpty());
    }

    public static List<Vehicle> vehicles(Siding siding) {
        Fleet fleet = CONTROLLED.get(siding);
        if (fleet == null) return List.of();
        final Vehicle parked = fleet.parkedVehicles.get(siding);
        if (parked != null) return List.of(parked);
        return fleet.trains.get(siding).values().stream().map(train -> train.vehicle).toList();
    }

    public static void releaseParkedVehicle(Siding siding) {
        Fleet fleet = CONTROLLED.get(siding);
        if (fleet != null) releaseParkedVehicle(fleet, siding);
    }

    private static void releaseParkedVehicle(Fleet fleet, Siding siding) {
        Vehicle parked = fleet.parkedVehicles.remove(siding);
        if (parked != null) retire(fleet, parked);
    }

    private static void updateParkedVehicle(Fleet fleet, Siding siding, long millisElapsed,
            ObjectArrayList<Object2ObjectAVLTreeMap<Position, Object2ObjectAVLTreeMap<Position, VehiclePosition>>> positions) {
        Vehicle parked = fleet.parkedVehicles.get(siding);
        if (parked != null && !parked.vehicleExtraData.immutableVehicleCars.equals(siding.getVehicleCars())) {
            releaseParkedVehicle(fleet, siding);
            parked = null;
        }
        if (parked == null) {
            parked = siding.createTimetableParkedVehicle();
            if (parked == null) return;
            fleet.parkedVehicles.put(siding, parked);
        }
        // The stationary vehicle has only the siding rail and is never dispatched
        // by the native scheduler. Simulate it to publish the regular vehicle update.
        parked.simulate(millisElapsed, positions, null);
    }

    public record CabRow(String station, boolean stops, boolean passed, long arrival, long departure) {
        public static final long NO_TIME = Long.MIN_VALUE;
    }
    public record CabService(String line, String trip, String formation, String destination) {}
    public record CabTimetable(long vehicle, long clock, boolean atStation, long departureIn, CabService service,
                               List<CabRow> rows) {}

    public static CompletableFuture<CabTimetable> cabTimetable(Simulator simulator, long sidingId, long vehicleId,
                                                                 java.util.UUID player) {
        if (simulator == null) return CompletableFuture.completedFuture(null);
        return RailNetwork.onSimulator(simulator, () -> {
            Siding siding = simulator.sidingIdMap.get(sidingId);
            if (siding == null || !simulator.isRiding(player, vehicleId)) return null;
            Fleet fleet = CONTROLLED.get(siding);
            if (fleet == null || fleet.simulator != simulator) return null;
            for (var running : fleet.trains.get(siding).values()) {
                if (running.vehicle.getId() == vehicleId && running.vehicle.vehicleExtraData.getIsManualAllowed()) {
                    return cabTimetable(simulator, running);
                }
            }
            return null;
        });
    }

    private static CabTimetable cabTimetable(Simulator simulator, Running running) {
        var journey = running.journey;
        int current = running.nextCall;
        var stops = journey.stops();
        boolean atStation = current < stops.size() && running.platformArrivalAt != 0 && running.speed == 0;
        List<CabRow> rows = new ArrayList<>();
        long departureIn = -1;
        var points = journey.plan.points();
        int first = current;
        if (first < stops.size()) {
            if (points.get(first).joinsTrips() && running.platformArrivalAt == 0) first = Math.max(0, first - 1);
            while (first > 0 && !points.get(first).startsTrip()) first--;
        }
        var service = cabService(simulator, journey, first);
        for (int i = first; i < stops.size(); i++) {
            var mark = stops.get(i);
            var call = mark.point();
            var planned = points.get(i);
            boolean terminal = planned.endsTrip() || planned.joinsTrips() && i != first;
            if (i > first) {
                var prior = points.get(i - 1);
                double start = stops.get(i - 1).distance();
                for (var pass : journey.plan.passes()) {
                    if (!pass.number().equals(prior.number()) || pass.routeId() != prior.routeId()
                            || pass.time() < prior.leave() || pass.time() > planned.come()) continue;
                    var station = simulator.stationIdMap.get(pass.station());
                    if (station != null) {
                        boolean passedLeg = i < current || i == current && running.platformArrivalAt != 0;
                        double distance = passedLeg || i > current ? start : journey.passDistance(station, start, mark.distance());
                        if (Double.isFinite(distance)) {
                            rows.add(new CabRow(station.getName(), false, passedLeg || i == current && distance <= running.distance,
                                    pass.time(), CabRow.NO_TIME));
                        }
                    }
                }
            }
            var platform = simulator.platformIdMap.get(call.platform());
            rows.add(new CabRow(platform == null ? Long.toHexString(call.platform()) : platform.getStationName(),
                    true, i < current, i == first && planned.startsTrip() ? CabRow.NO_TIME : planned.come(),
                    terminal ? CabRow.NO_TIME : planned.leave()));
            if (terminal) break;
            if (i == current && atStation) {
                departureIn = Math.max(0, planned.leave() - running.scheduledTime);
            }
        }
        return new CabTimetable(running.vehicle.getId(), TimetableJourney.clock(System.currentTimeMillis(), ZONE),
                atStation, departureIn, service, List.copyOf(rows));
    }

    private static CabService cabService(Simulator simulator, TimetableJourney journey, int first) {
        var plan = journey.plan;
        if (first >= plan.points().size()) return new CabService("", "", plan.formation(), "");
        var point = plan.points().get(first);
        var route = simulator.routeIdMap.get(point.routeId());
        String line = (route == null ? plan.line() : route.getName()).replaceAll("[ |]+", " ").strip();
        return new CabService(line, point.number(), plan.formation(),
                point.destination(simulator, route));
    }

    public static void appendArrivals(Simulator simulator, long platformId, long limit,
            it.unimi.dsi.fastutil.objects.ObjectArrayList<org.mtr.core.operation.ArrivalResponse> results) {
        var platform = simulator.platformIdMap.get(platformId);
        if (platform == null) return;
        long now = System.currentTimeMillis();
        long clock = TimetableJourney.clock(now, ZONE);
        long simulatorNow = simulator.getCurrentMillis();
        for (Fleet fleet : FLEETS.values()) {
            if (fleet.simulator != simulator) continue;
            for (var sidingPlans : fleet.plans.entrySet()) {
                var siding = sidingPlans.getKey();
                if (siding.getVehicleCars().isEmpty()) continue;
                List<org.mtr.core.operation.ArrivalResponse> scheduled = new ArrayList<>();
                for (var future : sidingPlans.getValue()) {
                    if (!future.isDone() || future.isCompletedExceptionally()) continue;
                    var journey = future.getNow(null);
                    var running = fleet.trains.get(siding).get(journey.plan.formation());
                    if (running != null && running.journey != journey) running = null;
                    var predictions = predictStops(journey, running, now, clock, simulatorNow);
                    for (int i = 0; i < predictions.size(); i++) {
                        var stop = journey.stops().get(i);
                        var call = stop.point();
                        if (call.platform() != platformId) continue;
                        var prediction = predictions.get(i);
                        var route = simulator.routeIdMap.get(call.routeId());
                        if (route == null) continue;
                        var entry = new org.mtr.core.operation.ArrivalResponse(
                                call.destination(simulator, route),
                                prediction.arrival(), prediction.departure(), prediction.deviation(),
                                prediction.realtime(), 0,
                                call.endsTrip() ? route.getRoutePlatforms().size() - 1 : call.routeStopIndex(),
                                route, platform);
                        entry.setCarDetails(siding.getVehicleCars());
                        scheduled.add(entry);
                    }
                }
                scheduled.stream().sorted().limit(limit > 0 ? limit : scheduled.size()).forEach(results::add);
            }
        }
    }

    private record StopPrediction(long arrival, long departure, long deviation, boolean realtime) {}

    private static List<StopPrediction> predictStops(TimetableJourney journey, Running running,
            long now, long clock, long simulatorNow) {
        var stops = journey.stops();
        int next = running == null ? stops.size() : running.manual
                ? running.nextCall : journey.firstStopLeavingAfter(running.time);
        long offset = simulatorNow - (running == null ? journey.planTime(clock) : running.scheduledTime);
        long previousDeparture = 0;
        List<StopPrediction> predictions = new ArrayList<>(stops.size());
        for (int i = 0; i < stops.size(); i++) {
            var stop = stops.get(i);
            var call = stop.point();
            long arrival = offset + call.come();
            long departure = offset + call.leave();
            long dwell = call.leave() - call.come();
            if (i < next) {
                if (departure < simulatorNow || running != null) {
                    long cycles = Math.max(1, 1 + Math.floorDiv(simulatorNow - departure - 1, TimetableJourney.DAY));
                    arrival += cycles * TimetableJourney.DAY;
                    departure += cycles * TimetableJourney.DAY;
                }
                predictions.add(new StopPrediction(arrival, departure, 0, false));
                continue;
            }
            long scheduledArrival = arrival;
            if (i == next) {
                long doorWait = Math.max(0, running.doorReleaseAt - now);
                boolean arrived = running.manual ? running.platformArrivalAt != 0 : running.time >= call.come();
                if (arrived) {
                    long arrivedAt = running.manual ? running.platformArrivalAt : running.arrivedAt;
                    arrival = simulatorNow - Math.max(0, now - arrivedAt);
                    long dwellLeft = running.manual ? 0 : call.leave() - running.time;
                    departure = Math.max(departure, simulatorNow + Math.max(dwellLeft, doorWait));
                } else {
                    double cruise = running.manual ? Double.POSITIVE_INFINITY : stop.cruise();
                    arrival = simulatorNow + doorWait + journey.travelMillis(running.distance, stop.distance(),
                            running.speed, cruise);
                    departure = Math.max(departure, arrival + dwell);
                }
            } else {
                arrival = previousDeparture + stop.travelMillis();
                departure = Math.max(departure, arrival + dwell);
            }
            previousDeparture = departure;
            predictions.add(new StopPrediction(arrival, departure, arrival - scheduledArrival, true));
        }
        return predictions;
    }

    public static void tick(Siding siding, long millisElapsed, ObjectArrayList<Object2ObjectAVLTreeMap<Position,
            Object2ObjectAVLTreeMap<Position, VehiclePosition>>> positions) {
        Fleet fleet = CONTROLLED.get(siding);
        if (fleet == null) return;
        if (siding.area == null || siding.getVehicleCars().isEmpty()) {
            releaseParkedVehicle(fleet, siding);
            return;
        }
        Integer clearing = fleet.clearingTicks.get(siding);
        if (clearing != null && clearing > 0) {
            fleet.clearingTicks.put(siding, clearing - 1);
            Vehicle parked = fleet.parkedVehicles.get(siding);
            if (parked != null) parked.simulate(millisElapsed, positions, null);
            return;
        }
        // MTR advances its own clock in steps when catching up. Timetable seconds
        // represent wall-clock seconds, including during that catch-up.
        long now = System.currentTimeMillis();
        long placementTime = clearing == null ? now : fleet.deploymentTime;
        fleet.clearingTicks.remove(siding);
        long clock = TimetableJourney.clock(placementTime, ZONE);
        Map<String, TimetableJourney> due = new LinkedHashMap<>();
        for (var future : fleet.plans.get(siding)) {
            if (!future.isDone() || future.isCompletedExceptionally()) continue;
            var journey = future.getNow(null);
            long time = journey.planTime(clock);
            long occurrence = placementTime - (time - journey.plan.out());
            if (time >= journey.returnTime() || fleet.completed.getOrDefault(journey.plan, Long.MIN_VALUE) >= occurrence) continue;
            due.merge(journey.plan.formation(), journey, (a, b) -> a.planTime(clock) - a.plan.out()
                    <= b.planTime(clock) - b.plan.out() ? a : b);
        }
        Map<String, Running> trains = fleet.trains.get(siding);
        trains.forEach((formation, running) -> {
            if (running.time < running.journey.returnTime()) due.put(formation, running.journey);
        });
        trains.entrySet().removeIf(entry -> {
            Running running = entry.getValue();
            if (running.time < running.journey.returnTime() && due.get(entry.getKey()) == running.journey) return false;
            fleet.completed.put(running.journey.plan, running.occurrence);
            if (due.get(entry.getKey()) == running.journey) {
                long occurrence = now - (running.journey.planTime(clock) - running.journey.plan.out());
                if (occurrence <= running.occurrence) due.remove(entry.getKey());
            }
            retire(fleet, running);
            return true;
        });
        var ordered = due.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, TimetableJourney>>comparingLong(
                        entry -> entry.getValue().plan.out() - entry.getValue().planTime(clock))
                        .thenComparing(Map.Entry::getKey)).toList();
        for (var entry : ordered) {
            Running running = trains.get(entry.getKey());
            if (running == null) {
                if (!siding.getIsUnlimited() && trains.size() >= siding.getMaxVehicles()) continue;
                if (fleet.trains.values().stream().anyMatch(other -> {
                    var active = other.get(entry.getKey());
                    return active != null && active.time < active.journey.returnTime();
                })) continue;
                var journey = entry.getValue();
                long depotId = siding.area.getId();
                var data = VehicleExtraData.create(depotId, siding.getId(), siding.getRailLength(), siding.getVehicleCars(),
                        journey.outbound, journey.service, journey.inbound, journey.outbound.get(0),
                        false, journey.acceleration(), journey.deceleration(), siding.getIsManual(),
                        siding.getMaxManualSpeed(), siding.getManualToAutomaticTime());
                Vehicle parked = fleet.parkedVehicles.get(siding);
                if (parked != null && !parked.vehicleExtraData.immutableVehicleCars.equals(siding.getVehicleCars())) {
                    releaseParkedVehicle(fleet, siding);
                    parked = null;
                }
                Vehicle vehicle = parked == null ? new Vehicle(data, siding, siding.getTransportMode(), fleet.simulator) : parked;
                long time = journey.planTime(clock);
                running = new Running(journey, vehicle, placementTime - (time - journey.plan.out()));
                running.time = parked == null ? time : journey.plan.out();
                running.scheduledTime = time + (now - placementTime);
                running.updatedAt = now;
                var initial = journey.frame(running.time, data.getTotalVehicleLength());
                if (initial == null) continue;
                if (!initial.moving()) running.arrivedAt = now;
                var positioning = vehicle;
                // Avoid placing a train inside an occupied section when loading a timetable mid-service.
                double initialDistance = Math.min(initial.stopDistance(),
                        journey.initialDistance(initial.distance(), data.getTotalVehicleLength()));
                if (parked != null) {
                    running.reverseFormation = parked.getReversed() ^
                            (parked.vehicleExtraData.immutablePath.get(0).reversePositions != data.immutablePath.get(0).reversePositions);
                    if (!parked.dispatchTimetable(data, now, positions)) continue;
                    running.distance = initialDistance;
                    fleet.parkedVehicles.remove(siding);
                } else if (positioning.timetable$canPlace(initialDistance, positions)) {
                    running.distance = initialDistance;
                } else {
                    running.time = journey.plan.out();
                    running.arrivedAt = 0;
                    running.distance = journey.frame(running.time, data.getTotalVehicleLength()).distance();
                    if (!positioning.timetable$canPlace(running.distance, positions)) continue;
                }
                if (parked == null) vehicle.startUp(-2, now);
                trains.put(entry.getKey(), running);
            }
            var frame = advance(running, now, positions);
            if (frame == null) continue;
            if (!running.manual && running.vehicle.vehicleExtraData.getIsManualAllowed()) updatePlatformProgress(running, now);
            if (running.frame == null || !frame.call().equals(running.frame.call()) || frame.doors() != running.frame.doors()) {
                var extra = running.vehicle.vehicleExtraData;
                extra.timetable$tripNumber(frame.call().number());
                extra.timetable$line(running.journey.plan.line());
                extra.timetable$routeId(frame.call().routeId());
                extra.timetable$platform(frame.call().platform());
                var platform = fleet.simulator.platformIdMap.get(frame.call().platform());
                if (platform != null) {
                    var station = platform.area;
                    extra.timetable$station(platform.getStationName());
                    extra.timetable$nextStation(platform.getStationName());
                    extra.timetable$stationId(station == null ? 0 : station.getId());
                    extra.timetable$nextStationId(station == null ? 0 : station.getId());
                }
                var route = fleet.simulator.routeIdMap.get(frame.call().routeId());
                extra.timetable$destination(frame.call().destination(fleet.simulator, route));
                extra.timetable$number(route == null ? "" : route.getRouteNumber());
                if (route != null) extra.timetable$color(route.getColor());
            }
            if (!running.manual) {
                var extra = running.vehicle.vehicleExtraData;
                if (frame.doors() != (extra.getDoorMultiplier() > 0)) {
                    if (frame.doors()) extra.openDoors();
                    else {
                        extra.closeDoors();
                        running.doorReleaseAt = now + TimetableJourney.DOOR_CLOSE_MILLIS;
                    }
                }
            }
            running.vehicle.timetable$publish(
                    running.distance, running.speed, running.manual ? frame.reversed() : running.journey.reversedAt(running.distance) ^ running.reverseFormation,
                    Math.min(running.stop, frame.stopDistance()), positions.get(1));
            running.frame = frame;
        }
        if (trains.isEmpty()) updateParkedVehicle(fleet, siding, millisElapsed, positions);
        else releaseParkedVehicle(fleet, siding);
    }

    private static TimetableJourney.Frame advance(Running running, long now,
            ObjectArrayList<Object2ObjectAVLTreeMap<Position, Object2ObjectAVLTreeMap<Position, VehiclePosition>>> positions) {
        long wallElapsed = Math.max(0, now - running.updatedAt);
        long elapsed = Math.min(250, wallElapsed);
        running.updatedAt = now;
        running.scheduledTime += wallElapsed;
        var journey = running.journey;
        double length = running.vehicle.vehicleExtraData.getTotalVehicleLength();
        var positioning = running.vehicle;
        boolean wasManual = running.manual;
        running.manual = positioning.timetable$updateDriver(elapsed);
        if (running.manual) {
            running.earlyAutomaticStop = null;
            return advanceManually(running, now, elapsed, length, !wasManual, positioning, positions);
        }
        if (wasManual) resumeAutomatic(running, now, length);

        var current = journey.frame(running.time, length);
        if (current == null || elapsed == 0) return current;
        if (current.moving()) {
            if (now < running.doorReleaseAt) return current;
            if (running.distance < current.stopDistance() - 0.001) {
                move(running, positioning, current.stopDistance(), current.cruise(), elapsed, positions);
                if (running.distance < current.stopDistance() - 0.001) return current;
            }
            running.distance = current.stopDistance();
            running.speed = 0;
            running.stop = running.distance;
            if (current.boundaryTime() == journey.returnTime() && running.scheduledTime < journey.returnTime()) {
                return current;
            }
            running.arrivedAt = now;
            running.time = current.boundaryTime();
        } else {
            running.speed = 0;
            running.stop = running.distance;
            long boundary = current.boundaryTime();
            if (boundary == current.call().leave() && running.scheduledTime < boundary) boundary--;
            if (current.doors() && current.call().equals(running.earlyAutomaticStop)
                    && running.scheduledTime < current.call().leave() - TimetableJourney.DOOR_CLOSE_MILLIS) {
                boundary--;
            }
            running.time = Math.min(running.time + elapsed, boundary);
        }
        return journey.frame(running.time, length);
    }

    private static TimetableJourney.Frame advanceManually(Running running, long now, long elapsed, double length,
            boolean takingControl, Vehicle positioning,
            ObjectArrayList<Object2ObjectAVLTreeMap<Position, Object2ObjectAVLTreeMap<Position, VehiclePosition>>> positions) {
        var journey = running.journey;
        double end = journey.returnDistance(length);
        var step = positioning.timetable$driveManually(running.distance, running.speed,
                journey.reversedAt(running.distance) ^ running.reverseFormation, takingControl, elapsed, positions);
        running.distance = step.distance();
        running.speed = step.speed();
        running.stop = step.stop();
        if (running.distance >= end) {
            running.time = journey.returnTime();
            return null;
        }

        updatePlatformProgress(running, now);
        var stops = journey.stops();
        var call = stops.get(Math.min(running.nextCall, stops.size() - 1)).point();
        return new TimetableJourney.Frame(running.distance, running.speed, positioning.getReversed(),
                false, call, end, journey.returnTime(), running.speed > 0, Double.POSITIVE_INFINITY);
    }

    private static void move(Running running, Vehicle positioning, double stop, double cruise, long elapsed,
            ObjectArrayList<Object2ObjectAVLTreeMap<Position, Object2ObjectAVLTreeMap<Position, VehiclePosition>>> positions) {
        double limit = running.journey.movementLimit(running.distance, stop);
        var step = positioning.timetable$step(running.distance, running.speed, limit, cruise, elapsed, positions);
        running.distance = step.distance();
        running.speed = step.speed();
        running.stop = step.stop();
    }

    private static void updatePlatformProgress(Running running, long now) {
        var journey = running.journey;
        var stops = journey.stops();
        double front = running.distance;
        double rear = front - running.vehicle.vehicleExtraData.getTotalVehicleLength();
        while (running.nextCall < stops.size()) {
            var platform = journey.platformRail(stops.get(running.nextCall));
            // MTR's driving HUD also keeps the platform rail until its end is behind the rear.
            if (rear < platform.getEndDistance()) {
                if (running.platformArrivalAt == 0 && running.speed == 0 && front > platform.getStartDistance()) {
                    running.platformArrivalAt = now;
                }
                return;
            }
            running.nextCall++;
            running.platformArrivalAt = 0;
        }
    }

    private static void resumeAutomatic(Running running, long now, double length) {
        var journey = running.journey;
        var stops = journey.stops();
        int next = running.nextCall;
        while (next < stops.size() && (running.distance > stops.get(next).distance()
                || running.speed > 0 && running.distance == stops.get(next).distance())) next++;
        running.time = next == 0 ? journey.plan.out() : stops.get(next - 1).point().leave();
        if (next >= stops.size()) return;
        var stop = stops.get(next);
        var call = stop.point();
        boolean recordedArrival = next == running.nextCall && running.platformArrivalAt != 0;
        long arrivedAt = recordedArrival ? running.platformArrivalAt : now;
        boolean stoppedAtMarker = running.speed == 0 && running.distance == stop.distance();
        if ((stoppedAtMarker || running.speed == 0 && recordedArrival)
                && running.scheduledTime - (now - arrivedAt) < call.come()) {
            running.earlyAutomaticStop = call;
        }
        if (stoppedAtMarker) {
            running.time = call.come();
            running.arrivedAt = arrivedAt;
            // Keep doors that the driver already opened through the automatic handover.
            if (running.earlyAutomaticStop != null && running.vehicle.vehicleExtraData.getDoorMultiplier() > 0) {
                var arrivalFrame = journey.frame(running.time, length);
                if (arrivalFrame != null && arrivalFrame.boundaryTime() < call.leave()) {
                    running.time = arrivalFrame.boundaryTime();
                }
            }
        }
    }

    private static void retire(Fleet fleet, Running running) {
        retire(fleet, running.vehicle);
    }

    private static void retire(Fleet fleet, Vehicle vehicle) {
        long id = vehicle.getId();
        fleet.simulator.clients.forEach(client -> {
            client.removeVehicleUpdate(id);
        });
        vehicle.vehicleExtraData.iterateRidingEntities(rider -> {
            if (fleet.simulator.isRiding(rider.uuid, id)) fleet.simulator.stopRiding(rider.uuid);
        });
    }

    static List<Nearby> nearby(Simulator simulator, double x, double y, double z, int radius) {
        List<Nearby> results = new ArrayList<>();
        long clock = TimetableJourney.clock(System.currentTimeMillis(), ZONE);
        for (Siding siding : simulator.sidings) {
            Fleet fleet = CONTROLLED.get(siding);
            if (fleet == null || !controls(siding)) {
                for (Vehicle vehicle : siding.getNativeVehicles()) {
                    if (vehicle.getIsOnRoute()) nearby(results, vehicle, x, y, z, radius,
                            "MTR 原生 " + vehicle.vehicleExtraData.getThisRouteNumber() + " · " + vehicle.vehicleExtraData.getThisRouteName());
                }
            } else {
                for (Running running : fleet.trains.get(siding).values()) {
                    if (running.frame == null) continue;
                    var plan = running.journey.plan;
                    var call = running.frame.call();
                    var platform = simulator.platformIdMap.get(call.platform());
                    String station = platform == null ? "站台 " + Long.toHexString(call.platform()) : platform.getStationName();
                    long time = running.journey.planTime(clock);
                    String stops = plan.points().stream().filter(point -> point.leave() >= time).limit(3)
                            .map(point -> {
                                var target = simulator.platformIdMap.get(point.platform());
                                return (target == null ? Long.toHexString(point.platform()) : target.getStationName())
                                        + " " + formatTime(point.come()) + "/" + formatTime(point.leave());
                            }).collect(java.util.stream.Collectors.joining(" → "));
                    nearby(results, running.vehicle, x, y, z, radius, plan.line() + " · " + call.number()
                            + " · " + plan.operation() + "/" + plan.formation() + " · " + station
                            + " · 出库 " + formatTime(plan.out()) + " · 回库 " + formatTime(plan.back())
                            + (stops.isEmpty() ? "" : " · " + stops));
                }
            }
        }
        return results.stream().sorted(Comparator.comparingDouble(Nearby::distance)).limit(8).toList();
    }

    private static void nearby(List<Nearby> results, Vehicle vehicle, double x, double y, double z, int radius, String text) {
        var head = vehicle.getHeadPosition();
        double distance = Math.sqrt(Math.pow(head.x() - x, 2) + Math.pow(head.y() - y, 2) + Math.pow(head.z() - z, 2));
        if (distance <= radius) results.add(new Nearby(distance, Math.round(distance) + " 格 · " + text));
    }

    private static String formatTime(long millis) {
        long seconds = Math.floorMod(millis, TimetableJourney.DAY) / 1_000;
        long day = Math.floorDiv(millis, TimetableJourney.DAY);
        String time = "%02d:%02d:%02d".formatted(seconds / 3_600, seconds / 60 % 60, seconds % 60);
        return day == 0 ? time : time + "（" + (day > 0 ? "+" : "") + day + "日）";
    }
}
