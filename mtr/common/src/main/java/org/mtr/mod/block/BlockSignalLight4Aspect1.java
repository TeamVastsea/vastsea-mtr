package org.mtr.mod.block;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.mtr.mod.BlockEntityTypes;

import javax.annotation.Nonnull;

public class BlockSignalLight4Aspect1 extends BlockSignalLightBase {

	public BlockSignalLight4Aspect1(BlockBehaviour.Properties blockSettings) {
		super(blockSettings, 3, 16);
	}

	@Nonnull
	@Override
	public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos blockPos, BlockState blockState) {
		return new BlockEntity(blockPos, blockState);
	}

	public static class BlockEntity extends BlockSignalBase.BlockEntityBase {

		public BlockEntity(BlockPos pos, BlockState state) {
			super(BlockEntityTypes.SIGNAL_LIGHT_4_ASPECT_1.get(), false, pos, state);
		}
	}
}
