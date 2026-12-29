package org.mtr.mod.render;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.Level;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.mtr.mod.render.engine.MtrModel;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.render.engine.MtrModelPart;
import org.mtr.mod.Init;
import org.mtr.mod.block.*;
import org.mtr.mod.data.IGui;

public class RenderPSDAPGDoor<T extends BlockPSDAPGDoorBase.BlockEntityBase> implements BlockEntityRenderer<T>, IGui, IBlock {

	private final int type;
	private static final ModelSingleCube MODEL_PSD = new ModelSingleCube(36, 18, 0, 0, 0, 16, 16, 2);
	private static final ModelSingleCube MODEL_PSD_END_LEFT_1 = new ModelSingleCube(20, 18, 0, 0, 0, 8, 16, 2);
	private static final ModelSingleCube MODEL_PSD_END_RIGHT_1 = new ModelSingleCube(20, 18, 8, 0, 0, 8, 16, 2);
	private static final ModelSingleCube MODEL_PSD_END_LEFT_2 = new ModelSingleCube(20, 18, 8, 0, 2, 8, 16, 2);
	private static final ModelSingleCube MODEL_PSD_END_RIGHT_2 = new ModelSingleCube(20, 18, 0, 0, 2, 8, 16, 2);
	private static final ModelSingleCube MODEL_PSD_LIGHT_LEFT = new ModelSingleCube(16, 16, 0, -1, 5, 1, 1, 1);
	private static final ModelSingleCube MODEL_PSD_LIGHT_RIGHT = new ModelSingleCube(16, 16, 15, -1, 5, 1, 1, 1);
	private static final ModelSingleCube MODEL_APG_TOP = new ModelSingleCube(34, 9, 0, 8, 1, 16, 8, 1);
	private static final ModelAPGDoorBottom MODEL_APG_BOTTOM = new ModelAPGDoorBottom();
	private static final ModelAPGDoorLight MODEL_APG_LIGHT = new ModelAPGDoorLight();
	private static final ModelSingleCube MODEL_APG_DOOR_LOCKED = new ModelSingleCube(6, 6, 5, 10, 1, 6, 6, 0);
	private static final ModelSingleCube MODEL_PSD_DOOR_LOCKED = new ModelSingleCube(6, 6, 5, 6, 1, 6, 6, 0);
	private static final ModelSingleCube MODEL_LIFT_LEFT = new ModelSingleCube(28, 18, 0, 0, 0, 12, 16, 2);
	private static final ModelSingleCube MODEL_LIFT_RIGHT = new ModelSingleCube(28, 18, 4, 0, 0, 12, 16, 2);

	public RenderPSDAPGDoor(BlockEntityRendererProvider.Context dispatcher, int type) {
		this.type = type;
	}

	@Override
	public void render(T entity, float tickDelta, PoseStack matrices, MultiBufferSource buffers, int light, int overlay) {
		GraphicsContext.createInstanceSafe(matrices, buffers, graphicsHolder -> render(entity, tickDelta, graphicsHolder, light, overlay));
	}

	public void render(T entity, float tickDelta, GraphicsContext graphicsHolder, int light, int overlay) {
		final Level world = (entity.getLevel() == null ? null : entity.getLevel());
		if (world == null) {
			return;
		}

		entity.tick(tickDelta);

		final BlockPos blockPos = entity.getBlockPos();
		final Direction facing = (IBlock.getStatePropertySafe(world, blockPos, BlockPSDAPGDoorBase.FACING));
		final boolean side = IBlock.getStatePropertySafe(world, blockPos, BlockPSDAPGDoorBase.SIDE) == EnumSide.RIGHT;
		final boolean half = IBlock.getStatePropertySafe(world, blockPos, BlockPSDAPGDoorBase.HALF) == DoubleBlockHalf.UPPER;
		final boolean end = IBlock.getStatePropertySafe(world, blockPos, BlockPSDAPGDoorBase.END);
		final boolean unlocked = IBlock.getStatePropertySafe(world, blockPos, BlockPSDAPGDoorBase.UNLOCKED);
		final double open = Math.min(entity.getDoorValue(), type >= 3 ? 0.75F : 1);

		final StoredMatrixTransformations storedMatrixTransformations = new StoredMatrixTransformations(0.5 + entity.getBlockPos().getX(), entity.getBlockPos().getY(), 0.5 + entity.getBlockPos().getZ());
		storedMatrixTransformations.add(graphicsHolderNew -> {
			graphicsHolderNew.rotateYDegrees(-facing.toYRot());
			graphicsHolderNew.rotateXDegrees(180);
		});
		final StoredMatrixTransformations storedMatrixTransformationsLight = storedMatrixTransformations.copy();

		switch (type) {
			case 0:
			case 1:
				if (half) {
					MainRenderer.scheduleRender(new ResourceLocation(String.format("mtr:textures/block/light_%s.png", open > 0 ? "on" : "off")), false, open > 0 ? QueuedRenderLayer.LIGHT : QueuedRenderLayer.EXTERIOR, (graphicsHolderNew, offset) -> {
						storedMatrixTransformationsLight.transform(graphicsHolderNew, offset);
						(side ? MODEL_PSD_LIGHT_RIGHT : MODEL_PSD_LIGHT_LEFT).render(graphicsHolderNew, light, overlay, 1, 1, 1, 1);
						graphicsHolderNew.pop();
					});
				}
				if (end) {
					MainRenderer.scheduleRender(new ResourceLocation(String.format("mtr:textures/block/psd_door_end_%s_%s_2_%s.png", half ? "top" : "bottom", side ? "right" : "left", type == 1 ? "2" : "1")), false, QueuedRenderLayer.EXTERIOR, (graphicsHolderNew, offset) -> {
						storedMatrixTransformationsLight.transform(graphicsHolderNew, offset);
						graphicsHolderNew.translate(open / 2 * (side ? -1 : 1), 0, 0);
						(side ? MODEL_PSD_END_RIGHT_2 : MODEL_PSD_END_LEFT_2).render(graphicsHolderNew, light, overlay, 1, 1, 1, 1);
						graphicsHolderNew.pop();
					});
				}
				break;
			case 2:
				if (half) {
					final Block block = world.getBlockState(blockPos.relative(side ? facing.getClockWise() : facing.getCounterClockWise())).getBlock();
					if (block instanceof BlockAPGGlass || block instanceof BlockAPGGlassEnd) {
						MainRenderer.scheduleRender(new ResourceLocation(String.format("mtr:textures/block/apg_door_light_%s.png", open > 0 ? "on" : "off")), false, open > 0 ? QueuedRenderLayer.LIGHT_TRANSLUCENT : QueuedRenderLayer.EXTERIOR, (graphicsHolderNew, offset) -> {
							storedMatrixTransformationsLight.transform(graphicsHolderNew, offset);
							graphicsHolderNew.translate(side ? -0.515625 : 0.515625, 0, 0);
							graphicsHolderNew.scale(0.5F, 1, 1);
							MODEL_APG_LIGHT.render(graphicsHolderNew, light, overlay, 1, 1, 1, 1);
							graphicsHolderNew.pop();
						});
					}
				}
				break;
		}

		storedMatrixTransformations.add(matricesNew -> matricesNew.translate(open * (side ? -1 : 1), 0, 0));

		switch (type) {
			case 0:
			case 1:
				if (end) {
					MainRenderer.scheduleRender(new ResourceLocation(String.format("mtr:textures/block/psd_door_end_%s_%s_1_%s.png", half ? "top" : "bottom", side ? "right" : "left", type == 1 ? "2" : "1")), false, QueuedRenderLayer.EXTERIOR, (graphicsHolderNew, offset) -> {
						storedMatrixTransformations.transform(graphicsHolderNew, offset);
						(side ? MODEL_PSD_END_RIGHT_1 : MODEL_PSD_END_LEFT_1).render(graphicsHolderNew, light, overlay, 1, 1, 1, 1);
						graphicsHolderNew.pop();
					});
				} else {
					MainRenderer.scheduleRender(new ResourceLocation(String.format("mtr:textures/block/psd_door_%s_%s_%s.png", half ? "top" : "bottom", side ? "right" : "left", type == 1 ? "2" : "1")), false, QueuedRenderLayer.EXTERIOR, (graphicsHolderNew, offset) -> {
						storedMatrixTransformations.transform(graphicsHolderNew, offset);
						MODEL_PSD.render(graphicsHolderNew, light, overlay, 1, 1, 1, 1);
						graphicsHolderNew.pop();
					});
				}
				if (half && !unlocked) {
					MainRenderer.scheduleRender(new ResourceLocation(Init.MOD_ID, "textures/block/sign/door_not_in_use.png"), false, QueuedRenderLayer.EXTERIOR, (graphicsHolderNew, offset) -> {
						storedMatrixTransformations.transform(graphicsHolderNew, offset);
						if (end) {
							graphicsHolderNew.translate(side ? 0.25 : -0.25, 0, 0);
						}
						MODEL_PSD_DOOR_LOCKED.render(graphicsHolderNew, light, overlay, 1, 1, 1, 1);
						graphicsHolderNew.pop();
					});
				}
				break;
			case 2:
				MainRenderer.scheduleRender(new ResourceLocation(String.format("mtr:textures/block/apg_door_%s_%s.png", half ? "top" : "bottom", side ? "right" : "left")), false, QueuedRenderLayer.EXTERIOR, (graphicsHolderNew, offset) -> {
					storedMatrixTransformations.transform(graphicsHolderNew, offset);
					(half ? MODEL_APG_TOP : MODEL_APG_BOTTOM).render(graphicsHolderNew, light, overlay, 1, 1, 1, 1);
					graphicsHolderNew.pop();
				});
				if (half && !unlocked) {
					MainRenderer.scheduleRender(new ResourceLocation(Init.MOD_ID, "textures/block/sign/door_not_in_use.png"), false, QueuedRenderLayer.EXTERIOR, (graphicsHolderNew, offset) -> {
						storedMatrixTransformations.transform(graphicsHolderNew, offset);
						MODEL_APG_DOOR_LOCKED.render(graphicsHolderNew, light, overlay, 1, 1, 1, 1);
						graphicsHolderNew.pop();
					});
				}
				break;
			case 4:
				if (IBlock.getStatePropertySafe(world, blockPos, TripleHorizontalBlock.CENTER)) {
					break;
				}
				storedMatrixTransformations.add(matricesNew -> matricesNew.translate(side ? 0.5 : -0.5, 0, 0));
			case 3:
				MainRenderer.scheduleRender(new ResourceLocation(String.format("mtr:textures/block/lift_door_%s_%s_1.png", half ? "top" : "bottom", side ? "right" : "left")), false, QueuedRenderLayer.EXTERIOR, (graphicsHolderNew, offset) -> {
					storedMatrixTransformations.transform(graphicsHolderNew, offset);
					(side ? MODEL_LIFT_RIGHT : MODEL_LIFT_LEFT).render(graphicsHolderNew, light, overlay, 1, 1, 1, 1);
					graphicsHolderNew.pop();
				});
				if (half && !unlocked) {
					MainRenderer.scheduleRender(new ResourceLocation(Init.MOD_ID, "textures/block/sign/door_not_in_use.png"), false, QueuedRenderLayer.EXTERIOR, (graphicsHolderNew, offset) -> {
						storedMatrixTransformations.transform(graphicsHolderNew, offset);
						graphicsHolderNew.translate(side ? 0.125 : -0.125, 0, 0);
						MODEL_PSD_DOOR_LOCKED.render(graphicsHolderNew, light, overlay, 1, 1, 1, 1);
						graphicsHolderNew.pop();
					});
				}
				break;
		}
	}

	@Override
	public boolean shouldRenderOffScreen(T blockEntity) {
		return true;
	}

	private static class ModelSingleCube extends MtrModel {

		private final MtrModelPart cube;

		private ModelSingleCube(int textureWidth, int textureHeight, int x, int y, int z, int length, int height, int depth) {
			super(textureWidth, textureHeight);
			cube = createModelPart();
			cube.setTextureUVOffset(0, 0).addCuboid(x - 8, y - 16, z - 8, length, height, depth, 0, false);
			buildModel();
		}

		@Override
		public void render(GraphicsContext graphicsHolder, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
			cube.render(graphicsHolder, 0, 0, 0, packedLight, packedOverlay);
		}
	}

	private static class ModelAPGDoorBottom extends MtrModel {

		private final MtrModelPart bone;

		private ModelAPGDoorBottom() {
			super(34, 27);

			bone = createModelPart();
			bone.setTextureUVOffset(0, 0).addCuboid(-8, -16, -7, 16, 16, 1, 0, false);
			bone.setTextureUVOffset(0, 17).addCuboid(-8, -6, -8, 16, 6, 1, 0, false);

			final MtrModelPart cube = bone.addChild();
			cube.setPivot(0, -6, -8);
			cube.setRotation(-0.7854F, 0, 0);
			cube.setTextureUVOffset(0, 24).addCuboid(-8, -2, 0, 16, 2, 1, 0, false);

			buildModel();
		}

		@Override
		public void render(GraphicsContext graphicsHolder, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
			bone.render(graphicsHolder, 0, 0, 0, packedLight, packedOverlay);
		}
	}

	private static class ModelAPGDoorLight extends MtrModel {

		private final MtrModelPart bone;

		private ModelAPGDoorLight() {
			super(8, 8);

			bone = createModelPart();
			bone.setTextureUVOffset(0, 4).addCuboid(-0.5F, -9, -7, 1, 1, 3, 0.05F, false);

			final MtrModelPart cube = bone.addChild();
			cube.setPivot(0, -9.05F, -4.95F);
			cube.setRotation(0.3927F, 0, 0);
			cube.setTextureUVOffset(0, 0).addCuboid(-0.5F, 0.05F, -3.05F, 1, 1, 3, 0.05F, false);

			buildModel();
		}

		@Override
		public void render(GraphicsContext graphicsHolder, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
			bone.render(graphicsHolder, 0, 0, 0, packedLight, packedOverlay);
		}
	}
}
