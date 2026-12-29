package org.mtr.mod.render;

import org.mtr.core.data.VehicleCar;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Screen;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mapping.mapper.OptimizedRenderer;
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
			final Screen screen = MinecraftClient.getInstance().getCurrentScreenMapped();
			if (screen != null && screen.data == pausedCacheScreen.data) {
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
		pausedCacheScreen = MinecraftClient.getInstance().getCurrentScreenMapped();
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

	public void reloadVehicleRendererShaders(OptimizedRenderer renderer) {
		renderer.beginReload();
		renderer.finishReload();
	}

	public void renderWithoutVehicleDistanceFog(Runnable action) {
		action.run();
	}

	/** Returns true when the loader will draw vehicles after world post-processing. */
	public boolean deferVehicleRendering(long millisElapsed) {
		return false;
	}

	public abstract void beginVehicleFrame(Vector3d cameraPosition);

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
