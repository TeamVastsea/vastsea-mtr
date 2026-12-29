package org.mtr.mod.block;

import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.mtr.mod.Blocks;

public class BlockStationColorGlass extends BlockStationColor {

	public BlockStationColorGlass() {
		super(Blocks.createDefaultBlockSettings(false).noOcclusion());
	}

	@Override
	public boolean skipRendering(BlockState state, BlockState neighborState, Direction direction) {
		return neighborState.getBlock() instanceof BlockStationColorGlass || (neighborState.getBlock() instanceof BlockStationColorGlassSlab && neighborState.getValue(SlabBlock.TYPE) == SlabType.DOUBLE) || super.skipRendering(state, neighborState, direction);
	}

	@Override
	public float getShadeBrightness(BlockState state, BlockGetter world, BlockPos pos) {
		return 1;
	}

	@Override
	public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
		return true;
	}
}
