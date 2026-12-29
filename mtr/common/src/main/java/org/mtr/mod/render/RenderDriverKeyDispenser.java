package org.mtr.mod.render;

import net.minecraft.core.Direction;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import org.mtr.core.data.Depot;
import org.mtr.libraries.it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.Init;
import org.mtr.mod.InitClient;
import org.mtr.mod.Items;
import org.mtr.mod.block.BlockDriverKeyDispenser;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.item.ItemDriverKey;

public class RenderDriverKeyDispenser implements BlockEntityRenderer<BlockDriverKeyDispenser.BlockEntity> {

	private static final double ROTATION_OFFSET = Math.sqrt(2) / 2;
	private static final double ROTATION_SCALE = 14 / ROTATION_OFFSET / 16 / 2;
	private static final int ROTATION_DURATION = 5000;

	public RenderDriverKeyDispenser(BlockEntityRendererProvider.Context dispatcher) {
	}

	@Override
	public void render(BlockDriverKeyDispenser.BlockEntity blockEntity, float tickDelta, PoseStack matrices, MultiBufferSource buffers, int light, int overlay) {
		GraphicsContext.createInstanceSafe(matrices, buffers, graphicsHolder -> render(blockEntity, tickDelta, graphicsHolder, light, overlay));
	}

	public void render(BlockDriverKeyDispenser.BlockEntity blockEntity, float tickDelta, GraphicsContext graphicsHolder, int light, int overlay) {
		final Depot depot = InitClient.findDepot(blockEntity.getBlockPos());
		final StoredMatrixTransformations storedMatrixTransformations = new StoredMatrixTransformations(0.5 + blockEntity.getBlockPos().getX(), blockEntity.getBlockPos().getY(), 0.5 + blockEntity.getBlockPos().getZ());

		if (depot == null) {
			MainRenderer.scheduleRender(new ResourceLocation(Init.MOD_ID, "textures/block/white.png"), false, QueuedRenderLayer.INTERIOR, (graphicsHolderNew, offset) -> {
				storedMatrixTransformations.transform(graphicsHolderNew, offset);
				graphicsHolderNew.translate(0, 0.5, 0);
				InitClient.transformToFacePlayer(graphicsHolderNew, blockEntity.getBlockPos().getX() + 0.5, blockEntity.getBlockPos().getY() + 0.5, blockEntity.getBlockPos().getZ() + 0.5);
				graphicsHolderNew.rotateZDegrees(45);
				graphicsHolderNew.scale((float) ROTATION_SCALE, (float) ROTATION_SCALE, 1);
				IDrawing.drawTexture(graphicsHolderNew, -0.0625F, -0.5F, 0.125F, 1, 0, 0, 1, 1, Direction.UP, 0xFFFF0000, GraphicsContext.getDefaultLight());
				IDrawing.drawTexture(graphicsHolderNew, -0.5F, -0.0625F, 1, 0.125F, 0, 0, 1, 1, Direction.UP, 0xFFFF0000, GraphicsContext.getDefaultLight());
				graphicsHolderNew.pop();
			});
		} else {
			final IntArrayList colors = new IntArrayList();
			if (blockEntity.getDispenseBasicDriverKey()) {
				colors.add(((ItemDriverKey) Items.BASIC_DRIVER_KEY.get()).color);
			}
			if (blockEntity.getDispenseAdvancedDriverKey()) {
				colors.add(((ItemDriverKey) Items.ADVANCED_DRIVER_KEY.get()).color);
			}
			if (blockEntity.getDispenseGuardKey()) {
				colors.add(((ItemDriverKey) Items.GUARD_KEY.get()).color);
			}

			if (!colors.isEmpty()) {
				MainRenderer.scheduleRender(new ResourceLocation(Init.MOD_ID, "textures/item/driver_key.png"), false, QueuedRenderLayer.INTERIOR, (graphicsHolderNew, offset) -> {
					storedMatrixTransformations.transform(graphicsHolderNew, offset);
					graphicsHolderNew.translate(0, 0.5, 0);
					InitClient.transformToFacePlayer(graphicsHolderNew, blockEntity.getBlockPos().getX() + 0.5, blockEntity.getBlockPos().getY() + 0.5, blockEntity.getBlockPos().getZ() + 0.5);
					graphicsHolderNew.rotateZDegrees(180);
					final Vec3 offsetVector;

					if (colors.size() > 1) {
						graphicsHolderNew.scale((float) ROTATION_SCALE / 2, (float) ROTATION_SCALE / 2, 1);
						offsetVector = new Vec3(ROTATION_OFFSET, 0, 0);
					} else {
						graphicsHolderNew.scale((float) ROTATION_SCALE, (float) ROTATION_SCALE, 1);
						offsetVector = Vec3.ZERO;
					}

					for (int i = 0; i < colors.size(); i++) {
						final Vec3 newOffsetVector = offsetVector.zRot((float) (2 * Math.PI * ((float) i / colors.size() + (float) (System.currentTimeMillis() % ROTATION_DURATION) / ROTATION_DURATION)));
						IDrawing.drawTexture(graphicsHolderNew, (float) newOffsetVector.x - 0.5F, (float) newOffsetVector.y - 0.5F, 1, 1, 0, 0, 1, 1, Direction.DOWN, IGui.ARGB_BLACK | colors.getInt(i), GraphicsContext.getDefaultLight());
					}

					graphicsHolderNew.pop();
				});
			}
		}
	}
}
