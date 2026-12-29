package org.mtr.mod.block;

import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.SlabType;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public interface DoubleVerticalBlock extends IBlock {

	@Nonnull
	static BlockState getStateForNeighborUpdate(BlockState blockState, Direction direction, boolean isThis, BlockState defaultBlockState) {
		final boolean isTop = IBlock.getStatePropertySafe(blockState, HALF) == DoubleBlockHalf.UPPER;
		if ((isTop && direction == Direction.DOWN || !isTop && direction == Direction.UP) && !isThis) {
			return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
		} else {
			return defaultBlockState;
		}
	}

	static void onPlaced(Level world, BlockPos blockPos, BlockState blockState, BlockState defaultPlacementState) {
		if (!world.isClientSide()) {
			final Direction direction = IBlock.getStatePropertySafe(blockState, FACING);
			world.setBlock(blockPos.above(), defaultPlacementState.setValue(FACING, direction).setValue(HALF, DoubleBlockHalf.UPPER), 3);
			world.updateNeighborsAt(blockPos, net.minecraft.world.level.block.Blocks.AIR);
			blockState.updateNeighbourShapes(world, blockPos, 3);
		}
	}

	@Nullable
	static BlockState getPlacementState(BlockPlaceContext itemPlacementContext, BlockState defaultPlacementState) {
		final Direction direction = itemPlacementContext.getHorizontalDirection();
		return IBlock.isReplaceable(itemPlacementContext, Direction.UP, 2) ? defaultPlacementState.setValue(FACING, direction).setValue(HALF, DoubleBlockHalf.LOWER) : null;
	}

	static void onBreak(Level world, BlockPos blockPos, BlockState blockState, Player playerEntity) {
		final BlockPos breakBlockPos;
		if (IBlock.getStatePropertySafe(blockState, HALF) == DoubleBlockHalf.UPPER) {
			breakBlockPos = blockPos.below();
		} else {
			breakBlockPos = blockPos;
		}
		IBlock.onBreakCreative(world, playerEntity, breakBlockPos);
	}
}
