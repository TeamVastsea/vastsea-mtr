package org.mtr.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import org.mtr.mod.render.VehicleRenderContext;

import java.util.IdentityHashMap;
import java.util.Map;

/** Applies to MTR train draws, including geometry flushed later by Minecraft. */
public final class VehicleDistanceFog {

	private static final Map<RenderType, RenderType> LAYERS = new IdentityHashMap<>();

	static boolean isOrdinaryDistanceFog() {
		final Minecraft minecraft = Minecraft.getInstance();
		return minecraft.gameRenderer.getMainCamera().getFluidInCamera() == FogType.NONE && minecraft.player != null &&
				!minecraft.player.hasEffect(MobEffects.BLINDNESS) && !minecraft.player.hasEffect(MobEffects.DARKNESS);
	}

	static void render(Runnable action) {
		final float start = RenderSystem.getShaderFogStart();
		final float end = RenderSystem.getShaderFogEnd();
		try {
			RenderSystem.setShaderFogStart(1_000_000);
			RenderSystem.setShaderFogEnd(2_000_000);
			action.run();
		} finally {
			RenderSystem.setShaderFogStart(start);
			RenderSystem.setShaderFogEnd(end);
		}
	}

	public static RenderType wrap(RenderType original) {
		if (!VehicleRenderContext.isDistanceFogDisabled() || original instanceof TrainRenderType) {
			return original;
		}
		return LAYERS.computeIfAbsent(original, TrainRenderType::new);
	}

	static void clear() {
		LAYERS.clear();
	}

	private static final class TrainRenderType extends RenderType {

		private final RenderType original;

		private TrainRenderType(RenderType original) {
			super("mtr_train_" + original, original.format(), original.mode(), original.bufferSize(), original.affectsCrumbling(), false,
					original::setupRenderState, original::clearRenderState);
			this.original = original;
		}

		@Override
		public void end(BufferBuilder builder, VertexSorting sorting) {
			// Delegate sorting and upload to the original layer inside the train's fog scope.
			VehicleRenderContext.render(true, () -> original.end(builder, sorting));
		}
	}

	private VehicleDistanceFog() {
	}
}
