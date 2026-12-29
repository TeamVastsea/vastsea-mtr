package org.mtr.mod.render.engine;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;
import org.mtr.mod.render.engine.batch.MaterialProperties;
import org.mtr.mod.render.engine.model.RawMesh;
import org.mtr.mod.render.engine.model.RawModel;
import org.mtr.mod.render.engine.obj.AtlasManager;
import org.mtr.mod.render.engine.obj.ObjModelLoader;
import org.mtr.mod.render.engine.object.VertexArray;
import org.mtr.mod.render.engine.vertex.CapturingVertexConsumer;
import org.mtr.mod.render.engine.vertex.VertexAttributeMapping;
import org.mtr.mod.render.engine.vertex.VertexAttributeSource;
import org.mtr.mod.render.engine.vertex.VertexAttributeType;

import javax.annotation.Nullable;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;

public final class OptimizedModel {

	final List<VertexArray> uploadedParts;
	private static final AtlasManager ATLAS_MANAGER = new AtlasManager();

	private static final VertexAttributeMapping DEFAULT_MAPPING = new VertexAttributeMapping.Builder()
			.set(VertexAttributeType.POSITION, VertexAttributeSource.VERTEX_BUFFER)
			.set(VertexAttributeType.COLOR, VertexAttributeSource.GLOBAL)
			.set(VertexAttributeType.UV_TEXTURE, VertexAttributeSource.VERTEX_BUFFER)
			.set(VertexAttributeType.UV_OVERLAY, VertexAttributeSource.GLOBAL)
			.set(VertexAttributeType.UV_LIGHTMAP, VertexAttributeSource.GLOBAL)
			.set(VertexAttributeType.NORMAL, VertexAttributeSource.VERTEX_BUFFER)
			.set(VertexAttributeType.MATRIX_MODEL, VertexAttributeSource.GLOBAL)
			.build();

	public static OptimizedModel fromMaterialGroups(Collection<MaterialGroup> materialGroups) {
		final CapturingVertexConsumer capturingVertexConsumer = new CapturingVertexConsumer();

		materialGroups.forEach(materialGroup -> {
			materialGroup.capture(capturingVertexConsumer);
		});

		capturingVertexConsumer.rawModel.triangulate();
		final RawModel rawModel = new RawModel();
		capturingVertexConsumer.rawModel.iterateRawMeshList(rawModel::append);
		rawModel.distinct();
		return new OptimizedModel(rawModel.upload(DEFAULT_MAPPING));
	}

	public static OptimizedModel fromObjModels(Collection<ObjModel> objModels) {
		final List<VertexArray> uploadedParts = new ArrayList<>();
		objModels.forEach(objModel -> {
			objModel.rawModel.generateNormals();
			objModel.rawModel.distinct();
			uploadedParts.addAll(objModel.rawModel.upload(DEFAULT_MAPPING));
		});
		return new OptimizedModel(uploadedParts);
	}

	public OptimizedModel(List<VertexArray> uploadedParts) {
		this.uploadedParts = uploadedParts;
	}

	public OptimizedModel(OptimizedModel... optimizedModels) {
		uploadedParts = new ArrayList<>();
		for (final OptimizedModel optimizedModel : optimizedModels) {
			uploadedParts.addAll(optimizedModel.uploadedParts);
		}
	}
	
	public List<VertexArray> uploadedParts() {
		return Collections.unmodifiableList(uploadedParts);
	}

	public static AtlasManager atlasManager() {
		return ATLAS_MANAGER;
	}

	public void close() {
		uploadedParts.forEach(VertexArray::close);
	}

	public static final class MaterialGroup {

		private final MaterialProperties materialProperties;
		private final List<Consumer<CapturingVertexConsumer>> modelPartConsumers = new ArrayList<>();

		public MaterialGroup(ShaderType shaderType, ResourceLocation texture) {
			materialProperties = new MaterialProperties(shaderType, texture, null);
		}

		public void capture(CapturingVertexConsumer consumer) {
			consumer.beginStage(materialProperties);
			modelPartConsumers.forEach(action -> action.accept(consumer));
		}

		public void addCube(MtrModelPart modelPart, double x, double y, double z, boolean flipped, int light) {
			if (modelPart.modelPart != null) {
				modelPartConsumers.add(capturingVertexConsumer -> {
					final PoseStack matrixStack = new PoseStack();
					matrixStack.translate(x, y, z);
					if (flipped) {
						matrixStack.mulPose(Axis.YP.rotationDegrees(180));
					}
					modelPart.modelPart.render(matrixStack, capturingVertexConsumer, light, OverlayTexture.NO_OVERLAY);
				});
			}
		}
	}

	public static final class ObjModel {

		private final float minX;
		private final float minY;
		private final float minZ;
		private final float maxX;
		private final float maxY;
		private final float maxZ;
		private final List<RawMesh> rawMeshes;
		private final RawModel rawModel = new RawModel();

		private ObjModel(
				List<RawMesh> rawMeshes,
				float minX, float minY, float minZ,
				float maxX, float maxY, float maxZ
		) {
			this.minX = minX;
			this.minY = minY;
			this.minZ = minZ;
			this.maxX = maxX;
			this.maxY = maxY;
			this.maxZ = maxZ;
			this.rawMeshes = rawMeshes;
		}

		public List<RawMesh> rawMeshes() {
			return Collections.unmodifiableList(rawMeshes);
		}

		public static Map<String, ObjModel> loadModel(String objString, Function<String, String> mtlResolver, Function<String, ResourceLocation> textureResolver, @Nullable ResourceLocation atlasIndex, boolean splitModel, boolean flipTextureV) {
			if (atlasIndex != null) {
				ATLAS_MANAGER.load(atlasIndex);
			}

			final Map<String, ObjModel> objModels = new HashMap<>();
			ObjModelLoader.loadModel(objString, mtlResolver, textureResolver, ATLAS_MANAGER, splitModel).forEach((key, rawMeshes) -> {
				prepareRawMeshes(rawMeshes, flipTextureV);
				final float[] bounds = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
				rawMeshes.forEach(rawMesh -> {
					rawMesh.vertices.forEach(vertex -> {
						final float x = vertex.position.x();
						final float y = vertex.position.y();
						final float z = vertex.position.z();
						bounds[0] = Math.min(bounds[0], x);
						bounds[1] = Math.min(bounds[1], y);
						bounds[2] = Math.min(bounds[2], z);
						bounds[3] = Math.max(bounds[3], x);
						bounds[4] = Math.max(bounds[4], y);
						bounds[5] = Math.max(bounds[5], z);
					});
				});
				objModels.put(key, new ObjModel(rawMeshes, bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]));
			});

			return objModels;
		}

		public static Map<String, List<RawMesh>> loadRawModel(String objString, Function<String, String> mtlResolver, Function<String, ResourceLocation> textureResolver, @Nullable ResourceLocation atlasIndex, boolean splitModel, boolean flipTextureV) {
			if (atlasIndex != null) {
				ATLAS_MANAGER.load(atlasIndex);
			}

			final Map<String, List<RawMesh>> rawModels = ObjModelLoader.loadModel(objString, mtlResolver, textureResolver, ATLAS_MANAGER, splitModel);
			rawModels.values().forEach(rawMeshes -> prepareRawMeshes(rawMeshes, flipTextureV));
			return rawModels;
		}

		public void addTransformation(ShaderType shaderType, double x, double y, double z, boolean flipped) {
			rawMeshes.forEach(rawMesh -> {
				final RawMesh newRawMesh = new RawMesh(shaderType, rawMesh);
				newRawMesh.applyTranslation((float) x, (float) y, (float) z);
				if (flipped) {
					newRawMesh.applyRotation(new Vector3f(0, 1, 0), 180);
				}
				rawModel.append(newRawMesh);
			});
		}

		public void applyTranslation(double x, double y, double z) {
			rawMeshes.forEach(rawMesh -> rawMesh.applyTranslation((float) x, (float) y, (float) z));
		}

		public void applyRotation(double x, double y, double z) {
			rawMeshes.forEach(rawMesh -> {
				rawMesh.applyRotation(new Vector3f(1, 0, 0), (float) x);
				rawMesh.applyRotation(new Vector3f(0, 1, 0), (float) y);
				rawMesh.applyRotation(new Vector3f(0, 0, 1), (float) z);
			});
		}

		public void applyScale(double x, double y, double z) {
			rawMeshes.forEach(rawMesh -> rawMesh.applyScale((float) x, (float) y, (float) z));
		}

		public void applyMirror(boolean x, boolean y, boolean z) {
			rawMeshes.forEach(rawMesh -> rawMesh.applyMirror(x, y, z, x, y, z));
		}

		public float getMinX() {
			return minX;
		}

		public float getMinY() {
			return minY;
		}

		public float getMinZ() {
			return minZ;
		}

		public float getMaxX() {
			return maxX;
		}

		public float getMaxY() {
			return maxY;
		}

		public float getMaxZ() {
			return maxZ;
		}
		private static void prepareRawMeshes(List<RawMesh> rawMeshes, boolean flipTextureV) {
			rawMeshes.forEach(rawMesh -> {
				rawMesh.applyRotation(new Vector3f(1, 0, 0), 180);
				if (flipTextureV) {
					rawMesh.applyUVMirror(false, true);
				}
			});
		}

	}

	public enum ShaderType {
		CUTOUT, TRANSLUCENT,
		CUTOUT_BRIGHT, TRANSLUCENT_BRIGHT,
		CUTOUT_GLOWING, TRANSLUCENT_GLOWING
	}
}
