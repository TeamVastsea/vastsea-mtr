package org.mtr.mod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.mtr.mod.BlockEntityTypes;

import javax.annotation.Nonnull;

public class BlockArrivalProjector1Large extends BlockArrivalProjectorBase {

	private static final int MAX_ARRIVALS = 16;

	public BlockArrivalProjector1Large() {
		super(MAX_ARRIVALS);
	}

	@Nonnull
	@Override
	public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos blockPos, BlockState blockState) {
		return new BlockEntity(blockPos, blockState);
	}

	public static class BlockEntity extends BlockEntityArrivalProjectorBase {

		public BlockEntity(BlockPos pos, BlockState state) {
			super(MAX_ARRIVALS, BlockEntityTypes.ARRIVAL_PROJECTOR_1_LARGE.get(), pos, state);
		}
	}
}
