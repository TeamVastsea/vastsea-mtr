package org.mtr.mod.render;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.Blocks;
import org.mtr.mod.Init;
import org.mtr.mod.InitClient;
import org.mtr.mod.block.BlockEyeCandy;
import org.mtr.mod.block.IBlock;
import org.mtr.mod.client.CustomResourceLoader;
import org.mtr.mod.client.IDrawing;

public class RenderEyeCandy implements BlockEntityRenderer<BlockEyeCandy.BlockEntity> {

	public RenderEyeCandy(BlockEntityRendererProvider.Context dispatcher) {
	}

	@Override
	public void render(BlockEyeCandy.BlockEntity blockEntity, float tickDelta, PoseStack matrices, MultiBufferSource buffers, int light, int overlay) {
		GraphicsContext.createInstanceSafe(matrices, buffers, graphicsHolder -> render(blockEntity, tickDelta, graphicsHolder, light, overlay));
	}

	public void render(BlockEyeCandy.BlockEntity blockEntity, float tickDelta, GraphicsContext graphicsHolder, int light, int overlay) {
		final Level world = (blockEntity.getLevel() == null ? null : blockEntity.getLevel());
		if (world == null) {
			return;
		}

		final Minecraft minecraftClient = Minecraft.getInstance();
		final LocalPlayer clientPlayerEntity = minecraftClient.player;
		if (clientPlayerEntity == null) {
			return;
		}

		final StoredMatrixTransformations storedMatrixTransformations = new StoredMatrixTransformations(0.5 + blockEntity.getBlockPos().getX(), blockEntity.getBlockPos().getY(), 0.5 + blockEntity.getBlockPos().getZ());
		final int newLight = blockEntity.getFullBrightness() ? GraphicsContext.getDefaultLight() : light;

		if ((RenderRails.isHoldingRailRelated(clientPlayerEntity) || clientPlayerEntity.isHolding(Blocks.EYE_CANDY.get().asItem())) && minecraftClient.screen == null) {
			MainRenderer.scheduleRender(new ResourceLocation(Init.MOD_ID_NTE, "textures/item/eye_candy.png"), false, QueuedRenderLayer.INTERIOR, (graphicsHolderNew, offset) -> {
				storedMatrixTransformations.transform(graphicsHolderNew, offset);
				graphicsHolderNew.translate(0, 0.5, 0);
				InitClient.transformToFacePlayer(graphicsHolderNew, blockEntity.getBlockPos().getX() + 0.5, blockEntity.getBlockPos().getY() + 0.5, blockEntity.getBlockPos().getZ() + 0.5);
				graphicsHolderNew.rotateZDegrees(180);
				IDrawing.drawTexture(graphicsHolderNew, -0.5F, -0.5F, 1, 1, Direction.UP, GraphicsContext.getDefaultLight());
				graphicsHolderNew.pop();
			});
		}

		final BlockPos blockPos = blockEntity.getBlockPos();
		final Direction facing = (IBlock.getStatePropertySafe(world, blockPos, BlockEyeCandy.FACING));
		final String modelId = blockEntity.getModelId();
		if (modelId != null) {
			CustomResourceLoader.getObjectById(modelId, objectResource -> {
				final StoredMatrixTransformations storedMatrixTransformationsNew = storedMatrixTransformations.copy();
				storedMatrixTransformationsNew.add(graphicsHolderNew -> {
					graphicsHolderNew.translate(blockEntity.getTranslateX(), blockEntity.getTranslateY(), blockEntity.getTranslateZ());
					graphicsHolderNew.rotateYDegrees(180 - facing.toYRot());
					graphicsHolderNew.rotateXRadians(blockEntity.getRotateX() + (float) Math.PI);
					graphicsHolderNew.rotateYRadians(blockEntity.getRotateY());
					graphicsHolderNew.rotateZRadians(blockEntity.getRotateZ());
				});
				objectResource.render(storedMatrixTransformationsNew, newLight);
			});
		}
	}

	@Override
	public boolean shouldRenderOffScreen(BlockEyeCandy.BlockEntity blockEntity) {
		return true;
	}

	@Override
	public boolean shouldRender(BlockEyeCandy.BlockEntity blockEntity, net.minecraft.world.phys.Vec3 position) {
		return true;
	}
}
