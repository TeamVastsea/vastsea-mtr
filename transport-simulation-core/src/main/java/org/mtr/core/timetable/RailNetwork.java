package org.mtr.core.timetable;

import org.mtr.core.data.AreaBase;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.Route;
import org.mtr.core.data.SavedRailBase;
import org.mtr.core.data.Siding;
import org.mtr.core.data.Station;
import org.mtr.core.data.TransportMode;
import org.mtr.core.data.TwoPositionsBase;
import org.mtr.core.path.SidingPathFinder;
import org.mtr.core.simulation.Simulator;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

final class RailNetwork {

    record PlatformInfo(String id, String name) {}
    record Stop(String stationId, String name, String platformId, long dwellMillis, List<PlatformInfo> platforms) {}
    record Edge(String id, String from, String to, String platformId, long millis, double length, double speed) {}
    record StationPass(String stationId, String name, List<PlatformInfo> platforms, long millis,
                       String platformId, long enterMillis, long exitMillis, Integer waypointIndex) {}
    record Leg(List<Edge> edges, long millis, List<StationPass> passes, long legacyMillis) {}
    record DepotPath(long millis, Leg path, long legacyMillis, long dwellMillis) {}
    record TransferPath(Leg path, long millis, long originDwellMillis) {}
    record RouteInfo(String id, String name, int color, List<Stop> stops, List<Leg> legs, double defaultAcceleration,
                     Map<Integer, List<String>> passPlatforms, String error) {}
    record SidingInfo(String id, String name, int cars, long vehicleLimit, double acceleration, double deceleration,
                      double vehicleLength) {}
    record DepotInfo(String id, String name, List<SidingInfo> sidings) {}
    record Workspace(String line, List<RouteInfo> routes, List<DepotInfo> depots) {}

    private RailNetwork() {}

    static String lineName(String name) {
        int separator = name.indexOf("||");
        return separator < 0 ? name.strip() : name.substring(0, separator).strip();
    }

    static List<String> selectedLines(String scope) {
        return Arrays.stream(scope.split("[,，]")).map(String::strip).filter(line -> !line.isEmpty()).distinct().toList();
    }

    static boolean inScope(String scope, String line) {
        return !line.isEmpty() && (scope.equals(line) || selectedLines(scope).contains(line));
    }

    static CompletableFuture<Map<String, String>> routeLines(Simulator simulator, String scope) {
        return onSimulator(simulator, () -> simulator.routes.stream()
                .filter(route -> route.isTransportMode(TransportMode.TRAIN))
                .filter(route -> inScope(scope, lineName(route.getName())))
                .collect(Collectors.toMap(Route::getHexId, route -> lineName(route.getName()))));
    }

    static CompletableFuture<Workspace> workspace(Simulator simulator, String line) {
        return onSimulator(simulator, () -> {
            List<Route> routes = simulator.routes.stream().filter(route -> route.isTransportMode(TransportMode.TRAIN))
                    .filter(route -> inScope(line, lineName(route.getName())))
                    .sorted(Comparator.comparing(Route::getName).thenComparing(Route::getHexId)).toList();
            if (routes.isEmpty()) {
                throw new IllegalArgumentException("找不到线路「" + line + "」。");
            }
            List<DepotInfo> depots = depotInfo(simulator);
            var tasks = routes.stream().map(route -> route(simulator, route, null, Map.of(), true)).toList();
            return sequence(tasks).thenApply(result -> new Workspace(line, result, depots));
        }).thenCompose(result -> result);
    }

    static CompletableFuture<List<DepotInfo>> depots(Simulator simulator) {
        return onSimulator(simulator, () -> depotInfo(simulator));
    }

    static List<DepotInfo> depotInfo(Simulator simulator) {
        return simulator.depots.stream().filter(depot -> depot.isTransportMode(TransportMode.TRAIN))
                .sorted(Comparator.comparing(depot -> depot.getName()))
                .map(depot -> new DepotInfo(depot.getHexId(), depot.getName(), depot.savedRails.stream()
                        .map(siding -> new SidingInfo(siding.getHexId(), siding.getName(), siding.getVehicleCars().size(),
                                siding.getIsUnlimited() ? -1 : siding.getMaxVehicles(),
                                siding.getAcceleration(), siding.getDeceleration(),
                                Siding.getTotalVehicleLength(siding.getVehicleCars())))
                        .sorted(Comparator.comparing(SidingInfo::name).thenComparing(SidingInfo::id)).toList()))
                .toList();
    }

    static CompletableFuture<RouteInfo> override(Simulator simulator, String line, String routeId, List<String> ids,
                                                  Map<Integer, List<String>> passPlatforms) {
        return onSimulator(simulator, () -> {
            Route route = simulator.routeIdMap.get(parseId(routeId));
            if (route == null || !route.isTransportMode(TransportMode.TRAIN) || !inScope(line, lineName(route.getName()))) {
                throw new IllegalArgumentException("交路不在线路选择范围内。");
            }
            return route(simulator, route, ids, passPlatforms, false);
        }).thenCompose(result -> result);
    }

    static CompletableFuture<DepotPath> depotPath(Simulator simulator, String depotId, String sidingId,
                                                String platformId, boolean outbound) {
        return onSimulator(simulator, () -> {
            var depot = simulator.depotIdMap.get(parseId(depotId));
            var siding = simulator.sidingIdMap.get(parseId(sidingId));
            Platform platform = simulator.platformIdMap.get(parseId(platformId));
            if (depot == null || siding == null || platform == null || !depot.savedRails.contains(siding)
                    || !siding.isTransportMode(TransportMode.TRAIN) || !platform.isTransportMode(TransportMode.TRAIN)) {
                throw new IllegalArgumentException("车厂、侧线或站台已失效。");
            }
            return (outbound ? rawPath(simulator, siding, platform) : rawPath(simulator, platform, siding))
                    .thenApply(segments -> {
                        var leg = outbound ? toLeg(simulator, segments, siding, platform)
                                : toLeg(simulator, segments, platform, siding);
                        long travel = estimateTravel(segments, siding, outbound, !outbound);
                        long dwell = TimetableJourney.terminalDwell(platform.getDwellTime());
                        long legacyDwell = outbound ? platform.getDwellTime() : 0;
                        return new DepotPath(travel + dwell, leg, leg.legacyMillis() + legacyDwell, dwell);
                    });
        }).thenCompose(result -> result);
    }

    static CompletableFuture<TransferPath> transferPath(Simulator simulator, String fromId, String toId, String sidingId) {
        return onSimulator(simulator, () -> {
            Platform from = simulator.platformIdMap.get(parseId(fromId));
            Platform to = simulator.platformIdMap.get(parseId(toId));
            if (from == null || to == null || !from.isTransportMode(TransportMode.TRAIN)
                    || !to.isTransportMode(TransportMode.TRAIN)) {
                throw new IllegalArgumentException("回送站台已失效。");
            }
            var siding = sidingId.isEmpty() ? null : simulator.sidingIdMap.get(parseId(sidingId));
            if (!sidingId.isEmpty() && (siding == null || !siding.isTransportMode(TransportMode.TRAIN))) {
                throw new IllegalArgumentException("回送侧线已失效。");
            }
            return rawPath(simulator, from, to).thenApply(segments -> {
                Leg path = toLeg(simulator, segments, from, to);
                long travel = siding == null ? path.millis() : estimateTravel(segments, siding, false, false);
                long originDwell = TimetableJourney.terminalDwell(from.getDwellTime());
                return new TransferPath(path, originDwell + travel + TimetableJourney.terminalDwell(to.getDwellTime()), originDwell);
            });
        }).thenCompose(result -> result);
    }

    private static long estimateTravel(List<PathData> segments, Siding siding, boolean startsInSiding, boolean endsInSiding) {
        if (segments.isEmpty()) return 0;
        var rails = new ObjectArrayList<>(segments);
        SidingPathFinder.generatePathDataDistances(rails, 0);
        var first = rails.get(0);
        var last = rails.get(rails.size() - 1);
        double length = Siding.getTotalVehicleLength(siding.getVehicleCars());
        double start = startsInSiding ? (first.getRailLength() + length) / 2 : first.getEndDistance();
        double end = last.getEndDistance() - (endsInSiding ? Math.max(0, (last.getRailLength() - length) / 2) : 0);
        return TimetableBraking.travelMillis(rails, start, end, 0, Double.POSITIVE_INFINITY, length,
                Siding.roundAcceleration(siding.getAcceleration()), Siding.roundAcceleration(siding.getDeceleration()));
    }

    private static CompletableFuture<RouteInfo> route(Simulator simulator, Route route, List<String> overrides,
                                                       Map<Integer, List<String>> passPlatforms, boolean includeInvalid) {
        String id = route.getHexId();
        String name = route.getName();
        int color = route.getColor();
        double acceleration = Siding.ACCELERATION_DEFAULT * 1e6;
        List<Platform> platforms = new ArrayList<>();
        int count = route.getRoutePlatforms().size();
        String error = count < 2 ? "交路至少需要两个站台。" : null;
        if (overrides != null && overrides.size() != count) error = "交路的站台数量有误。";
        else {
            for (int index = 0; index < count; index++) {
                Platform original = route.getRoutePlatforms().get(index).getPlatform();
                Platform chosen = overrides == null ? original : simulator.platformIdMap.get(parseId(overrides.get(index)));
                if (original == null || chosen == null || !chosen.isTransportMode(TransportMode.TRAIN)
                        || (original != chosen && (original.area == null || original.area != chosen.area))) {
                    error = "第 " + (index + 1) + " 站的站台无效。";
                } else {
                    platforms.add(chosen);
                }
            }
        }
        List<Stop> stops = platforms.stream().map(RailNetwork::stop).toList();
        if (error != null) {
            if (!includeInvalid) throw new IllegalArgumentException(error);
            return CompletableFuture.completedFuture(invalidRoute(id, name, color, stops, acceleration, error));
        }
        if (passPlatforms.keySet().stream().anyMatch(index -> index < 0 || index >= count - 1)) {
            throw new IllegalArgumentException("通过站台对应的区间无效。");
        }
        List<CompletableFuture<Leg>> tasks = new ArrayList<>();
        for (int index = 1; index < count; index++) {
            Platform from = platforms.get(index - 1), to = platforms.get(index);
            List<String> vias = passPlatforms.getOrDefault(index - 1, List.of());
            tasks.add(vias.isEmpty() ? path(simulator, from, to)
                    : pathVia(simulator, from, to, vias.stream().map(RailNetwork::parseId).toList())
                            .thenApply(segments -> toLeg(simulator, segments, from, to, vias)));
        }
        return sequence(tasks).handle((legs, failure) -> {
            if (failure == null) return new RouteInfo(id, name, color, stops, legs, acceleration, passPlatforms, null);
            Throwable cause = failure;
            while (cause instanceof java.util.concurrent.CompletionException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            if (includeInvalid && cause instanceof IllegalArgumentException) {
                return invalidRoute(id, name, color, stops, acceleration, cause.getMessage());
            }
            throw new java.util.concurrent.CompletionException(cause);
        });
    }

    private static RouteInfo invalidRoute(String id, String name, int color, List<Stop> stops, double acceleration,
                                          String error) {
        var legs = java.util.Collections.nCopies(Math.max(0, stops.size() - 1), new Leg(List.of(), 0, List.of(), 0));
        return new RouteInfo(id, name, color, stops, legs, acceleration, Map.of(), error);
    }

    static CompletableFuture<List<PathData>> pathVia(Simulator simulator, Platform from, Platform to, List<Long> vias) {
        if (vias.isEmpty()) return rawPath(simulator, from, to);
        List<CompletableFuture<List<PathData>>> parts = new ArrayList<>();
        Platform previous = from;
        for (long id : vias) {
            Platform via = simulator.platformIdMap.get(id);
            if (via == null || via.area == null || !via.isTransportMode(TransportMode.TRAIN)
                    || via == previous || via == to) {
                return CompletableFuture.failedFuture(new IllegalArgumentException("通过站台无效或与相邻站台重复。"));
            }
            parts.add(rawPath(simulator, previous, via));
            previous = via;
        }
        parts.add(rawPath(simulator, previous, to));
        return sequence(parts).thenApply(paths -> {
            List<PathData> combined = new ArrayList<>(paths.get(0));
            for (int index = 1; index < paths.size(); index++) {
                List<PathData> next = paths.get(index);
                var through = combined.get(combined.size() - 1);
                if (!through.isSameRail(next.get(0))) {
                    var via = simulator.platformIdMap.get(vias.get(index - 1));
                    throw new IllegalArgumentException("无法沿同一方向通过「" + label(via) + "」。");
                }
                var start = through.reversePositions ? through.getOrderedPosition2() : through.getOrderedPosition1();
                var end = through.reversePositions ? through.getOrderedPosition1() : through.getOrderedPosition2();
                combined.set(combined.size() - 1,
                        new PathData(through.getRail(), through.getSavedRailBaseId(), 0, 0, start, end));
                combined.addAll(next.subList(1, next.size()));
            }
            return List.copyOf(combined);
        });
    }

    private static Stop stop(Platform platform) {
        var station = platform.area;
        List<PlatformInfo> options = station == null ? List.of(new PlatformInfo(platform.getHexId(), platform.getName()))
                : stationPlatforms(station);
        return new Stop(station == null ? platform.getHexId() : station.getHexId(), platform.getStationName(),
                platform.getHexId(), platform.getDwellTime(), options);
    }

    private static List<PlatformInfo> stationPlatforms(Station station) {
        return station.savedRails.stream().filter(item -> item.isTransportMode(TransportMode.TRAIN))
                .map(item -> new PlatformInfo(item.getHexId(), item.getName()))
                .sorted(Comparator.comparing(PlatformInfo::name).thenComparing(PlatformInfo::id)).toList();
    }

    private static <T extends AreaBase<T, U>, U extends SavedRailBase<U, T>,
            V extends AreaBase<V, W>, W extends SavedRailBase<W, V>>
    CompletableFuture<Leg> path(Simulator simulator, U from, W to) {
        return rawPath(simulator, from, to).thenApply(segments -> toLeg(simulator, segments, from, to));
    }

    static <T extends AreaBase<T, U>, U extends SavedRailBase<U, T>,
            V extends AreaBase<V, W>, W extends SavedRailBase<W, V>>
    CompletableFuture<List<PathData>> rawPath(Simulator simulator, U from, W to) {
        var result = new CompletableFuture<List<PathData>>().orTimeout(20, TimeUnit.SECONDS);
        if (from.getId() == to.getId()) {
            result.complete(List.of());
            return result;
        }
        var finders = new ObjectArrayList<SidingPathFinder<T, U, V, W>>();
        finders.add(new SidingPathFinder<>(simulator, from, to, 0));
        var segments = new ObjectArrayList<PathData>();
        Runnable search = new Runnable() {
            @Override
            public void run() {
                if (result.isDone()) {
                    return;
                }
                try {
                    SidingPathFinder.findPathTick(segments, finders, 0,
                            () -> result.complete(List.copyOf(segments)),
                            (start, end) -> result.completeExceptionally(new IllegalArgumentException(
                                    "找不到「" + label(start) + "」至「" + label(end) + "」的轨道路径。")));
                    if (!result.isDone()) {
                        CompletableFuture.delayedExecutor(50, TimeUnit.MILLISECONDS).execute(() -> {
                            if (!result.isDone()) {
                                simulator.run(this);
                            }
                        });
                    }
                } catch (RuntimeException exception) {
                    result.completeExceptionally(exception);
                }
            }
        };
        simulator.run(search);
        return result;
    }

    private static String label(SavedRailBase<?, ?> rail) {
        return rail instanceof Platform platform ? platform.getStationName() + " " + platform.getName() : rail.getName();
    }

    private static Leg toLeg(Simulator simulator, List<PathData> segments, SavedRailBase<?, ?> fromRail,
                             SavedRailBase<?, ?> toRail) {
        return toLeg(simulator, segments, fromRail, toRail, List.of());
    }

    private static Leg toLeg(Simulator simulator, List<PathData> segments, SavedRailBase<?, ?> fromRail,
                             SavedRailBase<?, ?> toRail, List<String> vias) {
        List<Edge> edges = new ArrayList<>();
        List<Station> stations = fromRail instanceof Platform origin && toRail instanceof Platform destination
                ? simulator.stations.stream().filter(station -> station != origin.area && station != destination.area)
                        .filter(station -> station.savedRails.stream().anyMatch(platform -> platform.isTransportMode(TransportMode.TRAIN)))
                        .toList() : List.of();
        Map<String, Platform> platformsByRail = new HashMap<>();
        for (Station station : stations) {
            for (Platform platform : station.savedRails) {
                if (!platform.isTransportMode(TransportMode.TRAIN)) continue;
                Position first = platform.getRandomPosition();
                platformsByRail.put(TwoPositionsBase.getHexId(first, platform.getOtherPosition(first)), platform);
            }
        }
        List<StationPass> passes = new ArrayList<>();
        List<StationPass> platformPasses = new ArrayList<>();
        int waypointIndex = 0;
        var inside = new LinkedHashMap<Station, Long>();
        var lastInside = new LinkedHashMap<Station, Long>();
        long duration = 0;
        long legacyDuration = 0;
        for (int index = 0; index < segments.size(); index++) {
            PathData segment = segments.get(index);
            var first = segment.getOrderedPosition1();
            var second = segment.getOrderedPosition2();
            var from = segment.reversePositions ? second : first;
            var to = segment.reversePositions ? first : second;
            // Fresh pathfinder segments have not had their cached speed populated.
            double speed = segment.getRail().getSpeedLimitMetersPerMillisecond(from);
            if (!Double.isFinite(speed) || speed <= 0) {
                throw new IllegalArgumentException("轨段限速无效。");
            }
            long millis = index == 0 ? 0 : Math.max(1, Math.round(segment.getRailLength() / speed));
            if (index > 0) {
                legacyDuration += Math.max(1, Math.round(segment.getRailLength() / segment.getSpeedLimitMetersPerMillisecond()));
            }
            if (!stations.isEmpty() && millis > 0) {
                // Sample the rail geometry, including trains on a through track without a platform.
                int samples = Math.max(1, (int) Math.ceil(segment.getRailLength() / 4));
                for (int sample = 0; sample <= samples; sample++) {
                    double fraction = (double) sample / samples;
                    Position position = new Position(segment.getPosition(fraction * segment.getRailLength()));
                    long time = duration + Math.round(fraction * millis);
                    for (Station station : stations) {
                        if (station.inArea(position)) {
                            inside.putIfAbsent(station, time);
                            lastInside.put(station, time);
                        } else if (inside.containsKey(station)) {
                            addPass(passes, station, inside.remove(station), lastInside.remove(station));
                        }
                    }
                }
            }
            String railId = TwoPositionsBase.getHexId(from, to);
            Platform crossed = platformsByRail.get(railId);
            if (index > 0 && index < segments.size() - 1 && crossed != null) {
                Station station = crossed.area;
                String platformId = crossed.getHexId();
                Integer waypoint = null;
                if (waypointIndex < vias.size() && platformId.equals(vias.get(waypointIndex))
                        && segment.getSavedRailBaseId() == crossed.getId()) {
                    waypoint = waypointIndex++;
                }
                platformPasses.add(new StationPass(station.getHexId(), station.getName(), stationPlatforms(station),
                        duration + millis / 2, platformId, duration, duration + millis, waypoint));
            }
            duration += millis;
            String platform = index == 0 ? fromRail.getHexId() : index == segments.size() - 1 ? toRail.getHexId()
                    : crossed == null ? null : crossed.getHexId();
            edges.add(new Edge(railId, point(from), point(to), platform, millis,
                    segment.getRailLength(), speed * 1_000));
        }
        inside.forEach((station, entry) -> addPass(passes, station, entry, lastInside.get(station)));
        passes.removeIf(visit -> platformPasses.stream().anyMatch(pass -> pass.stationId().equals(visit.stationId())
                && pass.enterMillis() <= visit.exitMillis() && visit.enterMillis() <= pass.exitMillis()));
        passes.addAll(platformPasses);
        if (waypointIndex != vias.size()) throw new IllegalArgumentException("路径未按顺序经过指定的通过站台。");
        passes.sort(Comparator.comparingLong(StationPass::millis).thenComparing(StationPass::stationId));
        return new Leg(List.copyOf(edges), duration, List.copyOf(passes), legacyDuration);
    }

    private static void addPass(List<StationPass> passes, Station station, long first, long last) {
        passes.add(new StationPass(station.getHexId(), station.getName(), stationPlatforms(station),
                first + (last - first) / 2, null, first, last, null));
    }

    private static String point(Position position) {
        return position.getX() + "," + position.getY() + "," + position.getZ();
    }

    static long parseId(String id) {
        return Long.parseUnsignedLong(id, 16);
    }

    private static <T> CompletableFuture<List<T>> sequence(List<CompletableFuture<T>> tasks) {
        return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new))
                .thenApply(ignored -> tasks.stream().map(CompletableFuture::join).toList());
    }

    static <T> CompletableFuture<T> onSimulator(Simulator simulator, java.util.function.Supplier<T> supplier) {
        var result = new CompletableFuture<T>().orTimeout(20, TimeUnit.SECONDS);
        simulator.run(() -> {
            if (!result.isDone()) {
                try {
                    result.complete(supplier.get());
                } catch (RuntimeException exception) {
                    result.completeExceptionally(exception);
                }
            }
        });
        return result;
    }

}
