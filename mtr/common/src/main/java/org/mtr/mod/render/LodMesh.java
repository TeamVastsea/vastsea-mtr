package org.mtr.mod.render;

import net.minecraft.resources.ResourceLocation;
import org.mtr.mod.render.engine.OptimizedModel;
import org.mtr.mod.render.engine.model.Face;
import org.mtr.mod.render.engine.model.RawMesh;
import org.mtr.mod.render.engine.vertex.Vertex;
import org.mtr.mod.resource.OptimizedModelWrapper;
import org.mtr.mod.Init;
import org.mtr.mod.resource.RenderStage;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Immutable CPU mesh batches shared by all cars of a resource variant. */
public final class LodMesh {
	public static final int FLOATS_PER_VERTEX = 8;
	private static final double[] RATIOS = {0.65, 0.30, 0.10};
	private static final float[] ERRORS = {0.003F, 0.01F, 0.025F};
	private static final ExecutorService GENERATOR = Executors.newSingleThreadExecutor(task -> {
		final Thread thread = new Thread(task, "MTR textured LOD generator");
		thread.setDaemon(true);
		return thread;
	});

	public record Source(ResourceLocation texture, int color, boolean translucent, boolean emissive, boolean interior, float[] vertices, int[] indices) {
		@Nullable
		public static Source from(RawMesh mesh) {
			if (mesh.vertices.isEmpty() || mesh.faces.isEmpty()) return null;
			final float[] vertices = new float[mesh.vertices.size() * FLOATS_PER_VERTEX];
			int offset = 0;
			for (final Vertex vertex : mesh.vertices) {
				if (vertex.position == null || vertex.normal == null) return null;
				// Normal model transform includes a half-turn around both X and Y.
				vertices[offset++] = -vertex.position.x();
				vertices[offset++] = -vertex.position.y();
				vertices[offset++] = vertex.position.z();
				vertices[offset++] = -vertex.normal.x();
				vertices[offset++] = -vertex.normal.y();
				vertices[offset++] = vertex.normal.z();
				vertices[offset++] = vertex.u;
				vertices[offset++] = vertex.v;
			}
			for (final float value : vertices) {
				if (!Float.isFinite(value)) return null;
			}
			final int[] indices = new int[mesh.faces.size() * 3];
			offset = 0;
			for (final Face face : mesh.faces) {
				if (face.vertices.length != 3) return null;
				for (final int index : face.vertices) {
					if (index < 0 || index >= mesh.vertices.size()) return null;
					indices[offset++] = index;
				}
			}
			final OptimizedModel.ShaderType shader = mesh.materialProperties.shaderType;
			final Integer color = mesh.materialProperties.vertexAttributeState.color;
			final ResourceLocation texture = mesh.materialProperties.getTexture();
			return new Source(texture == null ? OptimizedModelWrapper.WHITE_TEXTURE : texture, color == null ? 0xFFFFFFFF : color,
					mesh.materialProperties.translucent, shader == RenderStage.LIGHT.shaderType || shader == RenderStage.ALWAYS_ON_LIGHT.shaderType,
					shader == RenderStage.INTERIOR.shaderType || shader == RenderStage.INTERIOR_TRANSLUCENT.shaderType, vertices, indices);
		}

		public Source translatedZ(double z) {
			final float[] translated = vertices.clone();
			for (int i = 2; i < translated.length; i += FLOATS_PER_VERTEX) translated[i] += (float) z;
			return new Source(texture, color, translucent, emissive, interior, translated, indices);
		}

		long bytes() {
			return 4L * (vertices.length + indices.length);
		}
	}

	/** A single material with its three successively simplified index buffers. */
	public record Batch(Source source, int[][] levels) {
		public int[] indices(int level) { return levels[level]; }
		public long bytes() {
			long bytes = 4L * source.vertices.length;
			for (final int[] indices : levels) bytes += 4L * indices.length;
			return bytes;
		}
	}

	public static CompletableFuture<List<Batch>> generate(List<Source> sources) {
		if (sources.isEmpty() || !MeshOptimizer.isAvailable()) return CompletableFuture.completedFuture(List.of());
		return CompletableFuture.supplyAsync(() -> {
			final List<Batch> batches = new ArrayList<>();
			for (final Source source : sources) {
				final int[][] levels = new int[3][];
				int[] previous = source.indices;
				for (int level = 0; level < levels.length; level++) {
					final int target = Math.max(3, (int) (source.indices.length * RATIOS[level]) / 3 * 3);
					// Preserve attribute boundaries and the original vertices/UVs at all levels.
					previous = MeshOptimizer.simplify(source.vertices, previous, target, ERRORS[level], level > 0 && !source.translucent);
					levels[level] = previous;
				}
				batches.add(new Batch(source, levels));
			}
			final int[] triangles = new int[4];
			for (final Batch batch : batches) {
				triangles[0] += batch.source.indices.length / 3;
				for (int level = 0; level < 3; level++) triangles[level + 1] += batch.indices(level).length / 3;
			}
			Init.LOGGER.debug("Generated textured vehicle LOD: {} -> {} -> {} -> {} triangles", triangles[0], triangles[1], triangles[2], triangles[3]);
			return List.copyOf(batches);
		}, GENERATOR).exceptionally(error -> {
			Init.LOGGER.warn("Could not generate textured vehicle LOD", error);
			return List.of();
		});
	}

	private LodMesh() { }
}
