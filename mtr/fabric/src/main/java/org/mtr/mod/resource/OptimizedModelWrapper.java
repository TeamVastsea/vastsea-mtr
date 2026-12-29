package org.mtr.mod.resource;

import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mapping.annotation.MappedMethod;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.mapper.ModelPartExtension;
import org.mtr.mapping.mapper.OptimizedModel;
import org.mtr.mapping.mapper.OptimizedRenderer;
import org.mtr.mapping.render.batch.MaterialProperties;
import org.mtr.mapping.render.object.VertexArray;
import org.mtr.mapping.render.vertex.VertexAttributeSource;
import org.mtr.mapping.render.vertex.VertexAttributeType;
import org.mtr.mod.Init;
import org.mtr.mod.render.ObjBatchKey;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public final class OptimizedModelWrapper {
	/**
	 * Used as a fallback texture if a face does not have a texture
	 */
	public static final Identifier WHITE_TEXTURE = new Identifier(Init.MOD_ID, "textures/block/white.png");

	@Nullable
	final OptimizedModel optimizedModel;
	private final boolean objOnly;
	@Nullable
	private VehicleMeshes vehicleMeshes;

	public static OptimizedModelWrapper fromMaterialGroups(@Nullable ObjectArrayList<MaterialGroupWrapper> materialGroupList) {
		return new OptimizedModelWrapper(OptimizedRenderer.hasOptimizedRendering() && materialGroupList != null ? OptimizedModel.fromMaterialGroups(materialGroupList.stream().map(materialGroup -> materialGroup.materialGroup).filter(Objects::nonNull).collect(Collectors.toList())) : null);
	}

	public static OptimizedModelWrapper fromObjModels(@Nullable ObjectArrayList<ObjModelWrapper> objModels) {
		return new OptimizedModelWrapper(OptimizedRenderer.hasOptimizedRendering() && objModels != null ? OptimizedModel.fromObjModels(objModels.stream().map(objModel -> objModel.objModel).filter(Objects::nonNull).collect(Collectors.toList())) : null, true);
	}

	private OptimizedModelWrapper(@Nullable OptimizedModel optimizedModel) {
		this(optimizedModel, false);
	}

	private OptimizedModelWrapper(@Nullable OptimizedModel optimizedModel, boolean objOnly) {
		this.optimizedModel = optimizedModel;
		this.objOnly = objOnly;
	}

	public OptimizedModelWrapper(@Nullable OptimizedModelWrapper optimizedModel1, @Nullable OptimizedModelWrapper optimizedModel2) {
		final boolean nonNull1 = optimizedModel1 != null && optimizedModel1.optimizedModel != null;
		final boolean nonNull2 = optimizedModel2 != null && optimizedModel2.optimizedModel != null;
		objOnly = (!nonNull1 || optimizedModel1.objOnly) && (!nonNull2 || optimizedModel2.objOnly);
		if (OptimizedRenderer.hasOptimizedRendering()) {
			if (nonNull1 && nonNull2) {
				optimizedModel = new OptimizedModel(optimizedModel1.optimizedModel, optimizedModel2.optimizedModel);
			} else if (nonNull1) {
				optimizedModel = optimizedModel1.optimizedModel;
			} else if (nonNull2) {
				optimizedModel = optimizedModel2.optimizedModel;
			} else {
				optimizedModel = null;
			}
		} else {
			optimizedModel = null;
		}
	}

	VehicleMeshes getVehicleMeshes() {
		if (vehicleMeshes == null) {
			vehicleMeshes = objOnly && optimizedModel != null ? VehicleMeshes.create(optimizedModel, this) : new VehicleMeshes(Collections.emptyList(), this);
		}
		return vehicleMeshes;
	}

	static final class VehicleMeshes {

		private static final Field UPLOADED_PARTS = findUploadedParts();
		final List<VehicleMesh> instanced;
		final OptimizedModelWrapper ordinary;

		private VehicleMeshes(List<VehicleMesh> instanced, OptimizedModelWrapper ordinary) {
			this.instanced = instanced;
			this.ordinary = ordinary;
		}

		private static VehicleMeshes create(OptimizedModel model, OptimizedModelWrapper original) {
			if (UPLOADED_PARTS != null) {
				try {
					// Reuse the baked geometry, including mirrored parts and their local transforms.
					final List<VehicleMesh> instanced = new ArrayList<>();
					final List<VertexArray> ordinary = new ArrayList<>();
					for (final Object part : (List<?>) UPLOADED_PARTS.get(model)) {
						if (!(part instanceof VertexArray)) {
							return new VehicleMeshes(Collections.emptyList(), original);
						}
						final VertexArray vertexArray = (VertexArray) part;
						final MaterialProperties material = vertexArray.materialProperties;
						final OptimizedModel.ShaderType shader = material.shaderType;
						if (!material.translucent && !material.cutoutHack && material.writeDepthBuf
								&& (shader == RenderStage.EXTERIOR.shaderType || shader == RenderStage.INTERIOR.shaderType)
								&& vertexArray.mapping.sources.get(VertexAttributeType.COLOR) == VertexAttributeSource.GLOBAL
								&& vertexArray.mapping.sources.get(VertexAttributeType.UV_LIGHTMAP) == VertexAttributeSource.GLOBAL
								&& vertexArray.mapping.sources.get(VertexAttributeType.MATRIX_MODEL) == VertexAttributeSource.GLOBAL) {
							instanced.add(new VehicleMesh(vertexArray, shader == RenderStage.EXTERIOR.shaderType ? RenderStage.EXTERIOR : RenderStage.INTERIOR));
						} else {
							ordinary.add(vertexArray);
						}
					}
					if (!instanced.isEmpty()) {
						return new VehicleMeshes(instanced, new OptimizedModelWrapper(ordinary.isEmpty() ? null : new OptimizedModel(ordinary)));
					}
				} catch (ReflectiveOperationException | RuntimeException e) {
					Init.LOGGER.warn("Cannot get OBJ vehicle meshes for instancing", e);
				}
			}
			return new VehicleMeshes(Collections.emptyList(), original);
		}

		@Nullable
		private static Field findUploadedParts() {
			try {
				final Field field = OptimizedModel.class.getDeclaredField("uploadedParts");
				field.setAccessible(true);
				return field;
			} catch (ReflectiveOperationException | RuntimeException ignored) {
				return null;
			}
		}
	}

	static final class VehicleMesh {

		final VertexArray vertexArray;
		final ObjBatchKey batchKey;
		final OptimizedModelWrapper ordinary;

		private VehicleMesh(VertexArray vertexArray, RenderStage renderStage) {
			this.vertexArray = vertexArray;
			batchKey = new ObjBatchKey(renderStage, vertexArray.materialProperties);
			ordinary = new OptimizedModelWrapper(new OptimizedModel(Collections.singletonList(vertexArray)));
		}
	}

	public static final class MaterialGroupWrapper {

		@Nullable
		private final OptimizedModel.MaterialGroup materialGroup;

		@MappedMethod
		public MaterialGroupWrapper(OptimizedModel.ShaderType shaderType, Identifier texture) {
			materialGroup = OptimizedRenderer.hasOptimizedRendering() ? new OptimizedModel.MaterialGroup(shaderType, texture) : null;
		}

		@MappedMethod
		public void addCube(ModelPartExtension modelPart, double x, double y, double z, boolean flipped, int light) {
			if (materialGroup != null) {
				materialGroup.addCube(modelPart, x, y, z, flipped, light);
			}
		}
	}

	public static final class ObjModelWrapper {

		public final OptimizedModel.ObjModel objModel;

		public ObjModelWrapper(OptimizedModel.ObjModel objModel) {
			this.objModel = objModel;
		}

		public void addTransformation(OptimizedModel.ShaderType shaderType, double x, double y, double z, boolean flipped) {
			objModel.addTransformation(shaderType, x, y, z, flipped);
		}
	}
}
