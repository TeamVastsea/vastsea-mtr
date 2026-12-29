package org.mtr.mod.resource;

import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.mtr.core.serializer.ReaderBase;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectSet;
import org.joml.Matrix4f;
import net.minecraft.world.phys.AABB;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.render.engine.OptimizedModel;
import org.mtr.mod.render.engine.batch.MaterialProperties;
import org.mtr.mod.Init;
import org.mtr.mod.client.CustomResourceLoader;
import org.mtr.mod.config.Config;
import org.mtr.mod.generated.resource.RailResourceSchema;
import org.mtr.mod.render.DynamicVehicleModel;
import org.mtr.mod.render.GpuObjCompat;
import org.mtr.mod.render.GpuObjDebugStats;
import org.mtr.mod.render.GpuObjRenderer;
import org.mtr.mod.render.InstancingMatrixHelper;
import org.mtr.mod.render.LodModel;
import org.mtr.mod.render.LodModelCache;
import org.mtr.mod.render.ObjBatchKey;
import org.mtr.mod.render.StaticObjMesh;
import org.mtr.mod.render.StoredMatrixTransformations;

import javax.annotation.Nullable;
import java.util.function.Consumer;

public final class RailResource extends RailResourceSchema implements StoredModelResourceBase {

	private static final ObjectSet<String> LOGGED_EMPTY_GPU_CACHE_MODELS = new ObjectOpenHashSet<>();
	public final boolean shouldPreload;
	private final CachedResource<ObjectObjectImmutablePair<OptimizedModelWrapper, DynamicVehicleModel>> cachedRailResource;
	private final CachedResource<RailGpuCache> cachedGpuRailResource;
	private final ResourceProvider resourceProvider;

	public RailResource(ReaderBase readerBase, ResourceProvider resourceProvider) {
		super(readerBase, resourceProvider);
		updateData(readerBase);
		shouldPreload = Config.getClient().matchesPreloadResourcePattern(id);
		this.resourceProvider = resourceProvider;
		cachedRailResource = new CachedResource<>(() -> load(modelResource, textureResource, flipTextureV, 0, resourceProvider), shouldPreload ? Integer.MAX_VALUE : VehicleModel.MODEL_LIFESPAN);
		cachedGpuRailResource = new CachedResource<>(this::createGpuCache, shouldPreload ? Integer.MAX_VALUE : VehicleModel.MODEL_LIFESPAN);
	}

	/**
	 * Used to create the default rail
	 */
	public RailResource(String id, String name, ResourceProvider resourceProvider) {
		super(id, name, "777777", "", "", false, 0, 0, resourceProvider);
		shouldPreload = false;
		this.resourceProvider = resourceProvider;
		cachedRailResource = new CachedResource<>(() -> null, Integer.MAX_VALUE);
		cachedGpuRailResource = new CachedResource<>(() -> new RailGpuCache(new ObjectArrayList<>(), GpuObjDebugStats.RailFallbackReason.STYLE_NOT_OBJ), Integer.MAX_VALUE);
	}

	@Override
	@Nullable
	public OptimizedModelWrapper getOptimizedModel() {
		final ObjectObjectImmutablePair<OptimizedModelWrapper, DynamicVehicleModel> railResource = cachedRailResource.getData(false);
		return railResource == null ? null : railResource.left();
	}

	@Override
	@Nullable
	public DynamicVehicleModel getDynamicVehicleModel() {
		final ObjectObjectImmutablePair<OptimizedModelWrapper, DynamicVehicleModel> railResource = cachedRailResource.getData(false);
		return railResource == null ? null : railResource.right();
	}

	@Nullable
	public LodModel getLodModel(boolean load) {
		LodModel lodModel = LodModelCache.getRail(this);
		if (lodModel == null && load) {
			final ObjectObjectImmutablePair<OptimizedModelWrapper, DynamicVehicleModel> loaded = cachedRailResource.getData(false,
					model -> model.right() == null || LodModelCache.hasParts(model.right()));
			if (loaded == null) {
				return null;
			}
			final ObjectArrayList<LodModel.Part> parts = new ObjectArrayList<>();
			if (loaded.right() != null) {
				LodModelCache.collectParts(loaded.right(), parts);
			}
			lodModel = new LodModel(parts, false);
			LodModelCache.putRail(this, lodModel);
		}
		return lodModel;
	}

	@Override
	public void preload() {
		cachedRailResource.getData(true);
		if (GpuObjCompat.isSupported()) {
			cachedGpuRailResource.getData(true);
		}
	}

	public boolean queueGpu(double x, double y, double z, double yaw, double pitch, boolean flip, float rollDegrees, int light, boolean useDefaultOffset) {
		final boolean collectTimings = GpuObjDebugStats.shouldCollectTimings();
		final long startNanos = collectTimings ? System.nanoTime() : 0;
		try {
			if (!Config.getClient().getEnableGpuObjInstancing()) {
				GpuObjDebugStats.recordRailOutcome(false, GpuObjDebugStats.RailFallbackReason.CONFIG_DISABLED);
				return false;
			}

			if (!GpuObjCompat.isSupported() || !GpuObjRenderer.INSTANCE.canQueueInstanced()) {
				GpuObjDebugStats.recordRailOutcome(false, GpuObjDebugStats.RailFallbackReason.OPTIMIZED_RENDERING_UNAVAILABLE);
				return false;
			}

			final RailGpuCache railGpuCache = cachedGpuRailResource.getData(false);
			if (railGpuCache == null) {
				GpuObjDebugStats.recordRailOutcome(false, GpuObjDebugStats.RailFallbackReason.GPU_CACHE_UNAVAILABLE);
				return false;
			}

			if (!railGpuCache.hasEntries()) {
				GpuObjDebugStats.recordRailOutcome(false, railGpuCache.fallbackReason);
				return false;
			}

			final int packedLight = org.mtr.mod.render.engine.tool.Utilities.exchangeLightmapUVBits(light);
			final StoredMatrixTransformations storedMatrixTransformations = createStoredMatrixTransformations(x, y, z, yaw, pitch, flip, rollDegrees, useDefaultOffset);
			final boolean diagnosticsEnabled = GpuObjDebugStats.isDiagnosticEnabled();
			final Matrix4f diagnosticMatrix = diagnosticsEnabled ? GpuObjRenderer.INSTANCE.captureFrameMatrix(storedMatrixTransformations, InstancingMatrixHelper.ZERO_OFFSET) : null;
			final Vec3 drawOffset = GpuObjDebugStats.shouldSkipCameraOffset() ? InstancingMatrixHelper.ZERO_OFFSET : GpuObjRenderer.INSTANCE.getFrameOffset();
			final Matrix4f drawMatrix = GpuObjRenderer.INSTANCE.captureFrameMatrix(storedMatrixTransformations, drawOffset);
			final OptimizedModelWrapper normalReferenceModel = diagnosticsEnabled ? getOptimizedModel() : null;
			final Consumer<GraphicsContext> fallback = graphicsHolder -> {
				final ObjectObjectImmutablePair<OptimizedModelWrapper, DynamicVehicleModel> railModel = cachedRailResource.getData(true);
				if (railModel != null && railModel.left() != null) {
					storedMatrixTransformations.transform(graphicsHolder, GpuObjRenderer.INSTANCE.getFrameOffset());
					try {
						CustomResourceLoader.OPTIMIZED_RENDERER_WRAPPER.queue(railModel.left(), graphicsHolder, light);
					} finally {
						graphicsHolder.pop();
					}
				}
			};
			boolean queuedAny = false;
			for (final RailGpuCache.Entry entry : railGpuCache.entries) {
				queuedAny = true;
				final GpuObjRenderer.QueuedMesh queuedMesh = GpuObjRenderer.INSTANCE.beginQueue(entry.batchKey, entry.materialProperties, entry.mesh, packedLight, 0xFFFFFFFF, GpuObjDebugStats.Source.RAIL);
				queuedMesh.addFallback(fallback);
				final GpuObjDebugStats.DiagnosticSample diagnosticSample = queuedMesh.queue(drawMatrix, diagnosticMatrix, useDefaultOffset);
				if (diagnosticSample != null) {
					diagnosticSample.setCaptureOffset(drawOffset);
					diagnosticSample.setLight(light, packedLight);
					diagnosticSample.setNormalReference(normalReferenceModel, storedMatrixTransformations.copy(), diagnosticMatrix, true, "rail=" + id);
				}
			}
			GpuObjDebugStats.recordRailOutcome(queuedAny, GpuObjDebugStats.RailFallbackReason.QUEUE_RETURNED_FALSE_AFTER_CACHE_LOOKUP);
			return queuedAny;
		} finally {
			if (collectTimings) {
				GpuObjDebugStats.recordRailQueueNanos(System.nanoTime() - startNanos);
			}
		}
	}

	public static StoredMatrixTransformations createStoredMatrixTransformations(double x, double y, double z, double yaw, double pitch, boolean flip, float rollDegrees, boolean useDefaultOffset) {
		final StoredMatrixTransformations storedMatrixTransformations = useDefaultOffset ? new StoredMatrixTransformations(x, y, z) : new StoredMatrixTransformations();
		if (!useDefaultOffset) {
			storedMatrixTransformations.add(graphicsHolder -> graphicsHolder.translate(x, y, z));
		}
		storedMatrixTransformations.add(graphicsHolder -> {
			graphicsHolder.rotateYRadians((float) (Math.PI / 2 - yaw + (flip ? Math.PI : 0)));
			graphicsHolder.rotateXRadians((float) (Math.PI - pitch * (flip ? -1 : 1)));
			graphicsHolder.rotateZDegrees(rollDegrees);
		});
		return storedMatrixTransformations;
	}

	@Nullable
	private GpuObjModelWrapper getGpuObjModel() {
		return modelResource.endsWith(".obj") ? GpuObjModelRegistry.getOrCreate(modelResource, CustomResourceTools.formatIdentifierWithDefault(textureResource, "png"), flipTextureV, resourceProvider) : null;
	}

	private RailGpuCache createGpuCache() {
		if (!GpuObjCompat.isSupported()) {
			return new RailGpuCache(new ObjectArrayList<>(), GpuObjDebugStats.RailFallbackReason.OPTIMIZED_RENDERING_UNAVAILABLE);
		}

		if (!modelResource.endsWith(".obj")) {
			return new RailGpuCache(new ObjectArrayList<>(), GpuObjDebugStats.RailFallbackReason.STYLE_NOT_OBJ);
		}

		final GpuObjModelWrapper gpuObjModelWrapper = getGpuObjModel();
		if (gpuObjModelWrapper == null) {
			return new RailGpuCache(new ObjectArrayList<>(), GpuObjDebugStats.RailFallbackReason.GPU_CACHE_UNAVAILABLE);
		}

		if (gpuObjModelWrapper.hasTranslucentMeshes()) {
			return new RailGpuCache(new ObjectArrayList<>(), GpuObjDebugStats.RailFallbackReason.HAS_TRANSLUCENT_MESH);
		}

		final ObjectArrayList<RailGpuCache.Entry> entries = new ObjectArrayList<>();
		for (final StaticObjMesh staticObjMesh : gpuObjModelWrapper.getAllMeshes()) {
			final OptimizedModel.ShaderType shaderType = staticObjMesh.shaderType == OptimizedModel.ShaderType.CUTOUT ? RenderStage.EXTERIOR.shaderType : staticObjMesh.shaderType;
			final MaterialProperties materialProperties = new MaterialProperties(shaderType, staticObjMesh.texture, null);
			final ObjBatchKey batchKey = new ObjBatchKey(RenderStage.EXTERIOR, materialProperties);
			entries.add(new RailGpuCache.Entry(staticObjMesh, batchKey, materialProperties));
		}
		if (entries.isEmpty()) {
			logEmptyGpuCache(gpuObjModelWrapper);
			return new RailGpuCache(new ObjectArrayList<>(), GpuObjDebugStats.RailFallbackReason.GPU_CACHE_EMPTY);
		}
		return new RailGpuCache(entries, null);
	}

	private void logEmptyGpuCache(GpuObjModelWrapper gpuObjModelWrapper) {
		if (LOGGED_EMPTY_GPU_CACHE_MODELS.add(modelResource)) {
			Init.LOGGER.warn("[{}] GPU rail cache is empty; wrapper groups={}, meshes={}, translucent={}, sampleGroups={}", modelResource, gpuObjModelWrapper.getGroupCount(), gpuObjModelWrapper.getMeshCount(), gpuObjModelWrapper.hasTranslucentMeshes(), sampleGroups(gpuObjModelWrapper.getGroupNames()));
		}
	}

	private static String sampleGroups(Iterable<String> groupNames) {
		final StringBuilder stringBuilder = new StringBuilder();
		int count = 0;
		for (final String groupName : groupNames) {
			if (count >= 8) {
				stringBuilder.append(", ...");
				break;
			}
			if (count > 0) {
				stringBuilder.append(", ");
			}
			stringBuilder.append(groupName);
			count++;
		}
		return count == 0 ? "<none>" : stringBuilder.toString();
	}

	public String getId() {
		return id;
	}

	public String getName() {
		return Component.translatable(name).getString();
	}

	public int getColor() {
		return CustomResourceTools.colorStringToInt(color);
	}

	public double getRepeatInterval() {
		return repeatInterval;
	}

	public double getModelYOffset() {
		return modelYOffset;
	}

	public static String getIdWithoutDirection(String id) {
		return id.endsWith("_1") || id.endsWith("_2") ? id.substring(0, id.length() - 2) : id;
	}
}
