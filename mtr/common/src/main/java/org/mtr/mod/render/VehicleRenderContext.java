package org.mtr.mod.render;

/** Carries the train's distance-fog setting through deferred rendering queues. */
public final class VehicleRenderContext {

	private static boolean distanceFogDisabled;

	public static boolean isDistanceFogDisabled() {
		return distanceFogDisabled;
	}

	public static void run(boolean disableDistanceFog, Runnable action) {
		final boolean previous = distanceFogDisabled;
		distanceFogDisabled = disableDistanceFog;
		try {
			action.run();
		} finally {
			distanceFogDisabled = previous;
		}
	}

	public static void render(boolean disableDistanceFog, Runnable action) {
		final DistantHorizonsCompat compat = DistantHorizonsCompat.instance;
		if (disableDistanceFog && compat != null && compat.shouldDisableVehicleDistanceFog()) {
			compat.renderWithoutVehicleDistanceFog(action);
		} else {
			action.run();
		}
	}

	private VehicleRenderContext() {
	}
}
