package org.mtr.mod.render;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import org.mtr.core.data.Station;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.InitClient;
import org.mtr.mod.block.BlockStationNameBase;
import org.mtr.mod.block.IBlock;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;

public abstract class RenderStationNameBase<T extends BlockStationNameBase.BlockEntityBase> implements BlockEntityRenderer<T>, IGui, IDrawing {

	public RenderStationNameBase(BlockEntityRendererProvider.Context dispatcher) {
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

		final BlockPos pos = entity.getBlockPos();
		final BlockState state = world.getBlockState(pos);
		final Direction facing = (IBlock.getStatePropertySafe(state, BlockStationNameBase.FACING));
		final int color = RenderRouteBase.getShadingColor(facing, entity.getColor(state));

		final StoredMatrixTransformations storedMatrixTransformations = new StoredMatrixTransformations(0.5 + pos.getX(), 0.5 + entity.yOffset + pos.getY(), 0.5 + pos.getZ());
		storedMatrixTransformations.add(graphicsHolderNew -> {
			graphicsHolderNew.rotateYDegrees(-facing.toYRot());
			graphicsHolderNew.rotateZDegrees(180);
		});

		final Station station = InitClient.findStation(pos);
		for (int i = 0; i < (entity.isDoubleSided ? 2 : 1); i++) {
			final StoredMatrixTransformations storedMatrixTransformations2 = storedMatrixTransformations.copy();
			final boolean shouldFlip = i == 1;
			storedMatrixTransformations2.add(graphicsHolderNew -> {
				if (shouldFlip) {
					graphicsHolderNew.rotateYDegrees(180);
				}
				graphicsHolderNew.translate(0, 0, 0.5 - entity.zOffset - SMALL_OFFSET);
			});
			drawStationName(world, pos, state, facing, storedMatrixTransformations2, station == null ? TranslationProvider.GUI_MTR_UNTITLED.getString() : station.getName(), station == null ? 0 : station.getColor(), color, light);
		}
	}

	protected abstract void drawStationName(Level world, BlockPos pos, BlockState state, Direction facing, StoredMatrixTransformations storedMatrixTransformations, String stationName, int stationColor, int color, int light);
}
