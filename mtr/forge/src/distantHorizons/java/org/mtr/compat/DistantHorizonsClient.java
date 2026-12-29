package org.mtr.compat;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.config.EDhApiMaxHorizontalResolution;
import com.seibel.distanthorizons.api.enums.config.EDhApiRenderingEngine;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiRenderPass;
import com.seibel.distanthorizons.api.interfaces.config.client.IDhApiGraphicsConfig;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiCustomRenderRegister;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderSetupEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.mtr.core.data.Rail;
import org.mtr.core.data.TransportMode;
import org.mtr.core.data.VehicleCar;
import org.mtr.core.tool.Vector;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.Box;
import org.mtr.mapping.holder.ClientWorld;
import org.mtr.mapping.holder.LightType;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mapping.mapper.MinecraftClientHelper;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.OptimizedRenderer;
import org.mtr.compat.mixin.OptimizedRendererShaderAccessor;
import org.mtr.mod.Init;
import org.mtr.mod.client.CustomResourceLoader;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.config.Config;
import org.mtr.mod.render.DistantHorizonsCompat;
import org.mtr.mod.render.LodModel;
import org.mtr.mod.render.PositionAndRotation;
import org.mtr.mod.render.MainRenderer;
import org.mtr.mod.resource.RailResource;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mod.EventBusSubscriber(modid = Init.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DistantHorizonsClient {

	@SubscribeEvent
	public static void setup(FMLClientSetupEvent event) {
		if (ModList.get().isLoaded("distanthorizons")) {
			event.enqueueWork(() -> {
				try {
					if (DhApi.getApiMajorVersion() == 7 && DhApi.getApiMinorVersion() >= 2) {
						DistantHorizonsCompat.instance = new Renderer();
					} else {
						Init.LOGGER.info("MTR Distant Horizons support requires DH API 7.2 or later in the 7.x series");
					}
				} catch (LinkageError error) {
					Init.LOGGER.warn("Could not load the MTR Distant Horizons integration", error);
				}
			});
		}
	}

	private static final class Renderer extends DistantHorizonsCompat {

		private static final int MAX_LOD_CHUNKS = 64;
		private static final int DETAIL_PRELOAD_DISTANCE = 224;
		private static final int LOD_PRELOAD_DISTANCE = 128;
		private static final int DETAIL_ENTER_MARGIN = 16;
		private static final int DETAIL_EXIT_MARGIN = 32;
		private static final int RAIL_SECTION_LENGTH = 16;
		private static final double RAIL_HALF_WIDTH = 0.85;
		private static final Color TRACK_BED_COLOR = new Color(0x655D56);
		private static final Color RAIL_COLOR = new Color(0x9B9B94);
		private static final double[] MAX_RAIL_STEPS = {2, 4, 8};
		private static final double[] RAIL_CURVE_ERRORS = {0.025, 0.09, 0.24};
		private static final int[] CAR_YAW_STEPS = {2, 5, 10};
		private static final int[] CAR_PITCH_STEPS = {1, 3, 5};
		private static final String RAIL_RESOURCE = Init.MOD_ID + ":rail_lod";
		private static final String TRAIN_RESOURCE = Init.MOD_ID + ":train_lod";
		private static final int BOX_BYTES = 144;
		private static final int GROUP_BYTES = 128;

		private final Map<String, RailLod> rails = new HashMap<>();
		private final Map<CarId, CarLod> cars = new HashMap<>();
		private final Map<CarId, CarPose> carPoses = new HashMap<>();
		private final Set<CarId> renderedLodCars = new HashSet<>();
		private final Set<CarId> detailedCarsThisFrame = new HashSet<>();
		private final Set<CarId> previouslyManagedCars = new HashSet<>();
		private final Set<CarId> deferredDetailCars = new HashSet<>();
		private final Map<String, RailResource> railStyles = new HashMap<>();
		private final Set<RailResource> pendingRailModels = new HashSet<>();
		private final DistantHorizonsGlRenderer glRenderer = new DistantHorizonsGlRenderer();
		private boolean nativeRendering = true;
		private IDhApiCustomRenderRegister register;
		private double trainNearDistance;
		private int trainFarDistance;
		private Vector3d trainCameraPosition;
		private boolean glFailed;
		private boolean lodPassOccurred;
		private boolean lodPassAfterVehicles;
		private boolean vehicleFrameStarted;
		private final MultiBufferSource.BufferSource vehicleBuffers = MultiBufferSource.immediate(new BufferBuilder(256));
		private boolean vehiclesDeferred;
		private long vehicleMillisElapsed;

		private Renderer() {
			MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::renderVehiclesAfterWorld);
			MinecraftForge.EVENT_BUS.addListener((TickEvent.RenderTickEvent event) -> {
				if (event.phase == TickEvent.Phase.START) {
					vehiclesDeferred = false;
					renderedLodCars.clear();
					detailedCarsThisFrame.clear();
					lodPassAfterVehicles = lodPassOccurred && lodPassAfterVehicles;
					lodPassOccurred = false;
					vehicleFrameStarted = false;
				}
			});
			DhApi.events.bind(DhApiBeforeRenderSetupEvent.class, new DhApiBeforeRenderSetupEvent() {
				@Override
				public void beforeSetup(DhApiEventParam<DhApiRenderParam> event) {
					if (event.value.renderPass == EDhApiRenderPass.TRANSPARENT || !isRenderingEnabled()) return;
					final boolean useNative = DhApi.Delayed.renderProxy.isNativeRenderer() && DhApi.Delayed.renderProxy.getRenderingEngine() == EDhApiRenderingEngine.OPEN_GL;
					if (nativeRendering != useNative) {
						clearGroups();
						nativeRendering = useNative;
					}
					if (!nativeRendering && update(event.value) != null) recordRenderedCars();
				}
			});
			DhApi.events.bind(DhApiBeforeFogRenderEvent.class, new DhApiBeforeFogRenderEvent() {
				@Override
				public void beforeRender(DhApiCancelableEventParam<EventParam> event) {
					final DhApiRenderParam renderParam = event.value.getRenderParam();
					if (nativeRendering && renderParam.renderPass != EDhApiRenderPass.TRANSPARENT) renderOpenGl(renderParam);
				}
			});
		}

		@Override
		public int getLodDistance() {
			if (!Config.getClient().getEnableDistantHorizonsRendering() || DhApi.Delayed.configs == null || glFailed) {
				return 0;
			}
			final IDhApiGraphicsConfig graphics = DhApi.Delayed.configs.graphics();
			return graphics.renderingEnabled().getValue() && (nativeRendering || graphics.genericRendering().renderingEnabled().getValue()) ?
					Math.min(MAX_LOD_CHUNKS, graphics.chunkRenderDistance().getValue()) * 16 : 0;
		}

		@Override
		public boolean shouldDisableVehicleDistanceFog() {
			return isRenderingEnabled() && getLodDistance() > getVanillaDistance() && VehicleDistanceFog.isOrdinaryDistanceFog();
		}

		@Override
		public void reloadVehicleRendererShaders(OptimizedRenderer renderer) {
			// JCM cancels beginReload and initializes only the primary renderer.
			// Initialize this independent renderer directly, with balanced GL state.
			renderer.runWithProtectedState(() -> ((OptimizedRendererShaderAccessor) (Object) renderer).vastsea$getShaderManager().reloadShaders());
		}

		@Override
		public void renderWithoutVehicleDistanceFog(Runnable action) {
			VehicleDistanceFog.render(action);
		}

		@Override
		public boolean deferVehicleRendering(long millisElapsed) {
			if (!shouldDisableVehicleDistanceFog()) return false;
			vehiclesDeferred = true;
			vehicleMillisElapsed = millisElapsed;
			return true;
		}

		private void renderVehiclesAfterWorld(RenderLevelStageEvent event) {
			if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !vehiclesDeferred) return;
			vehiclesDeferred = false;
			final Minecraft minecraft = Minecraft.getInstance();
			final var camera = event.getCamera().getPosition();
			// Both DH fade passes finish before particles. This stage retains the world-view
			// pose stack, unlike Forge 1.20.1's AFTER_LEVEL projection pose stack.
			minecraft.gameRenderer.lightTexture().turnOnLightLayer();
			try {
				GraphicsHolder.createInstanceSafe(event.getPoseStack(), vehicleBuffers, graphicsHolder ->
						MainRenderer.renderDeferredVehicles(graphicsHolder, new Vector3d(camera), vehicleMillisElapsed));
				vehicleBuffers.endBatch();
			} finally {
				minecraft.gameRenderer.lightTexture().turnOffLightLayer();
			}
		}

		@Override
		public void beginVehicleFrame(Vector3d cameraPosition) {
			vehicleFrameStarted = true;
			previouslyManagedCars.clear();
			previouslyManagedCars.addAll(carPoses.keySet());
			previouslyManagedCars.addAll(deferredDetailCars);
			deferredDetailCars.clear();
			carPoses.clear();
			trainCameraPosition = cameraPosition;
			trainFarDistance = isRenderingEnabled() ? getLodDistance() : 0;
			trainNearDistance = getVanillaDistance();
			if (trainFarDistance > trainNearDistance) {
				// Resource loading can change OpenGL state. Keep it outside DH's terrain pass.
				pendingRailModels.removeIf(resource -> resource.getLodModel(true) != null);
			}
		}

		@Override
		public VehicleRenderMode updateTrainCar(long vehicleId, int carIndex, int totalCars, VehicleCar car, PositionAndRotation pose) {
			final CarId id = new CarId(vehicleId, carIndex);
			final boolean wasManaged = previouslyManagedCars.contains(id) || cars.containsKey(id);
			final double blocks = Math.hypot(pose.position.x - trainCameraPosition.getXMapped(), pose.position.z - trainCameraPosition.getZMapped());
			if (trainFarDistance <= trainNearDistance || car.getLength() <= 0 || car.getWidth() <= 0 || blocks > trainFarDistance ||
					(!wasManaged && blocks < trainNearDistance - LOD_PRELOAD_DISTANCE)) {
				return selectDetailed(id, wasManaged);
			}

			final ClientWorld world = MinecraftClient.getInstance().getWorldMapped();
			final boolean loadedChunk = world != null && world.getChunkManager().isChunkLoaded(
					Math.floorDiv((int) Math.floor(pose.position.x), 16), Math.floorDiv((int) Math.floor(pose.position.z), 16));
			final double detailedDistance = trainNearDistance + (wasManaged ? DETAIL_ENTER_MARGIN : DETAIL_EXIT_MARGIN);
			final boolean preferDetail = blocks <= trainNearDistance || loadedChunk && blocks <= detailedDistance;
			final boolean[] detailReady = {false};
			final boolean[] lodPending = {false};
			CustomResourceLoader.getVehicleById(TransportMode.TRAIN, car.getVehicleId(), resource -> {
				if (blocks <= trainNearDistance + DETAIL_PRELOAD_DISTANCE) {
					detailReady[0] = resource.left().prepareDetailedModel(carIndex, totalCars);
				}
				final LodModel model = resource.left().getLodModel(carIndex, totalCars);
				lodPending[0] = nativeRendering && model != null && model.isMeshPending();
				// Keep publishing LOD poses even inside the near radius until all detailed models are ready.
				if ((!preferDetail || !detailReady[0]) && !lodPending[0] && model != null && !model.getParts(0).isEmpty()) {
					carPoses.put(id, new CarPose(model, pose, Math.max(car.getLength(), car.getWidth())));
				}
			});

			if (lodPending[0] || preferDetail && detailReady[0]) {
				return selectDetailed(id, wasManaged || blocks >= trainNearDistance - DETAIL_EXIT_MARGIN);
			}
			// Some shader integrations defer the DH pass until after the ordinary vehicle pass.
			if (renderedLodCars.contains(id) || !lodPassOccurred && lodPassAfterVehicles && carPoses.containsKey(id)) {
				return VehicleRenderMode.LOD;
			}
			return selectDetailed(id, preferDetail || wasManaged);
		}

		private VehicleRenderMode selectDetailed(CarId id, boolean transition) {
			if (renderedLodCars.contains(id)) {
				// DH has already drawn this car in the current world frame. Its next pass can
				// relinquish the car because a ready detailed model is no longer requesting LOD.
				deferredDetailCars.add(id);
				return VehicleRenderMode.LOD;
			}
			detailedCarsThisFrame.add(id);
			return transition ? VehicleRenderMode.DETAILED_TRANSITION : VehicleRenderMode.DETAILED;
		}

		private void recordRenderedCars() {
			lodPassOccurred = true;
			lodPassAfterVehicles = vehicleFrameStarted;
			cars.forEach((id, car) -> {
				if (car.group.isActive()) renderedLodCars.add(id);
			});
		}

		@Override
		public void clear() {
			VehicleDistanceFog.clear();
			clearGroups();
			carPoses.clear();
			renderedLodCars.clear();
			detailedCarsThisFrame.clear();
			vehiclesDeferred = false;
			previouslyManagedCars.clear();
			deferredDetailCars.clear();
			lodPassOccurred = false;
			lodPassAfterVehicles = false;
			vehicleFrameStarted = false;
			railStyles.clear();
			pendingRailModels.clear();
			trainFarDistance = 0;
			glRenderer.clear();
		}

		@Override
		protected long getEstimatedRenderMemoryBytes() {
			long bytes = 80L * cars.size() + 80L * carPoses.size() + 40L * (railStyles.size() + pendingRailModels.size() +
					renderedLodCars.size() + detailedCarsThisFrame.size() + previouslyManagedCars.size() + deferredDetailCars.size());
			for (final CarLod car : cars.values()) {
				bytes += GROUP_BYTES + BOX_BYTES * (long) car.group.size();
			}
			for (final RailLod rail : rails.values()) {
				bytes += 96 + 112L * rail.sections.size();
				for (final List<RailProfile> profiles : rail.profiles.values()) {
					bytes += 40 + 72L * profiles.size();
				}
				for (final RailSection section : rail.sections) {
					for (final List<DistantHorizonsLodBox> boxes : section.geometry.values()) {
						bytes += 40 + BOX_BYTES * (long) boxes.size();
					}
					if (section.group != null) {
						// OpenGL groups share their box objects with the cached section geometry.
						bytes += GROUP_BYTES + (!nativeRendering ? BOX_BYTES : 8L) * section.group.size();
					}
				}
			}
			return bytes + glRenderer.meshMemoryBytes();
		}

		private void clearGroups() {
			if (register != null && !nativeRendering) {
				rails.values().forEach(this::removeRail);
				cars.values().forEach(car -> register.remove(car.group.getId()));
			}
			rails.clear();
			cars.clear();
			register = null;
		}

		private Vector3d update(DhApiRenderParam event) {
			final MinecraftClient minecraft = MinecraftClient.getInstance();
			final ClientWorld world = minecraft.getWorldMapped();
			if (world == null || event.clientLevelWrapper == null || event.clientLevelWrapper.getWrappedMcObject() != world.data) {
				return null;
			}

			final int nearDistance = getVanillaDistance();
			final int farDistance = getLodDistance();
			final IDhApiCustomRenderRegister currentRegister = event.clientLevelWrapper.getRenderRegister();
			if (register != currentRegister || farDistance <= nearDistance) {
				clearGroups();
			}
			if (currentRegister == null || farDistance <= nearDistance) {
				return null;
			}
			register = currentRegister;

			final Vector3d camera = minecraft.getGameRendererMapped().getCamera().getPos();
			final int skyLight = event.clientLevelWrapper.hasSkyLight() ? 15 : 0;
			final IDhApiGraphicsConfig graphics = DhApi.Delayed.configs.graphics();
			final LodDistance distance = new LodDistance(nearDistance, farDistance, graphics.maxHorizontalResolution().getValue(),
					graphics.horizontalQuality().getValue().distanceUnitInBlocks / 12.0);
			updateRails(world, camera, distance, skyLight);
			updateCars(world, camera, distance, skyLight);
			return camera;
		}

		private void renderOpenGl(DhApiRenderParam event) {
			if (!isRenderingEnabled() || glFailed || !DhApi.Delayed.renderProxy.isNativeRenderer() || DhApi.Delayed.renderProxy.getRenderingEngine() != EDhApiRenderingEngine.OPEN_GL) {
				return;
			}
			final Vector3d camera = update(event);
			if (camera == null) {
				return;
			}
			final List<IDhApiRenderableBoxGroup> visibleGroups = new ArrayList<>();
			for (final RailLod rail : rails.values()) {
				for (final RailSection section : rail.sections) {
					if (section.group != null && section.group.isActive()) {
						visibleGroups.add(section.group);
					}
				}
			}
			final List<DistantHorizonsMeshRenderer.Instance> meshInstances = new ArrayList<>();
			final List<IDhApiRenderableBoxGroup> meshFallbackGroups = new ArrayList<>();
			cars.forEach((id, car) -> {
				if (!car.group.isActive()) return;
				final CarPose pose = carPoses.get(id);
				final var batches = car.shape.model.getMesh();
				if (pose != null && !batches.isEmpty()) {
					meshInstances.add(new DistantHorizonsMeshRenderer.Instance(batches, car.shape.level, pose.pose, car.group.getBlockLight(), car.group.getSkyLight()));
					meshFallbackGroups.add(car.group);
				} else {
					visibleGroups.add(car.group);
				}
			});
			try {
				if (glRenderer.render(event, camera, visibleGroups, meshInstances, meshFallbackGroups)) {
					recordRenderedCars();
				}
			} catch (RuntimeException exception) {
				glFailed = true;
				clear();
				Init.LOGGER.warn("Disabled the MTR Distant Horizons OpenGL renderer", exception);
			}
		}

		private void updateRails(ClientWorld world, Vector3d camera, LodDistance distance, int skyLight) {
			final int nearDistance = distance.near;
			final int farDistance = distance.far;
			final Map<String, Rail> currentRails = MinecraftClientData.getInstance().railIdMap;
			rails.entrySet().removeIf(entry -> {
				if (currentRails.get(entry.getKey()) == entry.getValue().rail) {
					return false;
				}
				removeRail(entry.getValue());
				return true;
			});

			currentRails.forEach((id, rail) -> {
				if (rail.getTransportMode() != TransportMode.TRAIN || rail.getStyles().isEmpty()) {
					return;
				}

				final double cameraX = camera.getXMapped();
				final double cameraZ = camera.getZMapped();
				final double dx = Math.max(0, Math.max(rail.railMath.minX - cameraX, cameraX - rail.railMath.maxX));
				final double dz = Math.max(0, Math.max(rail.railMath.minZ - cameraZ, cameraZ - rail.railMath.maxZ));
				final double maxX = Math.max(Math.abs(cameraX - rail.railMath.minX), Math.abs(cameraX - rail.railMath.maxX));
				final double maxZ = Math.max(Math.abs(cameraZ - rail.railMath.minZ), Math.abs(cameraZ - rail.railMath.maxZ));
				final RailLod previous = rails.get(id);
				if (dx * dx + dz * dz > square(farDistance + RAIL_HALF_WIDTH) ||
						maxX * maxX + maxZ * maxZ < square(Math.max(0, nearDistance - RAIL_SECTION_LENGTH))) {
					if (previous != null) {
						for (final RailSection section : previous.sections) {
							if (section.group != null) {
								section.group.setActive(false);
							}
						}
					}
					return;
				}

				final RailLod lod = previous == null ? new RailLod(rail) : previous;
				rails.put(id, lod);
				for (final RailSection section : lod.sections) {
					// Keep the section that crosses the near boundary so the track has no gap.
					final double radius = (section.end - section.start) / 2 + RAIL_HALF_WIDTH;
					final boolean visible = inRange(section.center, camera, nearDistance - radius, farDistance + radius);
					if (visible) {
						final int level = distance.levelAt(section.center, camera);
						final List<DistantHorizonsLodBox> boxes = section.getBoxes(lod, level);
						if (boxes != null && section.level != level) {
							removeGroup(section.group);
							section.group = addGroup(RAIL_RESOURCE, section.center, boxes, skyLight);
							section.level = level;
						}
					}
					if (section.group != null) {
						section.group.setActive(visible);
						if (visible) {
							updateGroupLight(world, section.group, section.center, skyLight);
						}
					}
				}
			});
		}

		private void removeRail(RailLod lod) {
			for (final RailSection section : lod.sections) {
				removeGroup(section.group);
			}
		}

		private void removeGroup(IDhApiRenderableBoxGroup group) {
			if (group != null && !nativeRendering) {
				register.remove(group.getId());
			}
		}

		private void updateCars(ClientWorld world, Vector3d camera, LodDistance distance, int skyLight) {
			cars.entrySet().removeIf(entry -> {
				final CarPose carPose = carPoses.get(entry.getKey());
				if (carPose != null && inRange(carPose.pose.position, camera, 0, distance.far)) {
					return false;
				}
				removeGroup(entry.getValue().group);
				return true;
			});

			carPoses.forEach((id, carPose) -> {
				final PositionAndRotation pose = carPose.pose;
				if (!inRange(pose.position, camera, 0, distance.far)) {
					return;
				}
				final CarLod previous = cars.get(id);
				updateCar(id, carPose, distance.vehicleLevelAt(carPose, camera, previous == null ? -1 : previous.shape.level), skyLight);
				final IDhApiRenderableBoxGroup group = cars.get(id).group;
				group.setActive(!detailedCarsThisFrame.contains(id));
				updateGroupLight(world, group, pose.position, skyLight);
			});
		}

		private void updateCar(CarId id, CarPose carPose, int level, int skyLight) {
			final LodModel model = carPose.model;
			final PositionAndRotation pose = carPose.pose;
			final CarShape shape = new CarShape(model, level,
					roundAngle(pose.yaw, CAR_YAW_STEPS[level]), roundAngle(pose.pitch, CAR_PITCH_STEPS[level]));
			final CarLod previous = cars.get(id);
			if (previous == null || !shape.equals(previous.shape)) {
				removeGroup(previous == null ? null : previous.group);
				final List<DistantHorizonsLodBox> boxes = new ArrayList<>();
				for (final LodModel.Part lodPart : model.getParts(level)) {
					final Box box = lodPart.bounds();
					// Limit the width of the generic renderer's enclosing boxes on diagonal track.
					final double length = box.getMaxZMapped() - box.getMinZMapped();
					final int slices = !nativeRendering ? Math.max(1, (int) Math.ceil(length / (4 + level * 2))) : 1;
					for (int i = 0; i < slices; i++) {
						final Box part = slices == 1 ? box : new Box(box.getMinXMapped(), box.getMinYMapped(), box.getMinZMapped() + length * i / slices,
								box.getMaxXMapped(), box.getMaxYMapped(), box.getMinZMapped() + length * (i + 1) / slices);
						boxes.add(DistantHorizonsLodBox.fromModel(part, Math.toRadians(shape.yaw), Math.toRadians(shape.pitch), lodPart.colors(), lodPart.averageColor()));
					}
				}
				cars.put(id, new CarLod(shape, addGroup(TRAIN_RESOURCE, pose.position, boxes, skyLight)));
			} else {
				previous.group.setOriginBlockPos(toDhVector(pose.position));
			}
		}

		private static void updateGroupLight(ClientWorld world, IDhApiRenderableBoxGroup group, Vector position, int fallbackSkyLight) {
			final int x = (int) Math.floor(position.x);
			final int y = (int) Math.floor(position.y);
			final int z = (int) Math.floor(position.z);
			final int skyLight;
			final int blockLight;
			if (world.getChunkManager().isChunkLoaded(Math.floorDiv(x, 16), Math.floorDiv(z, 16))) {
				final BlockPos lightPosition = Init.newBlockPos(x, y + 1, z);
				skyLight = world.getLightLevel(LightType.getSkyMapped(), lightPosition);
				blockLight = world.getLightLevel(LightType.getBlockMapped(), lightPosition);
			} else {
				// Unloaded chunks have no live light data. The sky value still uses the real day/night lightmap.
				skyLight = fallbackSkyLight;
				blockLight = 0;
			}
			if (group.getSkyLight() != skyLight) {
				group.setSkyLight(skyLight);
			}
			if (group.getBlockLight() != blockLight) {
				group.setBlockLight(blockLight);
			}
		}

		private static int roundAngle(double radians, int step) {
			return (int) Math.round(Math.toDegrees(radians) / step) * step;
		}

		private IDhApiRenderableBoxGroup addGroup(String resource, Vector origin, List<DistantHorizonsLodBox> boxes, int skyLight) {
			final List<DhApiRenderableBox> renderBoxes = new ArrayList<>(boxes.size());
			for (final DistantHorizonsLodBox box : boxes) {
				renderBoxes.add(!nativeRendering ? box.enclosingBox() : box);
			}
			final IDhApiRenderableBoxGroup group = DhApi.Delayed.customRenderObjectFactory.createRelativePositionedGroup(resource, toDhVector(origin), renderBoxes);
			group.setSkyLight(skyLight);
			group.setActive(true);
			if (!nativeRendering) {
				register.add(group);
			}
			return group;
		}

		private static int getVanillaDistance() {
			return MinecraftClientHelper.getRenderDistance() * 16;
		}

		private static boolean inRange(Vector position, Vector3d camera, double near, double far) {
			final double distance = square(position.x - camera.getXMapped()) + square(position.z - camera.getZMapped());
			return distance >= square(Math.max(0, near)) && distance <= square(far);
		}

		private static double square(double value) {
			return value * value;
		}

		private static DhApiVec3d toDhVector(Vector value) {
			return new DhApiVec3d(value.x, value.y, value.z);
		}

		private record LodDistance(int near, int far, EDhApiMaxHorizontalResolution resolution, double quality) {

			int vehicleLevelAt(CarPose car, Vector3d camera, int previousLevel) {
				final var minecraft = net.minecraft.client.Minecraft.getInstance();
				final Vector position = car.pose.position;
				final double horizontalDistance = Math.hypot(position.x - camera.getXMapped(), position.z - camera.getZMapped());
				if (horizontalDistance < near + 32) return 0;
				final double distance = Math.hypot(horizontalDistance, position.y - camera.getYMapped());
				final double zoom = minecraft.player != null && minecraft.player.isScoping() ? 0.1 : 1;
				final double fov = Math.toRadians(minecraft.options.fov().get() * zoom);
				final double pixels = car.size * minecraft.getWindow().getHeight() / (2 * Math.tan(fov / 2) * Math.max(1, distance));
				// Hysteresis avoids changing mesh repeatedly around a screen-size threshold.
				final double highThreshold = previousLevel == 0 ? 38 : previousLevel > 0 ? 52 : 45;
				final double lowThreshold = previousLevel == 2 ? 21 : previousLevel >= 0 ? 15 : 18;
				return pixels >= highThreshold ? 0 : pixels >= lowThreshold ? 1 : 2;
			}

			int levelAt(Vector position, Vector3d camera) {
				final double blocks = Math.hypot(position.x - camera.getXMapped(), position.z - camera.getZMapped());
				final double fraction = Math.max(0, (blocks - near) / ((far - near) * quality));
				final int coarsest = EDhApiMaxHorizontalResolution.CHUNK.detailLevel;
				final int detail = resolution.detailLevel + (int) (fraction * (coarsest + 1 - resolution.detailLevel));
				return Math.min(coarsest, detail) / 2;
			}
		}

		private final class RailLod {

			private final Rail rail;
			private final List<RailSection> sections = new ArrayList<>();
			private final Map<Integer, List<RailProfile>> profiles = new HashMap<>();

			private RailLod(Rail rail) {
				this.rail = rail;
				final double length = rail.railMath.getLength();
				for (double start = 0; start < length; start += RAIL_SECTION_LENGTH) {
					final double end = Math.min(start + RAIL_SECTION_LENGTH, length);
					sections.add(new RailSection(start, end, rail.railMath.getPosition((start + end) / 2, false)));
				}
			}

			private List<RailProfile> getProfile(int level) {
				return profiles.computeIfAbsent(level, ignored -> {
					final List<RailProfile> parts = new ArrayList<>();
					boolean useDefault = false;
					for (final String style : rail.getStyles()) {
						final String id = RailResource.getIdWithoutDirection(style);
						if (id.equals(CustomResourceLoader.DEFAULT_RAIL_ID)) {
							useDefault = true;
							continue;
						}
						final RailResource resource = railStyles.computeIfAbsent(id, key -> {
							final RailResource[] result = {null};
							CustomResourceLoader.getRailById(key, found -> result[0] = found);
							return result[0];
						});
						if (resource == null) {
							useDefault = true;
							continue;
						}
						final LodModel model = resource.getLodModel(false);
						if (model == null) {
							pendingRailModels.add(resource);
							return null;
						}
						final Color color = new Color(resource.getColor());
						for (final LodModel.Part lodPart : model.getParts(level)) {
							final Box box = lodPart.bounds();
							parts.add(new RailProfile((box.getMinXMapped() + box.getMaxXMapped()) / 2 * (style.endsWith("_2") ? 1 : -1),
									(box.getMinYMapped() + box.getMaxYMapped()) / 2 + resource.getModelYOffset(),
									Math.max(0.015, (box.getMaxXMapped() - box.getMinXMapped()) / 2),
									Math.max(0.015, (box.getMaxYMapped() - box.getMinYMapped()) / 2), color, EDhApiBlockMaterial.METAL));
						}
					}
					if (useDefault || parts.isEmpty()) {
						parts.add(new RailProfile(0, 0.08, RAIL_HALF_WIDTH, 0.08, TRACK_BED_COLOR, EDhApiBlockMaterial.STONE));
						if (level < LodModel.LEVEL_COUNT - 1) {
							parts.add(new RailProfile(-0.55, 0.21, 0.075, 0.05, RAIL_COLOR, EDhApiBlockMaterial.METAL));
							parts.add(new RailProfile(0.55, 0.21, 0.075, 0.05, RAIL_COLOR, EDhApiBlockMaterial.METAL));
						}
					}
					return parts;
				});
			}
		}

		private static final class RailSection {

			private final double start;
			private final double end;
			private final Vector center;
			private final Map<Integer, List<DistantHorizonsLodBox>> geometry = new HashMap<>();
			private IDhApiRenderableBoxGroup group;
			private int level = -1;

			private RailSection(double start, double end, Vector center) {
				this.start = start;
				this.end = end;
				this.center = center;
			}

			private List<DistantHorizonsLodBox> getBoxes(RailLod lod, int level) {
				return geometry.computeIfAbsent(level, ignored -> {
					final List<RailProfile> profile = lod.getProfile(level);
					if (profile == null) {
						return null;
					}
					final List<DistantHorizonsLodBox> boxes = new ArrayList<>();
					subdivide(lod.rail, level, start, end, lod.rail.railMath.getPosition(start, false), lod.rail.railMath.getPosition(end, false), profile, boxes);
					return boxes;
				});
			}

			private void subdivide(Rail rail, int level, double start, double end, Vector a, Vector b,
								   List<RailProfile> profile, List<DistantHorizonsLodBox> boxes) {
				final double mid = (start + end) / 2;
				final Vector pathMid = rail.railMath.getPosition(mid, false);
				final Vector chordMid = Vector.getAverage(a, b);
				// Check both halves of the chord too, since an S-curve can cross its chord at the midpoint.
				if (end - start > 0.25 && (end - start > MAX_RAIL_STEPS[level] ||
						pathMid.distanceTo(chordMid) > RAIL_CURVE_ERRORS[level] ||
						rail.railMath.getPosition((start + mid) / 2, false).distanceTo(Vector.getAverage(a, chordMid)) > RAIL_CURVE_ERRORS[level] ||
						rail.railMath.getPosition((mid + end) / 2, false).distanceTo(Vector.getAverage(chordMid, b)) > RAIL_CURVE_ERRORS[level])) {
					subdivide(rail, level, start, mid, a, pathMid, profile, boxes);
					subdivide(rail, level, mid, end, pathMid, b, profile, boxes);
					return;
				}

				final double dx = b.x - a.x;
				final double dy = b.y - a.y;
				final double dz = b.z - a.z;
				final double horizontal = Math.hypot(dx, dz);
				final double length = Math.hypot(horizontal, dy);
				if (length <= 0) {
					return;
				}
				final double yaw = Math.atan2(dx, dz);
				final double pitch = Math.atan2(dy, horizontal);
				final Vector origin = chordMid.add(-center.x, -center.y, -center.z);
				for (final RailProfile part : profile) {
					final Vector offset = new Vector(part.x, part.y, 0).rotateX(pitch).rotateY(yaw);
					boxes.add(new DistantHorizonsLodBox(origin.add(offset), part.halfWidth, part.halfHeight, length / 2 + 0.06,
							yaw, pitch, part.color, part.material));
				}
			}
		}

		private record RailProfile(double x, double y, double halfWidth, double halfHeight, Color color, EDhApiBlockMaterial material) {
		}

		private record CarId(long vehicleId, int index) {
		}

		private record CarPose(LodModel model, PositionAndRotation pose, double size) {
		}

		private record CarLod(CarShape shape, IDhApiRenderableBoxGroup group) {
		}

		private record CarShape(LodModel model, int level, int yaw, int pitch) {
		}

	}

	private DistantHorizonsClient() {
	}
}
