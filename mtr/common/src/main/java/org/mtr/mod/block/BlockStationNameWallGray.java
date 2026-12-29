package org.mtr.mod.block;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.mtr.mod.BlockEntityTypes;

import javax.annotation.Nonnull;

public class BlockStationNameWallGray extends BlockStationNameWallBase {

	public BlockStationNameWallGray(BlockBehaviour.Properties blockSettings) {
		super(blockSettings);
	}

	@Nonnull
	@Override
	public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos blockPos, BlockState blockState) {
		return new BlockEntity(blockPos, blockState);
	}

	public static class BlockEntity extends BlockEntityWallBase {

		public BlockEntity(BlockPos pos, BlockState state) {
			super(BlockEntityTypes.STATION_NAME_WALL_GRAY.get(), pos, state);
		}

		@Override
		public int getColor(BlockState state) {
			return ARGB_LIGHT_GRAY;
		}
	}
}
