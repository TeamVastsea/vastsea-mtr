package org.mtr.mod.render;

import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.mtr.mod.render.engine.MtrModelPart;
import org.mtr.mod.render.engine.OptimizedModel;
import org.mtr.mod.render.engine.model.RawMesh;
import org.mtr.mod.render.engine.model.RawModel;
import org.mtr.mod.render.engine.vertex.CapturingVertexConsumer;
import org.mtr.mod.Init;
import org.mtr.mod.resource.RenderStage;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** Captures the same positioned, closed-door model geometry used by the normal renderer. */
public final class LodMeshCapture {
	private final RawModel rawModel = new RawModel();
	private boolean failed;

	@Nullable
	public static LodMeshCapture create() {
		return MeshOptimizer.isAvailable() ? new LodMeshCapture() : null;
	}

	public void addCube(ResourceLocation texture, RenderStage stage, Iterable<MtrModelPart> parts, double x, double y, double z, boolean flipped, int light) {
		if (failed) return;
		try {
			final OptimizedModel.MaterialGroup group = new OptimizedModel.MaterialGroup(stage.shaderType, texture);
			parts.forEach(part -> group.addCube(part, x, y, z, flipped, light));
			final CapturingVertexConsumer consumer = new CapturingVertexConsumer();
			group.capture(consumer);
			consumer.rawModel.triangulate();
			rawModel.append(consumer.rawModel);
		} catch (RuntimeException exception) {
			fail(exception);
		}
	}

	public void addObj(OptimizedModel.ObjModel model, RenderStage stage, double x, double y, double z, boolean flipped) {
		if (failed) return;
		try {
			for (final RawMesh source : model.rawMeshes()) {
				final RawMesh positioned = new RawMesh(stage.shaderType, source);
				positioned.applyTranslation((float) x, (float) y, (float) z);
				if (flipped) positioned.applyRotation(new Vector3f(0, 1, 0), 180);
				positioned.triangulate();
				rawModel.append(positioned);
			}
		} catch (RuntimeException exception) {
			fail(exception);
		}
	}

	public List<LodMesh.Source> finish() {
		if (failed) return List.of();
		try {
			rawModel.triangulate();
			rawModel.distinct();
			final List<LodMesh.Source> sources = new ArrayList<>();
			rawModel.iterateRawMeshList(mesh -> {
				final LodMesh.Source source = LodMesh.Source.from(mesh);
				if (source != null) sources.add(source);
			});
			return List.copyOf(sources);
		} catch (RuntimeException exception) {
			fail(exception);
			return List.of();
		}
	}

	private void fail(Exception exception) {
		failed = true;
		Init.LOGGER.warn("Could not capture textured MTR LOD mesh", exception);
	}

}
