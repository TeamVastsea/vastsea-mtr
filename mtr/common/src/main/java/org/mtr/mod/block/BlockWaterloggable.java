package org.mtr.mod.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.SlabType;

import javax.annotation.Nonnull;
import java.util.List;

public abstract class BlockWaterloggable extends Block implements SimpleWaterloggedBlock {

	public BlockWaterloggable(BlockBehaviour.Properties blockSettings) {
		super(blockSettings);
		registerDefaultState(defaultBlockState().setValue(SlabBlock.WATERLOGGED, false));
	}

	@Nonnull
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext itemPlacementContext) {
		return defaultBlockState().setValue(SlabBlock.WATERLOGGED, itemPlacementContext.getLevel().getFluidState(itemPlacementContext.getClickedPos()).getType() == Fluids.WATER);
	}

	@Nonnull
	@Override
	public FluidState getFluidState(BlockState state) {
		return state.getValue(SlabBlock.WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
	}

	@Nonnull
	@Override
	public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor world, BlockPos pos, BlockPos neighborPos) {
		if (state.getValue(SlabBlock.WATERLOGGED)) {
			world.scheduleTick( pos, Fluids.WATER, 5);
		}

		return super.updateShape(state, direction, neighborState, world, pos, neighborPos);
	}

	@Override
	public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(SlabBlock.WATERLOGGED);
	}
}
