package org.mtr.core.timetable;

import com.google.gson.JsonObject;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Route;
import org.mtr.core.data.Siding;
import org.mtr.core.data.Vehicle;
import org.mtr.core.simulation.Simulator;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Converts saved station calls to a timed distance profile on the actual rails. */
final class TimetableJourney {
    static final long DAY = 86_400_000;
    private static final long DOOR_DELAY = 1_000;
    static final long DOOR_CLOSE_MILLIS = Vehicle.DOOR_MOVE_TIME + DOOR_DELAY;
    private static final long MINIMUM_TERMINAL_DWELL = DOOR_CLOSE_MILLIS * 2;

    static long terminalDwell(long platformDwell) {
        return Math.max(platformDwell, MINIMUM_TERMINAL_DWELL);
    }
    record Point(long platform, long come, long leave, String number, long routeId, int routeStopIndex,
                 long terminalPlatform, boolean startsTrip, boolean endsTrip, boolean joinsTrips, List<Long> via) {
        String destination(Simulator simulator, Route route) {
            if (route != null && routeStopIndex < route.getRoutePlatforms().size()) {
                String destination = route.getDestination(routeStopIndex);
                if (!destination.isBlank()) return destination;
            }
            Platform terminal = simulator.platformIdMap.get(terminalPlatform);
            return terminal == null ? "" : terminal.getStationName();
        }
    }
    record LegKey(long siding, long from, long to, List<Long> via) {}
    record Mark(Point point, int platformRailIndex, double distance, double cruise, long travelMillis) {}
    record Frame(double distance, double speed, boolean reversed, boolean doors, Point call,
                 double stopDistance, long boundaryTime, boolean moving, double cruise) {}
    record Pass(long station, long time, String number, long routeId) {}
    record Plan(String line, String formation, String operation, long siding, long out, long back,
                List<Point> points, List<Pass> passes) {
        Plan(String line, String formation, String operation, long siding, long out, long back, List<Point> points) {
            this(line, formation, operation, siding, out, back, points, List.of());
        }
    }

    final Plan plan;
    final ObjectArrayList<PathData> outbound = new ObjectArrayList<>();
    final ObjectArrayList<PathData> service = new ObjectArrayList<>();
    final ObjectArrayList<PathData> inbound = new ObjectArrayList<>();
    private final List<Mark> marks = new ArrayList<>();
    private final List<PathData> rails = new ArrayList<>();
    private final List<Double> reversals = new ArrayList<>();
    private final double trainLength;
    private final double acceleration;
    private final double deceleration;
    private final double startSidingLength;
    private final double endSidingLength;
    private final long returnTime;
    private double distance;
    private final TimetableBraking.Profile braking;

    private TimetableJourney(Plan plan, List<List<PathData>> legs, double trainLength, double acceleration, double deceleration) {
        this.plan = plan;
        this.trainLength = trainLength;
        this.acceleration = Math.max(0.00000001, acceleration);
        this.deceleration = Math.max(0.00000001, deceleration);
        var departureLeg = legs.get(0);
        var returnLeg = legs.get(legs.size() - 1);
        if (departureLeg.isEmpty() || returnLeg.isEmpty()) {
            throw new IllegalArgumentException("运行图的出入库路径不完整。");
        }
        startSidingLength = departureLeg.get(0).getRailLength();
        endSidingLength = returnLeg.get(returnLeg.size() - 1).getRailLength();
        PathData previousRail = null;
        int[] legEnds = new int[legs.size()];
        for (int i = 0; i < legs.size(); i++) {
            var section = i == 0 ? outbound : i == legs.size() - 1 ? inbound : service;
            for (PathData rail : legs.get(i)) {
                if (previousRail != null && previousRail.isSameRail(rail)) continue;
                if (previousRail != null && previousRail.isOppositeRail(rail)) reversals.add(distance);
                double end = distance + rail.getRailLength();
                if (end <= distance) continue;
                var segment = new PathData(rail, distance, end);
                section.add(segment);
                rails.add(segment);
                previousRail = rail;
                distance = end;
            }
            legEnds[i] = rails.size();
        }
        braking = new TimetableBraking.Profile(rails);
        for (int i = 0; i < plan.points().size(); i++) {
            int railCount = legEnds[i];
            PathData terminal = railCount == 0 ? null : rails.get(railCount - 1);
            double stopDistance = terminal == null ? 0 : terminal.getEndDistance();
            Point call = plan.points().get(i);
            if (terminal == null || terminal.getSavedRailBaseId() != call.platform()) {
                throw new IllegalArgumentException("运行图路径缺少停站轨段。");
            }
            var previous = marks.isEmpty() ? null : marks.get(marks.size() - 1);
            double from = previous == null ? (startSidingLength + trainLength) / 2 : previous.distance();
            long start = previous == null ? plan.out() : previous.point().leave();
            long minimumTravel = braking.travelMillis(railCount, from, stopDistance, 0, Double.POSITIVE_INFINITY,
                    trainLength, this.acceleration, this.deceleration);
            long come = call.come();
            long dwell = call.leave() - come;
            boolean transfer = previous != null && previous.point().endsTrip() && call.startsTrip()
                    && previous.point().platform() != call.platform();
            if (transfer) {
                come = start + minimumTravel;
                dwell = Math.max(dwell, terminalDwell(terminal.getDwellTime()));
            }
            if (dwell == 0 && i == 0) {
                dwell = terminalDwell(terminal.getDwellTime());
                come -= dwell;
            }
            if (call.endsTrip()) {
                // Leave enough time for a full opening animation and the departure interlock.
                dwell = Math.max(dwell, terminalDwell(terminal.getDwellTime()));
            } else if (call.startsTrip()) {
                dwell = Math.max(dwell, MINIMUM_TERMINAL_DWELL);
            }
            come = Math.max(come, start + minimumTravel);
            long leave = Math.max(call.leave(), come + dwell);
            double cruise = cruiseFor(from, stopDistance, come - start, minimumTravel, railCount);
            // MTR measures progress at the front of the train and stops at the end of the platform rail.
            marks.add(new Mark(new Point(call.platform(), come, leave, call.number(), call.routeId(),
                    call.routeStopIndex(), call.terminalPlatform(), call.startsTrip(), call.endsTrip(), call.joinsTrips(), call.via()),
                    railCount - 1, stopDistance, cruise, Math.max(minimumTravel, come - start)));
        }
        var last = marks.get(marks.size() - 1);
        returnTime = Math.max(plan.back(), last.point().leave()
                + travelMillis(last.distance(), returnDistance(trainLength), 0, Double.POSITIVE_INFINITY));
        // VehicleExtraData requires three nonempty pieces. A same-platform layover adds no track.
        if (service.isEmpty() && outbound.size() > 1) service.add(outbound.remove(outbound.size() - 1));
        if (outbound.isEmpty() || service.isEmpty() || inbound.isEmpty()) {
            throw new IllegalArgumentException("运行图的出入库路径不完整。");
        }
    }

    static CompletableFuture<TimetableJourney> build(Simulator simulator, Plan plan, Siding siding,
            Map<LegKey, CompletableFuture<List<PathData>>> cached) {
        List<CompletableFuture<List<PathData>>> legs = new ArrayList<>();
        List<Point> points = plan.points();
        if (points.stream().anyMatch(point -> point.leave() < point.come())) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("运行图发车时刻早于到达时刻。"));
        }
        Platform from = null;
        for (Point call : points) {
            Platform to = simulator.platformIdMap.get(call.platform());
            if (to == null) return CompletableFuture.failedFuture(new IllegalArgumentException("运行图站台不存在。"));
            Platform start = from;
            LegKey key = new LegKey(start == null ? siding.getId() : 0, start == null ? 0 : start.getId(), to.getId(), call.via());
            legs.add(cached.computeIfAbsent(key, ignored -> start == null
                    ? RailNetwork.rawPath(simulator, siding, to) : RailNetwork.pathVia(simulator, start, to, call.via())));
            from = to;
        }
        Platform terminal = from;
        legs.add(cached.computeIfAbsent(new LegKey(siding.getId(), terminal.getId(), 0, List.of()),
                ignored -> RailNetwork.rawPath(simulator, terminal, siding)));
        return CompletableFuture.allOf(legs.toArray(CompletableFuture[]::new)).thenApply(ignored -> {
            var journey = new TimetableJourney(plan, legs.stream().map(CompletableFuture::join).toList(),
                    Siding.getTotalVehicleLength(siding.getVehicleCars()), Siding.roundAcceleration(siding.getAcceleration()),
                    Siding.roundAcceleration(siding.getDeceleration()));
            PathData.writePathCache(new ObjectArrayList<>(journey.rails), simulator, siding.getTransportMode());
            return journey;
        });
    }

    static long clock(long millis, ZoneId zone) {
        return Instant.ofEpochMilli(millis).atZone(zone).toLocalTime().toNanoOfDay() / 1_000_000;
    }

    long planTime(long clock) {
        return plan.out() + Math.floorMod(clock - plan.out(), DAY);
    }

    long returnTime() {
        return returnTime;
    }

    boolean sameDeployment(TimetableJourney other) {
        if (!plan.equals(other.plan) || !marks.equals(other.marks) || returnTime != other.returnTime
                || acceleration != other.acceleration || deceleration != other.deceleration
                || trainLength != other.trainLength || rails.size() != other.rails.size()) return false;
        for (int i = 0; i < rails.size(); i++) {
            var rail = rails.get(i);
            var candidate = other.rails.get(i);
            if (rail.getRail() != candidate.getRail() || rail.reversePositions != candidate.reversePositions
                    || rail.getDwellTime() != candidate.getDwellTime()
                    || rail.getSpeedLimitKilometersPerHour() != candidate.getSpeedLimitKilometersPerHour()) return false;
        }
        return true;
    }

    double acceleration() {
        return acceleration;
    }

    double deceleration() {
        return deceleration;
    }

    List<Mark> stops() {
        return marks;
    }

    PathData platformRail(Mark mark) {
        return rails.get(mark.platformRailIndex());
    }

    long travelMillis(double from, double to, double speed, double cruise) {
        return braking.travelMillis(from, to, speed, cruise, trainLength, acceleration, deceleration);
    }

    private double cruiseFor(double from, double to, long duration, long minimumTravel, int railCount) {
        if (to <= from || duration <= minimumTravel + 1) return Double.POSITIVE_INFINITY;
        double low = 0;
        double high = TimetableBraking.approachSpeed(0, to - from, acceleration);
        for (int i = 0; i < 16; i++) {
            double speed = (low + high) / 2;
            if (braking.travelMillis(railCount, from, to, 0, speed, trainLength, acceleration, deceleration) > duration) low = speed;
            else high = speed;
        }
        return high;
    }

    double returnDistance(double length) {
        return Math.min(distance - 0.001, distance - (endSidingLength - length) / 2);
    }

    Frame frame(long time, double trainLength) {
        if (time < plan.out() || time >= returnTime) return null;
        int low = firstStopLeavingAfter(time);
        Mark previous = low == 0 ? null : marks.get(low - 1);
        Mark next = low == marks.size() ? null : marks.get(low);
        long startTime = previous == null ? plan.out() : previous.point().leave();
        double start = previous == null ? (startSidingLength + trainLength) / 2 : previous.distance();
        long endTime = next == null ? returnTime : next.point().come();
        double end = next == null ? returnDistance(trainLength) : next.distance();
        boolean waiting = next != null && time >= endTime;
        double speed = waiting || endTime <= startTime ? 0 : Math.max(0, end - start) / (endTime - startTime);
        double progress = waiting || endTime <= startTime ? end : start + (end - start)
                * Math.max(0, Math.min(1, (double) (time - startTime) / (endTime - startTime)));
        Point number = next == null ? previous.point() : next.point();
        long boundary = next == null ? returnTime : waiting ? next.point().leave() : next.point().come();
        boolean doors = false;
        if (waiting) {
            long dwell = boundary - endTime;
            long opens = endTime + DOOR_DELAY;
            long closes = endTime + Math.max(dwell / 2, dwell - DOOR_CLOSE_MILLIS);
            if (opens < closes) {
                doors = time >= opens && time < closes;
                if (time < opens) boundary = opens;
                else if (doors) boundary = closes;
            }
        }
        return new Frame(Math.max(trainLength, progress), speed, reversedAt(progress),
                doors, number, Math.max(trainLength, end), boundary, !waiting,
                next == null ? Double.POSITIVE_INFINITY : next.cruise());
    }

    int firstStopLeavingAfter(long time) {
        int low = 0;
        int high = marks.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (marks.get(middle).point().leave() <= time) low = middle + 1;
            else high = middle;
        }
        return low;
    }

    double movementLimit(double progress, double stop) {
        int index = java.util.Collections.binarySearch(reversals, progress);
        int next = index < 0 ? -index - 1 : index + 1;
        return next < reversals.size() ? Math.min(stop, reversals.get(next)) : stop;
    }

    boolean reversedAt(double progress) {
        int index = java.util.Collections.binarySearch(reversals, progress);
        return ((index < 0 ? -index - 1 : index) & 1) != 0;
    }

    double passDistance(org.mtr.core.data.Station station, double start, double end) {
        int index = Math.max(0, org.mtr.core.tool.Utilities.getIndexFromConditionalList(rails, start));
        for (; index < rails.size() && rails.get(index).getStartDistance() < end; index++) {
            var rail = rails.get(index);
            double first = Math.max(start, rail.getStartDistance());
            double last = Math.min(end, rail.getEndDistance());
            int samples = Math.max(1, (int) Math.ceil((last - first) / 2));
            for (int sample = 0; sample <= samples; sample++) {
                double at = first + (last - first) * sample / samples;
                if (station.inArea(new org.mtr.core.data.Position(rail.getPosition(at - rail.getStartDistance())))) {
                    return at;
                }
            }
        }
        return Double.NaN;
    }

    double initialDistance(double progress, double trainLength) {
        int index = java.util.Collections.binarySearch(reversals, progress);
        if (index >= -1) return progress;
        return Math.min(distance - 0.001, Math.max(progress, reversals.get(-index - 2) + trainLength));
    }

    static List<Point> points(List<JsonObject> trips) {
        record Call(long platform, long come, long leave, int routeStopIndex) {}
        List<Point> points = new ArrayList<>();
        for (var trip : trips) {
            String number = trip.get("number").getAsString();
            long route = RailNetwork.parseId(trip.get("routeId").getAsString());
            List<Call> calls = new ArrayList<>();
            int routeStopIndex = 0;
            for (var item : trip.getAsJsonArray("stops")) {
                var stop = item.getAsJsonObject();
                if (!"Stop".equals(stop.get("kind").getAsString())) continue;
                int stopIndex = routeStopIndex++;
                if (!stop.has("platformId") || stop.get("platformId").isJsonNull()) continue;
                Long come = time(stop, "arrivalSeconds");
                Long leave = time(stop, "departureSeconds");
                if (come == null && leave == null) continue;
                calls.add(new Call(RailNetwork.parseId(stop.get("platformId").getAsString()),
                        come == null ? leave : come, leave == null ? come : leave, stopIndex));
            }
            for (int i = 0; i < calls.size(); i++) {
                Call call = calls.get(i);
                long come = call.come();
                boolean joinsTrips = false;
                List<Long> via = i == 0 ? List.of() : passPlatforms(trip, call.routeStopIndex() - 1);
                if (i == 0 && !points.isEmpty()) {
                    Point previous = points.get(points.size() - 1);
                    if (previous.endsTrip() && previous.platform() == call.platform()) {
                        // One stop keeps the incoming arrival and the outgoing service's departure and identity.
                        come = previous.come();
                        via = previous.via();
                        joinsTrips = true;
                        points.remove(points.size() - 1);
                    }
                }
                points.add(new Point(call.platform(), come, call.leave(), number, route, call.routeStopIndex(),
                        calls.get(calls.size() - 1).platform(), i == 0, i == calls.size() - 1, joinsTrips, via));
            }
        }
        return List.copyOf(points);
    }

    static List<Pass> passes(List<JsonObject> trips) {
        List<Pass> passes = new ArrayList<>();
        for (var trip : trips) {
            for (var item : trip.getAsJsonArray("stops")) {
                var call = item.getAsJsonObject();
                if (!"Pass".equals(call.get("kind").getAsString()) || !call.has("stationId")
                        || call.get("stationId").isJsonNull()) continue;
                Long time = time(call, "arrivalSeconds");
                if (time != null) passes.add(new Pass(RailNetwork.parseId(call.get("stationId").getAsString()), time,
                        trip.get("number").getAsString(), RailNetwork.parseId(trip.get("routeId").getAsString())));
            }
        }
        return List.copyOf(passes);
    }

    private static List<Long> passPlatforms(JsonObject trip, int legIndex) {
        var byLeg = trip.getAsJsonObject("passPlatforms");
        var ids = byLeg == null ? null : byLeg.getAsJsonArray(Integer.toString(legIndex));
        return ids == null ? List.of() : ids.asList().stream()
                .map(id -> RailNetwork.parseId(id.getAsString())).toList();
    }

    private static Long time(JsonObject stop, String key) {
        return stop.has(key) && !stop.get(key).isJsonNull() ? stop.get(key).getAsLong() * 1_000 : null;
    }
}
