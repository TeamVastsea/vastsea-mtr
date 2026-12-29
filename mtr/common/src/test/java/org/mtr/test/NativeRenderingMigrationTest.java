package org.mtr.test;

import com.mojang.blaze3d.vertex.PoseStack;
import de.javagl.obj.Obj;
import de.javagl.obj.ObjReader;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.mtr.mod.render.InstancingMatrixHelper;
import org.mtr.mod.render.StoredMatrixTransformations;
import org.mtr.mod.render.engine.GraphicsContext;
import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.*;

class NativeRenderingMigrationTest {
	@Test
	void capturesNativeMatrixAndRestoresPose() {
		final PoseStack stack = new PoseStack();
		final StoredMatrixTransformations transforms = new StoredMatrixTransformations(12, 7, -8);
		transforms.add(graphics -> graphics.translate(2, 3, 4));
		final Matrix4f expected = new Matrix4f().translation(10, 8, -7);
		final Vec3 camera = new Vec3(4, 2, 3);
		assertTrue(expected.equals(InstancingMatrixHelper.captureMatrix(transforms, camera), 0.0001F));
		GraphicsContext.createInstanceSafe(stack, null, graphics -> {
			assertTrue(expected.equals(InstancingMatrixHelper.captureMatrix(graphics, transforms, camera), 0.0001F));
			assertTrue(new Matrix4f().equals(graphics.copyPositionMatrix(), 0.0001F));
		});
		assertTrue(stack.clear());
	}

	@Test
	void preservesResourcePackObjectGroups() throws Exception {
		final Obj obj = ObjReader.read(new StringReader("""
				v 0 0 0
				v 1 0 0
				v 0 1 0
				usemtl rail
				o body
				g ignored_group
				f 1 2 3
				o door
				f 1 3 2
				"""));
		assertEquals(1, obj.getGroup("body").getNumFaces());
		assertEquals(1, obj.getGroup("door").getNumFaces());
		assertEquals(2, obj.getMaterialGroup("rail").getNumFaces());
	}
}
