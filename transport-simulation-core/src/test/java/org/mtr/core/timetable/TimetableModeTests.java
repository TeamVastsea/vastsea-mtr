package org.mtr.core.timetable;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mtr.core.Main;
import org.mtr.core.data.*;
import org.mtr.core.simulation.Simulator;
import org.mtr.core.tool.Angle;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Object2ObjectAVLTreeMap;
import java.util.List;
import java.util.UUID;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class TimetableModeTests {
    @Test
    void anEmptyTimetableModePersistsAndCanBeRefreshed(@TempDir Path world) throws Exception {
        final String dimension = "minecraft/overworld";
        final String depot = "0000000000000001";
        TaskStore store = TaskStore.open(world);
        assertFalse(store.hasEnabled(dimension, depot));

        assertTrue(store.setDepotEnabled(dimension, depot, true));
        assertTrue(store.hasEnabled(dimension, depot));
        assertTrue(store.enabled(dimension, depot).isEmpty());
        store.applyRefresh(dimension, depot, store.prepareRefresh(dimension, depot));
        assertTrue(store.hasEnabled(dimension, depot));

        store = TaskStore.open(world);
        assertTrue(store.hasEnabled(dimension, depot));
        final var refresh = store.prepareRefresh(dimension, depot);
        assertTrue(store.setDepotEnabled(dimension, depot, false));
        assertFalse(store.hasEnabled(dimension, depot));
        final TaskStore disabled = store;
        assertThrows(IllegalArgumentException.class, () -> disabled.applyRefresh(dimension, depot, refresh));
        assertFalse(TaskStore.open(world).hasEnabled(dimension, depot));
    }

    @Test
    void switchesAndRefreshesTheSelectedDispatchMode(@TempDir Path world) throws Exception {
        Main main = new Main(world, 0, true, false, null, "overworld");
        try {
            var simulator = main.getSimulator("overworld");
            var created = new CompletableFuture<Long>();
            simulator.run(() -> {
                Depot depot = new Depot(TransportMode.TRAIN, simulator);
                simulator.depots.add(depot);
                simulator.sync();
                created.complete(depot.getId());
            });
            long depot = created.get(10, TimeUnit.SECONDS);

            var real = DepotTimetables.query(simulator, depot, false, true, false, true).get(10, TimeUnit.SECONDS);
            assertFalse(real.enabled());
            assertTrue(real.realTime());
            var timetable = DepotTimetables.query(simulator, depot, true, null, false, true).get(10, TimeUnit.SECONDS);
            assertTrue(timetable.enabled());
            var refreshed = DepotTimetables.query(simulator, depot, null, null, true, true).get(10, TimeUnit.SECONDS);
            assertTrue(refreshed.enabled());
            var game = DepotTimetables.query(simulator, depot, false, false, false, true).get(10, TimeUnit.SECONDS);
            assertFalse(game.enabled());
            assertFalse(game.realTime());
            var nativeRefresh = DepotTimetables.query(simulator, depot, null, null, true, true).get(10, TimeUnit.SECONDS);
            assertFalse(nativeRefresh.enabled());
        } finally {
            main.stop();
        }
    }

    @Test
    void emptyTimetablePublishesAParkedFormation(@TempDir Path world) throws Exception {
        Main main = new Main(world, 0, true, false, null, "overworld");
        try {
            Simulator simulator = main.getSimulator("overworld");
            Siding siding = RailNetwork.onSimulator(simulator, () -> {
                Position start = new Position(0, 64, 0);
                Position end = new Position(40, 64, 0);
                Rail rail = Rail.newSidingRail(start, Angle.E, end, Angle.W, Rail.Shape.QUADRATIC,
                        0, new ObjectArrayList<>(), TransportMode.TRAIN);
                assertTrue(rail.isValid());
                Depot depot = new Depot(TransportMode.TRAIN, simulator);
                depot.setCorners(new Position(-4, 60, -4), new Position(44, 68, 4));
                Siding newSiding = new Siding(start, end, rail.railMath.getLength(), TransportMode.TRAIN, simulator);
                newSiding.setIsManual(false);
                newSiding.setVehicleCars(new ObjectArrayList<>(List.of(new VehicleCar("initial", 12, 3, 3, 9, 0, 0))));
                simulator.rails.add(rail);
                simulator.depots.add(depot);
                simulator.sidings.add(newSiding);
                simulator.sync();
                newSiding.init();
                assertSame(depot, newSiding.area);
                return newSiding;
            }).get(10, TimeUnit.SECONDS);

            long depotId = siding.area.getId();
            var mode = DepotTimetables.query(simulator, depotId, true, null, false, true).get(10, TimeUnit.SECONDS);
            assertTrue(mode.enabled());
            assertFalse(mode.available());

            // Allow the two occupancy clearing ticks, then verify the parked train.
            Vehicle parked = awaitParked(simulator, siding, "initial");
            assertFalse(parked.isMoving());
            assertFalse(parked.getIsOnRoute());

            RailNetwork.onSimulator(simulator, () -> {
                Client client = new Client(UUID.randomUUID());
                client.setPositionAndUpdateRadius(new Position(20, 64, 0), 128);
                simulator.clients.add(client);
                try {
                    ObjectArrayList<Object2ObjectAVLTreeMap<Position, Object2ObjectAVLTreeMap<Position, VehiclePosition>>> positions =
                            new ObjectArrayList<>(List.of(new Object2ObjectAVLTreeMap<>(), new Object2ObjectAVLTreeMap<>()));
                    siding.simulateTrain(10, positions);
                    assertTrue(client.hasVehicleUpdate(parked.getId()),
                            "A parked formation must be sent through the normal client vehicle update");
                    siding.setVehicleCars(new ObjectArrayList<>(List.of(new VehicleCar("replacement", 12, 3, 3, 9, 0, 0))));
                } finally {
                    simulator.clients.remove(client);
                }
                return true;
            }).get(10, TimeUnit.SECONDS);

            Vehicle replacement = awaitParked(simulator, siding, "replacement");
            assertNotEquals(parked.getId(), replacement.getId());
            DepotTimetables.query(simulator, depotId, null, null, true, true).get(10, TimeUnit.SECONDS);
            Vehicle refreshed = awaitParked(simulator, siding, "replacement");
            assertSame(replacement, refreshed);
            assertFalse(refreshed.isMoving());

            RailNetwork.onSimulator(simulator, () -> {
                UUID rider = UUID.randomUUID();
                siding.updateVehicleRidingEntities(refreshed.getId(), new ObjectArrayList<>(List.of(
                        new VehicleRidingEntity(rider, 0, 0, 0, 0, false, false, false, false, false, false, false))));
                long id = refreshed.getId();
                PathData sidingPath = refreshed.vehicleExtraData.immutablePath.get(0);
                double length = sidingPath.getRailLength();
                Position start = sidingPath.getOrderedPosition1();
                Position end = sidingPath.getOrderedPosition2();
                if (sidingPath.reversePositions) {
                    Position swap = start;
                    start = end;
                    end = swap;
                }
                PathData returnPath = new PathData(sidingPath.getRail(), siding.getId(), 1, -1,
                        end, start);
                VehicleExtraData journeyData = VehicleExtraData.create(siding.area.getId(), siding.getId(),
                        siding.getRailLength(), siding.getVehicleCars(),
                        new ObjectArrayList<>(List.of(sidingPath)),
                        new ObjectArrayList<>(List.of(new PathData(returnPath, length, length * 2))),
                        new ObjectArrayList<>(List.of(new PathData(sidingPath, length * 2, length * 3))),
                        sidingPath, false, siding.getAcceleration(), siding.getDeceleration(), false, 0, 0);
                var positions = new ObjectArrayList<Object2ObjectAVLTreeMap<Position, Object2ObjectAVLTreeMap<Position, VehiclePosition>>>(
                        List.of(new Object2ObjectAVLTreeMap<>(), new Object2ObjectAVLTreeMap<>()));
                var beforeDeparture = refreshed.getHeadPosition();
                assertTrue(refreshed.dispatchTimetable(journeyData, System.currentTimeMillis(), positions));
                assertEquals(id, refreshed.getId());
                assertEquals(-2, refreshed.getDepartureIndex());
                assertEquals(beforeDeparture, refreshed.getHeadPosition());
                assertTrue(simulator.isRiding(rider, id));
                var riders = new java.util.ArrayList<UUID>();
                refreshed.vehicleExtraData.iterateRidingEntities(entity -> riders.add(entity.uuid));
                assertEquals(List.of(rider), riders);
                assertEquals(3, refreshed.vehicleExtraData.immutablePath.size());
                Client client = new Client(UUID.randomUUID());
                client.setPositionAndUpdateRadius(new Position(20, 64, 0), 128);
                simulator.clients.add(client);
                try {
                    refreshed.timetable$publish(sidingPath.getRailLength() / 2 + journeyData.getTotalVehicleLength() / 2,
                            0, false, length, positions.get(1));
                    assertTrue(client.hasVehicleUpdate(id));
                } finally {
                    simulator.clients.remove(client);
                }
                siding.setVehicleCars(new ObjectArrayList<>());
                return true;
            }).get(10, TimeUnit.SECONDS);
            assertTrue(RailNetwork.onSimulator(simulator, () -> {
                ObjectArrayList<Object2ObjectAVLTreeMap<Position, Object2ObjectAVLTreeMap<Position, VehiclePosition>>> positions =
                        new ObjectArrayList<>(List.of(new Object2ObjectAVLTreeMap<>(), new Object2ObjectAVLTreeMap<>()));
                siding.simulateTrain(10, positions);
                return DepotTimetables.vehicles(siding).isEmpty();
            }).get(10, TimeUnit.SECONDS));
        } finally {
            main.stop();
        }
    }

    private static Vehicle awaitParked(Simulator simulator, Siding siding, String vehicleId) throws Exception {
        for (int attempt = 0; attempt < 50; attempt++) {
            Vehicle found = RailNetwork.onSimulator(simulator, () -> {
                var visible = DepotTimetables.vehicles(siding);
                if (visible.size() != 1) return null;
                Vehicle vehicle = visible.get(0);
                return vehicle.vehicleExtraData.immutableVehicleCars.get(0).getVehicleId().equals(vehicleId) ? vehicle : null;
            }).get(10, TimeUnit.SECONDS);
            if (found != null) return found;
        }
        throw new AssertionError("No parked formation for " + vehicleId);
    }
}
