package org.mtr.mod.render.engine;

import org.joml.Matrix4f;
import org.mtr.mod.render.engine.batch.BatchManager;
import org.mtr.mod.render.engine.shader.ModShaderHandler;
import org.mtr.mod.render.engine.shader.ShaderManager;
import org.mtr.mod.render.engine.tool.GlStateTracker;
import org.mtr.mod.render.engine.tool.Utilities;
import org.mtr.mod.render.engine.vertex.VertexAttributeState;

import java.util.function.Supplier;

public final class OptimizedRenderer {

	private final BatchManager batchManager = new BatchManager();
	private final ShaderManager shaderManager = new ShaderManager();
	private int protectedDepth;
	private int reloadDepth;

	public void beginReload() {
		if (reloadDepth++ == 0) {
			shaderManager.reloadShaders();
		}
		beginProtectedState();
	}

	public void finishReload() {
		if (reloadDepth > 0) {
			reloadDepth--;
			finishProtectedState();
		}
	}

	public void runWithProtectedState(Runnable runnable) {
		beginProtectedState();
		try {
			runnable.run();
		} finally {
			finishProtectedState();
		}
	}

	public <T> T runWithProtectedState(Supplier<T> supplier) {
		beginProtectedState();
		try {
			return supplier.get();
		} finally {
			finishProtectedState();
		}
	}

	public void queue(OptimizedModel optimizedModel, GraphicsContext graphicsHolder, int color, int light) {
		if (graphicsHolder.matrixStack != null) {
			batchManager.queue(optimizedModel.uploadedParts, new VertexAttributeState(color, light, Utilities.copy(new Matrix4f(graphicsHolder.matrixStack.last().pose()))));
		}
	}

	public void render(boolean renderTranslucent) {
		if (shaderManager.isReady()) {
			runWithProtectedState(() -> batchManager.drawAll(shaderManager, renderTranslucent));
		}
	}

	public static boolean renderingShadows() {
		return ModShaderHandler.renderingShadows();
	}

	/**
	 * @return {@code true} for 1.17+, {@code false} otherwise
	 */
	public static boolean hasOptimizedRendering() {
		return true;
	}

	private void beginProtectedState() {
		if (protectedDepth++ == 0) {
			GlStateTracker.capture();
		}
	}

	private void finishProtectedState() {
		if (protectedDepth > 0 && --protectedDepth == 0) {
			GlStateTracker.restore();
		}
	}
}
