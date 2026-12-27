package org.mtr.mod.render;

import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.Vector3f;
import org.mtr.mapping.mapper.ModelPartExtension;
import org.mtr.mapping.mapper.OptimizedModel;
import org.mtr.mapping.render.batch.MaterialProperties;
import org.mtr.mapping.render.model.RawMesh;
import org.mtr.mapping.render.model.RawModel;
import org.mtr.mapping.render.vertex.CapturingVertexConsumer;
import org.mtr.mod.Init;
import org.mtr.mod.resource.RenderStage;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Captures the same positioned, closed-door model geometry used by the normal renderer. */
public final class LodMeshCapture {
	private static final Field MATERIAL = field(OptimizedModel.MaterialGroup.class, "materialProperties");
	private static final Field CONSUMERS = field(OptimizedModel.MaterialGroup.class, "modelPartConsumers");
	private static final Field OBJ_MESHES = field(OptimizedModel.ObjModel.class, "rawMeshes");
	private final RawModel rawModel = new RawModel();
	private boolean failed;

	@Nullable
	public static LodMeshCapture create() {
		return MeshOptimizer.isAvailable() && MATERIAL != null && CONSUMERS != null && OBJ_MESHES != null ? new LodMeshCapture() : null;
	}

	public void addCube(Identifier texture, RenderStage stage, Iterable<ModelPartExtension> parts, double x, double y, double z, boolean flipped, int light) {
		if (failed) return;
		try {
			final OptimizedModel.MaterialGroup group = new OptimizedModel.MaterialGroup(stage.shaderType, texture);
			parts.forEach(part -> group.addCube(part, x, y, z, flipped, light));
			final CapturingVertexConsumer consumer = new CapturingVertexConsumer();
			consumer.beginStage((MaterialProperties) MATERIAL.get(group));
			@SuppressWarnings("unchecked") final List<Consumer<CapturingVertexConsumer>> consumers = (List<Consumer<CapturingVertexConsumer>>) CONSUMERS.get(group);
			consumers.forEach(action -> action.accept(consumer));
			consumer.rawModel.triangulate();
			rawModel.append(consumer.rawModel);
		} catch (ReflectiveOperationException | RuntimeException exception) {
			fail(exception);
		}
	}

	public void addObj(OptimizedModel.ObjModel model, RenderStage stage, double x, double y, double z, boolean flipped) {
		if (failed) return;
		try {
			for (final Object value : (List<?>) OBJ_MESHES.get(model)) {
				if (!(value instanceof RawMesh source)) continue;
				final RawMesh positioned = new RawMesh(stage.shaderType, source);
				positioned.applyTranslation((float) x, (float) y, (float) z);
				if (flipped) positioned.applyRotation(new Vector3f(0, 1, 0), 180);
				positioned.triangulate();
				rawModel.append(positioned);
			}
		} catch (ReflectiveOperationException | RuntimeException exception) {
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

	@Nullable
	private static Field field(Class<?> type, String name) {
		try {
			final Field field = type.getDeclaredField(name);
			field.setAccessible(true);
			return field;
		} catch (ReflectiveOperationException | RuntimeException exception) {
			Init.LOGGER.warn("Textured LOD capture unavailable for {}", name, exception);
			return null;
		}
	}
}
