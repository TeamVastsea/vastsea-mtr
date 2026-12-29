package org.mtr.mod.render;

import org.mtr.mod.render.engine.OptimizedRenderer;

public final class GpuObjCompat {

	public static boolean isSupported() {
		return OptimizedRenderer.hasOptimizedRendering();
	}

	private GpuObjCompat() {
	}
}
