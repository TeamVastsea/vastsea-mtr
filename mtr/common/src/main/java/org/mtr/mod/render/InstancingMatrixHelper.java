package org.mtr.mod.render;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import net.minecraft.world.phys.Vec3;
import org.mtr.mod.render.engine.GraphicsContext;

import javax.annotation.Nullable;

public final class InstancingMatrixHelper {

	public static final Vec3 ZERO_OFFSET = new Vec3(0, 0, 0);

	private InstancingMatrixHelper() {
	}

	public static Matrix4f captureMatrix(StoredMatrixTransformations storedMatrixTransformations, Vec3 offset) {
		final Matrix4f[] matrixHolder = new Matrix4f[1];
		GraphicsContext.createInstanceSafe(new PoseStack(), null, graphicsHolder -> {
			storedMatrixTransformations.transform(graphicsHolder, offset);
			matrixHolder[0] = graphicsHolder.copyPositionMatrix();
		});
		return matrixHolder[0] == null ? new Matrix4f() : matrixHolder[0];
	}

	public static Matrix4f captureMatrix(@Nullable GraphicsContext graphicsHolder, StoredMatrixTransformations storedMatrixTransformations, Vec3 offset) {
		if (graphicsHolder == null) {
			return captureMatrix(storedMatrixTransformations, offset);
		}

		try {
			storedMatrixTransformations.transform(graphicsHolder, offset);
			return graphicsHolder.copyPositionMatrix();
		} catch (Exception ignored) {
			return captureMatrix(storedMatrixTransformations, offset);
		} finally {
			graphicsHolder.pop();
		}
	}
}
