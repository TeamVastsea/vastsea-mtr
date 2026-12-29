package org.mtr.mod.render;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.mtr.core.data.InterchangeColorsForStationName;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectArrayMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.render.engine.OptimizedRenderer;
import org.mtr.mod.render.engine.tool.GlStateTracker;
import org.mtr.mod.InitClient;
import org.mtr.mod.KeyBindings;
import org.mtr.mod.client.CustomResourceLoader;
import org.mtr.mod.client.DynamicTextureCache;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.client.VehicleRidingMovement;
import org.mtr.mod.config.Config;
import org.mtr.mod.data.ArrivalsCacheClient;
import org.mtr.mod.data.IGui;
import org.mtr.mod.entity.EntityRendering;
import org.mtr.mod.generated.lang.TranslationProvider;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.awt.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class MainRenderer extends EntityRenderer<EntityRendering> implements IGui {

	private static long timerMillis;
	private static long lastRenderedMillis;

	public static final WorkerThread WORKER_THREAD = new WorkerThread();

	private static final int FLASHING_INTERVAL = 1000;
	private static final int TOTAL_RENDER_STAGES = 2;
	private static final ObjectArrayList<ObjectArrayList<Object2ObjectArrayMap<ResourceLocation, ObjectArrayList<BiConsumer<GraphicsContext, Vec3>>>>> RENDERS = new ObjectArrayList<>(TOTAL_RENDER_STAGES);
	private static final ObjectArrayList<ObjectArrayList<Object2ObjectArrayMap<ResourceLocation, ObjectArrayList<BiConsumer<GraphicsContext, Vec3>>>>> CURRENT_RENDERS = new ObjectArrayList<>(TOTAL_RENDER_STAGES);

	static {
		for (int i = 0; i < TOTAL_RENDER_STAGES; i++) {
			final int renderStageCount = QueuedRenderLayer.values().length;
			final ObjectArrayList<Object2ObjectArrayMap<ResourceLocation, ObjectArrayList<BiConsumer<GraphicsContext, Vec3>>>> rendersList = new ObjectArrayList<>(renderStageCount);
			final ObjectArrayList<Object2ObjectArrayMap<ResourceLocation, ObjectArrayList<BiConsumer<GraphicsContext, Vec3>>>> currentRendersList = new ObjectArrayList<>(renderStageCount);

			for (int j = 0; j < renderStageCount; j++) {
				rendersList.add(j, new Object2ObjectArrayMap<>());
				currentRendersList.add(j, new Object2ObjectArrayMap<>());
			}

			RENDERS.add(i, rendersList);
			CURRENT_RENDERS.add(i, currentRendersList);
		}
	}

	public MainRenderer(EntityRendererProvider.Context argument) {
		super(argument);
	}

	@Override
	public void render(EntityRendering entityRendering, float yaw, float tickDelta, PoseStack matrices, MultiBufferSource buffers, int light) {
		GraphicsContext.createInstanceSafe(matrices, buffers, graphicsHolder -> render(graphicsHolder, entityRendering.getEyePosition(tickDelta)));
	}

	@Override
	public boolean shouldRender(EntityRendering entity, Frustum frustum, double x, double y, double z) {
		return true;
	}

	@Nonnull
	@Override
	public ResourceLocation getTextureLocation(EntityRendering entityRendering) {
		return new ResourceLocation("mtr", "textures/block/white.png");
	}

	public static void render(GraphicsContext graphicsHolder, Vec3 offset) {
		final Minecraft minecraftClient = Minecraft.getInstance();
		final ClientLevel clientWorld = minecraftClient.level;
		final LocalPlayer clientPlayerEntity = minecraftClient.player;

		if (clientWorld == null || clientPlayerEntity == null) {
			return;
		}

		final long millisElapsed;
		final boolean renderingShadows = OptimizedRenderer.renderingShadows();
		if (renderingShadows) {
			if (Config.getClient().getDisableShadowsForShaders()) {
				return;
			}
			millisElapsed = 0;
		} else {
			millisElapsed = getMillisElapsed();
			timerMillis += millisElapsed;

			MinecraftClientData.getInstance().blockedRailIds.clear();
			MinecraftClientData.getInstance().vehicles.forEach(vehicle -> vehicle.simulate(millisElapsed));
			MinecraftClientData.getInstance().lifts.forEach(lift -> {
				lift.tick(millisElapsed);
				if (VehicleRidingMovement.isRiding(lift.getId()) && VehicleRidingMovement.showShiftProgressBar()) {
					clientPlayerEntity.displayClientMessage(TranslationProvider.GUI_MTR_PRESS_TO_SELECT_FLOOR.getText(KeyBindings.LIFT_MENU.getTranslatedKeyMessage().getString()), true);
				}
			});
			lastRenderedMillis = InitClient.getGameMillis();
			WORKER_THREAD.start();
			DynamicTextureCache.instance.tick();
			// Tick the riding cool down (dismount player if they are no longer riding a vehicle) and store the player offset cache
			VehicleRidingMovement.tick();
			ArrivalsCacheClient.INSTANCE.tick();
		}

		final boolean gpuObjSupported = GpuObjCompat.isSupported();
		GpuObjDebugStats.beginFrame(gpuObjSupported && (Config.getClient().getEnableGpuObjInstancing() || Config.getClient().getEnableGpuObjVehicleInstancing()));
		if (gpuObjSupported) {
			GpuObjRenderer.INSTANCE.beginFrame(offset, graphicsHolder, renderingShadows);
		}

		final Vec3 cameraShakeOffset = clientPlayerEntity.position().subtract(offset);
		final DistantHorizonsCompat distantHorizons = DistantHorizonsCompat.instance;
		final boolean vehiclesDeferred = !renderingShadows && distantHorizons != null && distantHorizons.deferVehicleRendering(millisElapsed);
		if (!vehiclesDeferred) {
			RenderVehicles.render(millisElapsed, cameraShakeOffset);
		}
		RenderLifts.render(millisElapsed, cameraShakeOffset);
		RenderRails.render();
		GpuObjDebugStats.scheduleDiagnosticRender();
		flushRenders(graphicsHolder, offset, gpuObjSupported);
		if (!vehiclesDeferred) {
			GpuObjDebugStats.finishFrame();
		}
	}

	public static void renderDeferredVehicles(GraphicsContext graphicsHolder, Vec3 cameraPosition, long millisElapsed) {
		final LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) return;
		final boolean gpuObjSupported = GpuObjCompat.isSupported();
		if (gpuObjSupported) GpuObjRenderer.INSTANCE.beginFrame(cameraPosition, graphicsHolder, false);
		RenderVehicles.render(millisElapsed, player.position().subtract(cameraPosition));
		flushRenders(graphicsHolder, cameraPosition, gpuObjSupported);
		GpuObjDebugStats.finishFrame();
	}

	private static void flushRenders(GraphicsContext graphicsHolder, Vec3 offset, boolean gpuObjSupported) {
		for (int i = 0; i < TOTAL_RENDER_STAGES; i++) {
			for (int j = 0; j < QueuedRenderLayer.values().length; j++) {
				CURRENT_RENDERS.get(i).get(j).clear();
				CURRENT_RENDERS.get(i).get(j).putAll(RENDERS.get(i).get(j));
				RENDERS.get(i).get(j).clear();
			}
		}

		for (int i = 0; i < TOTAL_RENDER_STAGES; i++) {
			for (int j = 0; j < QueuedRenderLayer.values().length; j++) {
				final QueuedRenderLayer queuedRenderLayer = QueuedRenderLayer.values()[j];
				CURRENT_RENDERS.get(i).get(j).forEach((key, value) -> {
					value.forEach(renderer -> renderer.accept(graphicsHolder, offset));
				});
			}
		}

		if (gpuObjSupported) {
			GlStateTracker.capture();
			try {
				GpuObjRenderer.INSTANCE.renderOpaque(offset);
			} finally {
				GlStateTracker.restore();
			}
			GpuObjRenderer.INSTANCE.drawFallbacks();
		}
		CustomResourceLoader.OPTIMIZED_RENDERER_WRAPPER.render(!Config.getClient().getHideTranslucentParts());
		if (gpuObjSupported) {
			GpuObjRenderer.INSTANCE.clear();
		}
	}

	@Nullable
	private static RenderType getRenderLayer(ResourceLocation identifier, QueuedRenderLayer queuedRenderLayer) {
		switch (queuedRenderLayer) {
			case LIGHT:
				return MoreRenderLayers.getLight(identifier, false);
			case LIGHT_TRANSLUCENT:
				return MoreRenderLayers.getLight(identifier, true);
			case LIGHT_2:
				return MoreRenderLayers.getLight2(identifier);
			case INTERIOR:
				return MoreRenderLayers.getInterior(identifier);
			case INTERIOR_TRANSLUCENT:
				return MoreRenderLayers.getInteriorTranslucent(identifier);
			case EXTERIOR:
				return MoreRenderLayers.getExterior(identifier);
			case EXTERIOR_TRANSLUCENT:
				return MoreRenderLayers.getExteriorTranslucent(identifier);
			case LINES:
				return RenderType.lines();
			default:
				return null;
		}
	}

	public static void scheduleRender(@Nullable ResourceLocation identifier, boolean priority, QueuedRenderLayer queuedRenderLayer, BiConsumer<GraphicsContext, Vec3> callback) {
		if (identifier != null) {
			final boolean disableDistanceFog = VehicleRenderContext.isDistanceFogDisabled();
			RENDERS.get(priority ? 1 : 0).get(queuedRenderLayer.ordinal()).computeIfAbsent(identifier, key -> new ObjectArrayList<>()).add(
					(graphicsHolder, offset) -> VehicleRenderContext.run(disableDistanceFog, () -> {
						final RenderType renderLayer = getRenderLayer(identifier, queuedRenderLayer);
						if (renderLayer != null) {
							graphicsHolder.createVertexConsumer(renderLayer);
						}
						callback.accept(graphicsHolder, offset);
					}));
		}
	}

	public static void scheduleRender(QueuedRenderLayer queuedRenderLayer, BiConsumer<GraphicsContext, Vec3> callback) {
		scheduleRender(new ResourceLocation(""), false, queuedRenderLayer, callback);
	}

	public static void cancelRender(ResourceLocation identifier) {
		RENDERS.forEach(renderForPriority -> renderForPriority.forEach(renderForPriorityAndQueuedRenderLayer -> renderForPriorityAndQueuedRenderLayer.remove(identifier)));
		CURRENT_RENDERS.forEach(renderForPriority -> renderForPriority.forEach(renderForPriorityAndQueuedRenderLayer -> renderForPriorityAndQueuedRenderLayer.remove(identifier)));
	}

	/**
	 * Get a continuously ticking timer for rendering, suitable for animations.
	 *
	 * @return a value in milliseconds representing the time elapsed, incremented when {@link MainRenderer#render(GraphicsContext, Vec3)} gets invoked
	 */
	public static long getTimerMillis() {
		return timerMillis;
	}

	public static String getInterchangeRouteNames(Consumer<BiConsumer<String, InterchangeColorsForStationName>> getInterchanges) {
		final ObjectArrayList<String> interchangeRouteNames = new ObjectArrayList<>();
		getInterchanges.accept((connectingStationName, interchangeColorsForStationName) -> interchangeColorsForStationName.forEach((color, interchangeRouteNamesForColor) -> interchangeRouteNamesForColor.forEach(interchangeRouteNames::add)));
		return IGui.mergeStationsWithCommas(interchangeRouteNames);
	}

	public static int getFlashingLight() {
		final int light = (int) Math.round(((Math.sin(Math.PI * 2 * (getTimerMillis() % FLASHING_INTERVAL) / FLASHING_INTERVAL) + 1) / 2) * 0xF);
		return LightTexture.pack(light, light);
	}

	public static int getFlashingColor(int color, int multiplier) {
		final double flashingProgress = ((Math.sin(Math.PI * 2 * (getTimerMillis() % FLASHING_INTERVAL) / FLASHING_INTERVAL) + 1) / 2);
		final Color oldColor = new Color(color);
		return new Color(
				(int) (oldColor.getRed() * Math.min(1, flashingProgress * multiplier)),
				(int) (oldColor.getGreen() * Math.min(1, flashingProgress * multiplier)),
				(int) (oldColor.getBlue() * Math.min(1, flashingProgress * multiplier))
		).getRGB();
	}

	private static long getMillisElapsed() {
		final long millisElapsed = InitClient.getGameMillis() - lastRenderedMillis;
		final long gameMillisElapsed = (long) (Minecraft.getInstance().getDeltaFrameTime() * 50);
		return Math.abs(gameMillisElapsed - millisElapsed) < 50 ? gameMillisElapsed : millisElapsed;
	}
}
