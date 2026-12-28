package org.mtr.test;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mtr.core.data.TransportMode;
import org.mtr.core.data.VehicleCar;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.mod.data.PersistentVehicleData;

public final class PersistentVehicleDataTest {

	@Test
	public void smoothShortVehicleUpdates() {
		final PersistentVehicleData data = createData();
		data.getSmoothedRailProgress(100, 0, null);
		data.update(108, 4);
		Assertions.assertEquals(100, data.getSmoothedRailProgress(108, 0, null));
		Assertions.assertEquals(102, data.getSmoothedRailProgress(108, 2, null));
		Assertions.assertEquals(108, data.getSmoothedRailProgress(108, 10, null));
		data.update(101, 4);
		Assertions.assertEquals(106, data.getSmoothedRailProgress(101, 2, null));
		Assertions.assertEquals(101, data.getSmoothedRailProgress(101, Integer.MAX_VALUE, null));
	}

	@Test
	public void discardLargePositionChanges() {
		final PersistentVehicleData data = createData();
		data.getSmoothedRailProgress(100, 0, null);
		data.update(111, 4);
		Assertions.assertEquals(111, data.getSmoothedRailProgress(111, 0, null));
		data.update(130, 30);
		Assertions.assertEquals(111, data.getSmoothedRailProgress(130, 0, null));
	}

	@Test
	public void clampAtStoppingPointAndResetAdjustment() {
		final PersistentVehicleData data = createData();
		data.getSmoothedRailProgress(105, 0, null);
		data.update(103, 10);
		Assertions.assertEquals(102, data.getSmoothedRailProgress(103, 0, 102D));
		Assertions.assertEquals(103, data.getSmoothedRailProgress(103, 0, null));
		data.update(110, 10);
		Assertions.assertEquals(103, data.getSmoothedRailProgress(110, 0, 108D));
	}

	private static PersistentVehicleData createData() {
		return new PersistentVehicleData(new ObjectImmutableList<>(new VehicleCar[0]), TransportMode.TRAIN);
	}
}
