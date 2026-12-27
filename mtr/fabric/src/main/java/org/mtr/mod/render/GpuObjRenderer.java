package org.mtr.mod.render;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLCapabilities;
import org.mtr.libraries.it.unimi.dsi.fastutil.bytes.ByteArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.mtr.mapping.holder.Matrix4f;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.render.batch.MaterialProperties;
import org.mtr.mapping.render.object.InstancedDrawHelper;
import org.mtr.mapping.render.object.VertexArray;
import org.mtr.mapping.render.object.VertexBuffer;
import org.mtr.mapping.render.shader.ShaderManager;
import org.mtr.mapping.render.vertex.VertexAttributeMapping;
import org.mtr.mapping.render.vertex.VertexAttributeState;
import org.mtr.mapping.render.vertex.VertexAttributeSource;
import org.mtr.mapping.render.vertex.VertexAttributeType;
import org.mtr.mod.Init;
import org.mtr.mod.data.IGui;
import org.mtr.mod.resource.RenderStage;

import javax.annotation.Nullable;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Consumer;

public final class GpuObjRenderer implements IGui {

	public static final GpuObjRenderer INSTANCE = new GpuObjRenderer();

	public static final VertexAttributeMapping VERTEX_ATTRIBUTE_MAPPING = new VertexAttributeMapping.Builder()
			.set(VertexAttributeType.COLOR, VertexAttributeSource.INSTANCE_BUFFER)
			.set(VertexAttributeType.UV_OVERLAY, VertexAttributeSource.GLOBAL)
			.set(VertexAttributeType.UV_LIGHTMAP, VertexAttributeSource.INSTANCE_BUFFER)
			.set(VertexAttributeType.MATRIX_MODEL, VertexAttributeSource.INSTANCE_BUFFER)
			.build();

	static {
		Init.LOGGER.info(
				"GPU instance mapping: stride={}, colorPtr={}, lightPtr={}, matrixPtr={}",
				VERTEX_ATTRIBUTE_MAPPING.strideInstance,
				VERTEX_ATTRIBUTE_MAPPING.pointers.get(VertexAttributeType.COLOR),
				VERTEX_ATTRIBUTE_MAPPING.pointers.get(VertexAttributeType.UV_LIGHTMAP),
				VERTEX_ATTRIBUTE_MAPPING.pointers.get(VertexAttributeType.MATRIX_MODEL)
		);
	}

	private static final int MATRIX_FLOATS = 16;
	private static final int MATRIX_BYTES = MATRIX_FLOATS * Float.BYTES;
	private static final int INSTANCE_HEADER_BYTES = Integer.BYTES + Integer.BYTES;
	private static final int INSTANCE_STRIDE = MATRIX_BYTES + INSTANCE_HEADER_BYTES;
	private static final VertexAttributeState DEFAULT_DRAW_STATE = new VertexAttributeState(ARGB_WHITE, GraphicsHolder.getDefaultLight(), org.mtr.mapping.render.tool.Utilities.create());
	private static boolean loggedMissingInstanceDivisorSupport;
	private static boolean loggedRenderFailure;
	private static final VertexAttributeType[] INSTANCE_ATTRIBUTES = {VertexAttributeType.COLOR, VertexAttributeType.UV_LIGHTMAP, VertexAttributeType.MATRIX_MODEL};

	private final ShaderManager shaderManager = new ShaderManager();
	private final VertexBuffer instanceBuffer = new VertexBuffer();
	private final Object2ObjectOpenHashMap<ObjBatchKey, BatchEntry> batches = new Object2ObjectOpenHashMap<>();
	private final ObjectArrayList<BatchEntry> activeBatches = new ObjectArrayList<>();
	private final ObjectArrayList<BatchEntry>[] activeOpaqueBatchesByStage = createBatchLists();
	private final byte[] scratchInstanceData = new byte[INSTANCE_STRIDE];
	private final ByteBuffer scratchInstanceBuffer = ByteBuffer.wrap(scratchInstanceData).order(ByteOrder.nativeOrder());
	private final FloatBuffer scratchMatrixBuffer = ByteBuffer.wrap(scratchInstanceData, INSTANCE_HEADER_BYTES, MATRIX_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer();
	private ByteBuffer byteBuffer = createByteBuffer(INSTANCE_STRIDE);
	private double frameOffsetX;
	private double frameOffsetY;
	private double frameOffsetZ;
	private boolean frameActive;
	private boolean renderingShadows;
	private boolean failed;
	@Nullable
	private GraphicsHolder frameGraphicsHolder;

	private GpuObjRenderer() {
	}

	public void beginFrame(Vector3d offset, GraphicsHolder graphicsHolder, boolean renderingShadows) {
		frameOffsetX = offset.getXMapped();
		frameOffsetY = offset.getYMapped();
		frameOffsetZ = offset.getZMapped();
		frameActive = true;
		this.renderingShadows = renderingShadows;
		frameGraphicsHolder = graphicsHolder;
	}

	public void reloadShaders() {
		shaderManager.reloadShaders();
	}

	public void reload() {
		clear();
		batches.clear();
		failed = false;
		shaderManager.reloadShaders();
	}

	public Vector3d getFrameOffset() {
		return new Vector3d(frameOffsetX, frameOffsetY, frameOffsetZ);
	}

	public Matrix4f captureFrameMatrix(StoredMatrixTransformations storedMatrixTransformations, Vector3d offset) {
		return InstancingMatrixHelper.captureMatrix(frameGraphicsHolder, storedMatrixTransformations, offset);
	}

	public boolean isFrameActive() {
		return !failed && frameActive && frameGraphicsHolder != null;
	}

	public boolean canQueueVehicle() {
		return isFrameActive() && !renderingShadows && GL.getCapabilities().OpenGL33
				&& org.mtr.mapping.render.tool.Utilities.canUseCustomShader();
	}

	public boolean canQueueInstanced() {
		if (!isFrameActive()) {
			return false;
		}
		final GLCapabilities capabilities = GL.getCapabilities();
		return capabilities.OpenGL33 || capabilities.GL_ARB_instanced_arrays;
	}

	public void queueVehicle(VertexArray vertexArray, ObjBatchKey batchKey, Matrix4f drawMatrix, int light, Consumer<GraphicsHolder> fallback) {
		final MaterialProperties material = vertexArray.materialProperties;
		final boolean disableDistanceFog = VehicleRenderContext.isDistanceFogDisabled();
		final ObjBatchKey effectiveBatchKey = disableDistanceFog ? new ObjBatchKey(batchKey.renderStage, material, true) : batchKey;
		final BatchEntry batch = getBatch(effectiveBatchKey, material);
		final boolean newBatch = batch.activeMeshes.isEmpty();
		final MeshEntry mesh = batch.meshes.computeIfAbsent(vertexArray, key -> new MeshEntry(vertexArray));
		final boolean newMesh = mesh.instanceCount == 0;
		if (newMesh) {
			batch.activeMeshes.add(mesh);
		}
		scratchInstanceBuffer.clear();
		putPackedColor(material.vertexAttributeState.color == null ? ARGB_WHITE : material.vertexAttributeState.color);
		putPackedLight(material.vertexAttributeState.lightmapUV == null ? org.mtr.mapping.render.tool.Utilities.exchangeLightmapUVBits(light) : material.vertexAttributeState.lightmapUV);
		scratchMatrixBuffer.clear();
		drawMatrix.writeTo(scratchMatrixBuffer);
		mesh.addInstance(scratchInstanceData);
		mesh.fallbacks.add(graphicsHolder -> VehicleRenderContext.run(disableDistanceFog, () -> fallback.accept(graphicsHolder)));
		GpuObjDebugStats.recordInstanceQueued(GpuObjDebugStats.Source.VEHICLE, newBatch, newMesh);
	}

	@Nullable
	public GpuObjDebugStats.DiagnosticSample queue(ObjBatchKey batchKey, MaterialProperties materialProperties, StaticObjMesh staticObjMesh, Matrix4f drawMatrix, @Nullable Matrix4f diagnosticMatrix, int packedLight, int packedColor, boolean useDefaultOffset, GpuObjDebugStats.Source source) {
		return beginQueue(batchKey, materialProperties, staticObjMesh, packedLight, packedColor, source).queue(drawMatrix, diagnosticMatrix, useDefaultOffset);
	}

	public QueuedMesh beginQueue(ObjBatchKey batchKey, MaterialProperties materialProperties, StaticObjMesh staticObjMesh, int packedLight, int packedColor, GpuObjDebugStats.Source source) {
		final BatchEntry batchEntry = getBatch(batchKey, materialProperties);
		final boolean newBatch = batchEntry.activeMeshes.isEmpty();
		final MeshEntry meshEntry = batchEntry.meshes.computeIfAbsent(staticObjMesh, key -> new MeshEntry(staticObjMesh));
		final boolean newMesh = meshEntry.instanceCount == 0;
		if (meshEntry.instanceCount == 0) {
			batchEntry.activeMeshes.add(meshEntry);
		}

		final int effectivePackedColor = packedColor == ARGB_WHITE ? staticObjMesh.materialColor : packedColor;
		final int effectivePackedLight = materialProperties.vertexAttributeState.lightmapUV == null ? packedLight : materialProperties.vertexAttributeState.lightmapUV;
		return new QueuedMesh(source, batchKey, staticObjMesh, meshEntry, newBatch, newMesh, effectivePackedColor, effectivePackedLight, materialProperties);
	}

	private BatchEntry getBatch(ObjBatchKey batchKey, MaterialProperties materialProperties) {
		final BatchEntry batch = batches.computeIfAbsent(batchKey, key -> new BatchEntry(materialProperties, batchKey.disableDistanceFog));
		if (!batch.activeThisFrame) {
			batch.activeThisFrame = true;
			activeBatches.add(batch);
			if (!batchKey.translucent) {
				activeOpaqueBatchesByStage[batchKey.renderStage.ordinal()].add(batch);
			}
		}
		return batch;
	}

	private GpuObjDebugStats.DiagnosticSample queue(MeshEntry meshEntry, ObjBatchKey batchKey, StaticObjMesh staticObjMesh, Matrix4f drawMatrix, @Nullable Matrix4f diagnosticMatrix, int effectivePackedLight, int effectivePackedColor, boolean useDefaultOffset, GpuObjDebugStats.Source source, boolean newBatch, boolean newMesh, MaterialProperties materialProperties) {
		scratchInstanceBuffer.clear();
		putPackedColor(effectivePackedColor);
		putPackedLight(effectivePackedLight);
		scratchMatrixBuffer.clear();
		drawMatrix.writeTo(scratchMatrixBuffer);
		return queuePrepared(meshEntry, batchKey, staticObjMesh, drawMatrix, diagnosticMatrix, effectivePackedLight, effectivePackedColor, useDefaultOffset, source, newBatch, newMesh, materialProperties);
	}

	private GpuObjDebugStats.DiagnosticSample queuePrepared(MeshEntry meshEntry, ObjBatchKey batchKey, StaticObjMesh staticObjMesh, @Nullable Matrix4f drawMatrix, @Nullable Matrix4f diagnosticMatrix, int effectivePackedLight, int effectivePackedColor, boolean useDefaultOffset, GpuObjDebugStats.Source source, boolean newBatch, boolean newMesh, MaterialProperties materialProperties) {
		final GpuObjDebugStats.DiagnosticSample diagnosticSample = GpuObjDebugStats.captureDiagnosticSample(source, batchKey, staticObjMesh, diagnosticMatrix == null ? drawMatrix : diagnosticMatrix, useDefaultOffset);
		if (diagnosticSample != null) {
			diagnosticSample.setInstanceColor(effectivePackedColor);
			diagnosticSample.setInstanceLight(effectivePackedLight);
			diagnosticSample.setMaterialState(materialProperties, staticObjMesh);
			if (drawMatrix != null) {
				diagnosticSample.setPreparedDrawMatrix(drawMatrix);
			}
			meshEntry.diagnosticSample = diagnosticSample;
		}
		meshEntry.addInstance(scratchInstanceData);
		GpuObjDebugStats.recordInstanceQueued(source, newBatch, newMesh);
		return diagnosticSample;
	}

	private void putPackedColor(int packedColor) {
		scratchInstanceBuffer.put((byte) ((packedColor >>> 24) & 0xFF));
		scratchInstanceBuffer.put((byte) ((packedColor >>> 16) & 0xFF));
		scratchInstanceBuffer.put((byte) ((packedColor >>> 8) & 0xFF));
		scratchInstanceBuffer.put((byte) (packedColor & 0xFF));
	}

	private void putPackedLight(int packedLight) {
		scratchInstanceBuffer.putShort((short) (packedLight >>> 16));
		scratchInstanceBuffer.putShort((short) packedLight);
	}

	public void renderOpaque(Vector3d offset) {
		final boolean collectTimings = GpuObjDebugStats.shouldCollectTimings();
		final long startNanos = collectTimings ? System.nanoTime() : 0;
		try {
			if (activeBatches.isEmpty()) {
				return;
			}
			if (!shaderManager.isReady()) {
				shaderManager.reloadShaders();
				if (!shaderManager.isReady()) {
					throw new IllegalStateException("Instanced shaders unavailable");
				}
			}

			try (final GpuObjGlStateGuard ignored = GpuObjGlStateGuard.capture()) {
				for (final RenderStage renderStage : RenderStage.values()) {
					final ObjectArrayList<BatchEntry> batchEntries = activeOpaqueBatchesByStage[renderStage.ordinal()];
					for (int i = 0; i < batchEntries.size(); i++) {
						final BatchEntry batchEntry = batchEntries.get(i);
						final boolean diagnosticBatch = batchEntry.hasDiagnosticSample(GpuObjDebugStats.Source.VEHICLE);
						final GpuObjGlStateGuard.State beforeState = diagnosticBatch ? GpuObjGlStateGuard.captureState() : null;
						VehicleRenderContext.render(batchEntry.disableDistanceFog, () -> renderBatch(batchEntry, offset));
						if (diagnosticBatch) {
							GpuObjDebugStats.recordVehicleBatchGlState(beforeState, GpuObjGlStateGuard.captureState());
						}
					}
				}
			}
		} catch (RuntimeException e) {
			failed = true;
			GpuObjDebugStats.recordRenderFailure(e);
			if (!loggedRenderFailure) {
				loggedRenderFailure = true;
				Init.LOGGER.warn("GPU OBJ instancing failed; using ordinary rendering until resources reload", e);
			}
		} finally {
			if (collectTimings) {
				GpuObjDebugStats.recordRenderOpaqueNanos(System.nanoTime() - startNanos);
			}
		}
	}

	public void drawFallbacks() {
		if (!failed) {
			return;
		}
		final Set<Consumer<GraphicsHolder>> fallbacks = Collections.newSetFromMap(new IdentityHashMap<>());
		for (final BatchEntry batch : activeBatches) {
			for (final MeshEntry mesh : batch.activeMeshes) {
				if (!mesh.drawn) {
					fallbacks.addAll(mesh.fallbacks);
				}
			}
		}
		fallbacks.forEach(fallback -> fallback.accept(frameGraphicsHolder));
	}

	private void renderBatch(BatchEntry batchEntry, Vector3d offset) {
		final MaterialProperties activeMaterialProperties = batchEntry.materialProperties;
		boolean shaderStateSet = false;
		try {
			shaderManager.setupShaderBatchState(activeMaterialProperties);
			shaderStateSet = true;
			uploadBatchInstances(batchEntry);
			for (int i = 0; i < batchEntry.activeMeshes.size(); i++) {
				render(activeMaterialProperties, batchEntry.activeMeshes.get(i), offset);
			}
		} finally {
			try {
				if (shaderStateSet) {
					shaderManager.cleanupShaderBatchState();
				}
			} finally {
				GpuObjGlStateGuard.clearInstanceBufferBinding();
			}
		}
	}

	public void clear() {
		for (int i = 0; i < activeBatches.size(); i++) {
			final BatchEntry batchEntry = activeBatches.get(i);
			batchEntry.clear();
			batchEntry.activeThisFrame = false;
		}
		activeBatches.clear();
		for (final ObjectArrayList<BatchEntry> batchEntries : activeOpaqueBatchesByStage) {
			batchEntries.clear();
		}
		frameActive = false;
		frameGraphicsHolder = null;
	}

	public static void setupInstanceAttributes(VertexArray vertexArray) {
		final boolean supported = InstancedDrawHelper.setupInstanceAttributes(vertexArray, INSTANCE.instanceBuffer, VERTEX_ATTRIBUTE_MAPPING, VertexAttributeType.COLOR, VertexAttributeType.UV_LIGHTMAP, VertexAttributeType.MATRIX_MODEL);
		if (!supported && !loggedMissingInstanceDivisorSupport) {
			loggedMissingInstanceDivisorSupport = true;
			Init.LOGGER.warn("[MTR Debug] GPU instancing is missing glVertexAttribDivisor support; instance attributes will not advance per instance.");
		}
	}

	private void render(MaterialProperties materialProperties, MeshEntry meshEntry, Vector3d offset) {
		final int instanceCount = meshEntry.instanceCount;
		if (instanceCount == 0) {
			return;
		}

		final VertexArray vertexArray = meshEntry.getOrCreateVertexArray(materialProperties);
		final boolean sharedVehicleArray = meshEntry.staticObjMesh == null;
		vertexArray.bind();
		try {
			if (sharedVehicleArray) {
				setVehicleInstanceAttributes(true);
			}
			drawMesh(materialProperties, meshEntry, offset, vertexArray);
		} finally {
			if (sharedVehicleArray) {
				// These attributes are global in the ordinary VAO.
				setVehicleInstanceAttributes(false);
			}
		}
	}

	private static void setVehicleInstanceAttributes(boolean enabled) {
		for (final VertexAttributeType attribute : INSTANCE_ATTRIBUTES) {
			attribute.toggleAttributeArray(enabled);
			for (int i = 0; i < attribute.span; i++) {
				GL33.glVertexAttribDivisor(attribute.location + i, enabled ? 1 : 0);
			}
		}
	}

	private void drawMesh(MaterialProperties materialProperties, MeshEntry meshEntry, Vector3d offset, VertexArray vertexArray) {
		InstancedDrawHelper.setupInstanceAttributePointers(instanceBuffer, VERTEX_ATTRIBUTE_MAPPING, meshEntry.instanceOffsetBytes, INSTANCE_ATTRIBUTES);
		DEFAULT_DRAW_STATE.apply();
		materialProperties.vertexAttributeState.apply();
		if (meshEntry.diagnosticSample != null) {
			meshEntry.diagnosticSample.setDrawVertexArrayState(vertexArray.materialProperties);
		}
		GpuObjDebugStats.finalizeDiagnosticSample(meshEntry.diagnosticSample, offset, meshEntry.instanceCount);
		final boolean collectTimings = GpuObjDebugStats.shouldCollectTimings();
		final long drawStartNanos = collectTimings ? System.nanoTime() : 0;
		InstancedDrawHelper.drawElementsInstanced(vertexArray, meshEntry.instanceCount);
		meshEntry.drawn = true;
		if (collectTimings) {
			GpuObjDebugStats.recordInstanceDrawNanos(System.nanoTime() - drawStartNanos);
		}
		GpuObjDebugStats.recordDrawInstanced();
	}

	private void uploadBatchInstances(BatchEntry batchEntry) {
		int payloadSize = 0;
		for (int i = 0; i < batchEntry.activeMeshes.size(); i++) {
			final MeshEntry meshEntry = batchEntry.activeMeshes.get(i);
			payloadSize += meshEntry.payload.size();
		}

		if (payloadSize == 0) {
			return;
		}

		ensureCapacity(payloadSize);
		byteBuffer.clear();
		for (int i = 0; i < batchEntry.activeMeshes.size(); i++) {
			final MeshEntry meshEntry = batchEntry.activeMeshes.get(i);
			meshEntry.instanceOffsetBytes = byteBuffer.position();
			byteBuffer.put(meshEntry.payload.elements(), 0, meshEntry.payload.size());
		}
		byteBuffer.flip();
		final boolean collectTimings = GpuObjDebugStats.shouldCollectTimings();
		final long uploadStartNanos = collectTimings ? System.nanoTime() : 0;
		InstancedDrawHelper.uploadInstances(instanceBuffer, byteBuffer, payloadSize);
		if (collectTimings) {
			GpuObjDebugStats.recordInstanceUploadNanos(System.nanoTime() - uploadStartNanos);
		}
	}

	private void ensureCapacity(int requiredBytes) {
		final int minimumCapacity = Math.max(INSTANCE_STRIDE, requiredBytes);
		if (byteBuffer.capacity() < requiredBytes) {
			byteBuffer = createByteBuffer(minimumCapacity);
		}
	}

	private static ByteBuffer createByteBuffer(int capacity) {
		return ByteBuffer.allocateDirect(capacity).order(ByteOrder.nativeOrder());
	}

	@SuppressWarnings("unchecked")
	private static ObjectArrayList<BatchEntry>[] createBatchLists() {
		final ObjectArrayList<BatchEntry>[] batchLists = new ObjectArrayList[RenderStage.values().length];
		for (int i = 0; i < batchLists.length; i++) {
			batchLists[i] = new ObjectArrayList<>();
		}
		return batchLists;
	}

	private static final class BatchEntry {

		private final MaterialProperties materialProperties;
		private final boolean disableDistanceFog;
		private final Object2ObjectOpenHashMap<Object, MeshEntry> meshes = new Object2ObjectOpenHashMap<>();
		private final ObjectArrayList<MeshEntry> activeMeshes = new ObjectArrayList<>();
		private boolean activeThisFrame;

		private BatchEntry(MaterialProperties materialProperties, boolean disableDistanceFog) {
			this.materialProperties = materialProperties;
			this.disableDistanceFog = disableDistanceFog;
		}

		private void clear() {
			for (int i = 0; i < activeMeshes.size(); i++) {
				final MeshEntry mesh = activeMeshes.get(i);
				if (mesh.staticObjMesh == null) {
					// Vehicle VAOs are owned and may be retired by the ordinary cache.
					meshes.remove(mesh.vertexArray);
				}
				mesh.clear();
			}
			activeMeshes.clear();
		}

		private boolean hasDiagnosticSample(GpuObjDebugStats.Source source) {
			for (int i = 0; i < activeMeshes.size(); i++) {
				if (activeMeshes.get(i).hasDiagnosticSample(source)) {
					return true;
				}
			}
			return false;
		}
	}

	private static final class MeshEntry {

		@Nullable
		private final StaticObjMesh staticObjMesh;
		private final ObjectArrayList<Consumer<GraphicsHolder>> fallbacks = new ObjectArrayList<>();
		private boolean drawn;
		private final ByteArrayList payload = new ByteArrayList();
		private VertexArray vertexArray;
		private GpuObjDebugStats.DiagnosticSample diagnosticSample;
		private int instanceOffsetBytes;
		private int instanceCount;

		private MeshEntry(StaticObjMesh staticObjMesh) {
			this.staticObjMesh = staticObjMesh;
		}

		private MeshEntry(VertexArray vertexArray) {
			this.staticObjMesh = null;
			this.vertexArray = vertexArray;
		}

		private void clear() {
			fallbacks.clear();
			drawn = false;
			diagnosticSample = null;
			payload.clear();
			instanceOffsetBytes = 0;
			instanceCount = 0;
		}

		private void addInstance(byte[] instanceData) {
			payload.addElements(payload.size(), instanceData, 0, INSTANCE_STRIDE);
			instanceCount++;
		}

		private boolean hasDiagnosticSample(GpuObjDebugStats.Source source) {
			return diagnosticSample != null && diagnosticSample.isSource(source);
		}

		private VertexArray getOrCreateVertexArray(MaterialProperties materialProperties) {
			if (vertexArray == null) {
				vertexArray = staticObjMesh.createVertexArray(materialProperties);
			}
			return vertexArray;
		}
	}

	public final class QueuedMesh {

		private final GpuObjDebugStats.Source source;
		private final ObjBatchKey batchKey;
		private final StaticObjMesh staticObjMesh;
		private final MeshEntry meshEntry;
		private final boolean newBatch;
		private final boolean newMesh;
		private final int effectivePackedColor;
		private final int effectivePackedLight;
		private final MaterialProperties materialProperties;
		private boolean recordedActiveState;

		private QueuedMesh(GpuObjDebugStats.Source source, ObjBatchKey batchKey, StaticObjMesh staticObjMesh, MeshEntry meshEntry, boolean newBatch, boolean newMesh, int effectivePackedColor, int effectivePackedLight, MaterialProperties materialProperties) {
			this.source = source;
			this.batchKey = batchKey;
			this.staticObjMesh = staticObjMesh;
			this.meshEntry = meshEntry;
			this.newBatch = newBatch;
			this.newMesh = newMesh;
			this.effectivePackedColor = effectivePackedColor;
			this.effectivePackedLight = effectivePackedLight;
			this.materialProperties = materialProperties;
		}

		public void addFallback(Consumer<GraphicsHolder> fallback) {
			meshEntry.fallbacks.add(fallback);
		}

		@Nullable
		public GpuObjDebugStats.DiagnosticSample queue(Matrix4f drawMatrix, @Nullable Matrix4f diagnosticMatrix, boolean useDefaultOffset) {
			final boolean recordNewBatch = !recordedActiveState && newBatch;
			final boolean recordNewMesh = !recordedActiveState && newMesh;
			recordedActiveState = true;
			return GpuObjRenderer.this.queue(meshEntry, batchKey, staticObjMesh, drawMatrix, diagnosticMatrix, effectivePackedLight, effectivePackedColor, useDefaultOffset, source, recordNewBatch, recordNewMesh, materialProperties);
		}

	}
}
