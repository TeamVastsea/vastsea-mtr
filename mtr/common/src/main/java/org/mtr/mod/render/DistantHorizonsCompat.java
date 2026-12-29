package org.mtr.mod.render;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Minecraft;
import org.mtr.core.data.VehicleCar;
import net.minecraft.world.phys.Vec3;
import org.mtr.mod.config.Config;

import javax.annotation.Nullable;

/**
 * Client hooks shared by the renderers. The optional implementation is installed by the loader.
 */
public abstract class DistantHorizonsCompat {

	public static DistantHorizonsCompat instance;
	@Nullable
	private Screen pausedCacheScreen;

	public final boolean isRenderingEnabled() {
		if (pausedCacheScreen != null) {
			final Screen screen = Minecraft.getInstance().screen;
			if (screen != null && screen == pausedCacheScreen) {
				return false;
			}
			pausedCacheScreen = null;
		}
		return Config.getClient().getEnableDistantHorizonsRendering();
	}

	public final void clearCache() {
		clear();
		LodModelCache.clear();
	}

	public final void clearCacheUntilScreenCloses() {
		pausedCacheScreen = Minecraft.getInstance().screen;
		clearCache();
	}

	public final long getEstimatedCacheMemoryBytes() {
		return LodModelCache.getEstimatedMemoryBytes() + getEstimatedRenderMemoryBytes();
	}

	protected abstract long getEstimatedRenderMemoryBytes();

	public abstract int getLodDistance();

	public boolean shouldDisableVehicleDistanceFog() {
		return false;
	}

	public void renderWithoutVehicleDistanceFog(Runnable action) {
		action.run();
	}

	/** Returns true when the loader will draw vehicles after world post-processing. */
	public boolean deferVehicleRendering(long millisElapsed) {
		return false;
	}

	public abstract void beginVehicleFrame(Vec3 cameraPosition);

	public enum VehicleRenderMode {
		DETAILED,
		DETAILED_TRANSITION,
		LOD
	}

	/**
	 * Publishes the interpolated pose and selects the renderer responsible for this frame.
	 */
	public abstract VehicleRenderMode updateTrainCar(long vehicleId, int carIndex, int totalCars, VehicleCar car, PositionAndRotation pose);

	public abstract void clear();
}
