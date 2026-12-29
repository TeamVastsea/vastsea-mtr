package org.mtr.mod.resource;

import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.OptimizedRenderer;
import org.mtr.mod.data.IGui;
import org.mtr.mod.render.DistantHorizonsCompat;
import org.mtr.mod.render.GpuObjCompat;
import org.mtr.mod.render.GpuObjDebugStats;
import org.mtr.mod.render.VehicleRenderContext;

import javax.annotation.Nullable;
import java.util.function.Supplier;

public final class OptimizedRendererWrapper implements IGui {

	@Nullable
	private final OptimizedRenderer optimizedRenderer;
	@Nullable
	private OptimizedRenderer vehicleRenderer;
	private int reloadDepth;

	public OptimizedRendererWrapper() {
		this.optimizedRenderer = GpuObjCompat.isSupported() ? new OptimizedRenderer() : null;
	}

	public void beginReload() {
		if (optimizedRenderer != null && reloadDepth++ == 0) {
			optimizedRenderer.beginReload();
		}
	}

	public void finishReload() {
		if (optimizedRenderer != null && reloadDepth > 0 && --reloadDepth == 0) {
			optimizedRenderer.finishReload();
		}
	}

	public void runWithProtectedState(Runnable runnable) {
		beginReload();
		try {
			runnable.run();
		} finally {
			finishReload();
		}
	}

	public <T> T runWithProtectedState(Supplier<T> supplier) {
		beginReload();
		try {
			return supplier.get();
		} finally {
			finishReload();
		}
	}

	public void queue(OptimizedModelWrapper optimizedModel, GraphicsHolder graphicsHolder, int light) {
		if (optimizedRenderer != null && optimizedModel.optimizedModel != null) {
			if (VehicleRenderContext.isDistanceFogDisabled()) {
				prepareVehicleRenderer();
				vehicleRenderer.queue(optimizedModel.optimizedModel, graphicsHolder, ARGB_WHITE, light);
			} else {
				optimizedRenderer.queue(optimizedModel.optimizedModel, graphicsHolder, ARGB_WHITE, light);
			}
		}
	}

	public void prepareVehicleRenderer() {
		if (optimizedRenderer != null && vehicleRenderer == null) {
			vehicleRenderer = new OptimizedRenderer();
			reloadVehicleRendererShaders();
		}
	}

	/** Refresh the independently managed vehicle shaders once per resource reload. */
	public void reloadVehicleRendererShaders() {
		if (vehicleRenderer != null) {
			final DistantHorizonsCompat compat = DistantHorizonsCompat.instance;
			if (compat == null) {
				vehicleRenderer.beginReload();
				vehicleRenderer.finishReload();
			} else {
				compat.reloadVehicleRendererShaders(vehicleRenderer);
			}
		}
	}

	public void render(boolean renderTranslucent) {
		GpuObjDebugStats.recordOptimizedRendererRender(optimizedRenderer != null, renderTranslucent);
		if (optimizedRenderer != null) {
			optimizedRenderer.render(renderTranslucent);
		}
		if (vehicleRenderer != null) {
			VehicleRenderContext.render(true, () -> vehicleRenderer.render(renderTranslucent));
		}
	}
}
