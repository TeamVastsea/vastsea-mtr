package org.mtr.mod.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.StateDefinition;
import org.mtr.core.tool.Vector;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.mtr.mod.Blocks;

import javax.annotation.Nonnull;
import java.util.List;

public abstract class BlockLiftTrackBase extends Block implements IBlock {

	public BlockLiftTrackBase() {
		super(Blocks.createDefaultBlockSettings(true));
	}

	@Nonnull
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, getFacing(context));
	}

	@Override
	public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	public abstract ObjectArrayList<Direction> getConnectingDirections(BlockState blockState);

	public Vector getCenterPoint(BlockPos blockPos, BlockState blockState) {
		return new Vector(blockPos.getX(), blockPos.getY(), blockPos.getZ());
	}

	protected static Direction getFacing(BlockPlaceContext context) {
		final Direction oppositeFace = context.getClickedFace().getOpposite();
		if (oppositeFace.getStepY() == 0) {
			return oppositeFace;
		} else {
			final BlockState state = context.getLevel().getBlockState(context.getClickedPos().relative(oppositeFace));
			if (state.getBlock() instanceof BlockLiftTrackBase) {
				return IBlock.getStatePropertySafe(state, FACING);
			} else {
				return context.getHorizontalDirection();
			}
		}
	}
}
