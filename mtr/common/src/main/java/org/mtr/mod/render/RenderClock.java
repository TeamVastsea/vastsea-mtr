package org.mtr.mod.render;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockClock;
import org.mtr.mod.block.IBlock;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;

public class RenderClock implements BlockEntityRenderer<BlockClock.BlockEntity>, IGui, IBlock {

	public RenderClock(BlockEntityRendererProvider.Context dispatcher) {
	}

	@Override
	public void render(BlockClock.BlockEntity entity, float v, PoseStack matrices, MultiBufferSource buffers, int i, int i1) {
		GraphicsContext.createInstanceSafe(matrices, buffers, graphicsHolder -> render(entity, v, graphicsHolder, i, i1));
	}

	public void render(BlockClock.BlockEntity entity, float v, GraphicsContext graphicsHolder, int i, int i1) {
		final Level world = (entity.getLevel() == null ? null : entity.getLevel());
		if (world == null) {
			return;
		}

		final BlockPos pos = entity.getBlockPos();
		final BlockState state = world.getBlockState(pos);
		final boolean rotated = IBlock.getStatePropertySafe(state, BlockClock.FACING);

		final StoredMatrixTransformations storedMatrixTransformations = new StoredMatrixTransformations(pos.getX() + 0.5, pos.getY() + 0.3125, pos.getZ() + 0.5);
		if (rotated) {
			storedMatrixTransformations.add(graphicsHolderNew -> graphicsHolderNew.rotateYDegrees(90));
		}

		MainRenderer.scheduleRender(new ResourceLocation(Init.MOD_ID, "textures/block/white.png"), false, QueuedRenderLayer.LIGHT, (graphicsHolderNew, offset) -> {
			storedMatrixTransformations.transform(graphicsHolderNew, offset);
			final long time = world.getDayTime() + 6000;

			drawHand(graphicsHolderNew, time * 360F / 12000, true);
			drawHand(graphicsHolderNew, time * 360F / 1000, false);

			graphicsHolderNew.rotateYDegrees(180);
			drawHand(graphicsHolderNew, time * 360F / 12000, true);
			drawHand(graphicsHolderNew, time * 360F / 1000, false);

			graphicsHolderNew.pop();
		});
	}

	private static void drawHand(GraphicsContext graphicsHolder, float rotation, boolean isHourHand) {
		graphicsHolder.push();
		graphicsHolder.rotateZDegrees(-rotation);
		graphicsHolder.createVertexConsumer(MoreRenderLayers.getLight(new ResourceLocation(Init.MOD_ID, "textures/block/white.png"), false));
		IDrawing.drawTexture(graphicsHolder, -0.01F, isHourHand ? 0.15F : 0.24F, isHourHand ? 0.1F : 0.105F, 0.01F, -0.03F, isHourHand ? 0.1F : 0.105F, Direction.UP, ARGB_LIGHT_GRAY, MAX_LIGHT_INTERIOR);
		graphicsHolder.pop();
	}
}
