package org.mtr.mod.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.mtr.mod.BlockEntityTypes;

import javax.annotation.Nonnull;
import java.util.List;

public class BlockStationNameEntrance extends BlockStationNameBase implements IBlock {

	public static final IntegerProperty STYLE = IntegerProperty.create("propagate_property", 0, 5);

	public BlockStationNameEntrance(BlockBehaviour.Properties blockSettings) {
		super(blockSettings);
	}

	@Nonnull
	@Override
	public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return IBlock.checkHoldingBrush(world, player, () -> {
			world.setBlock(pos, state.cycle(STYLE), 3);
			propagate(world, pos, IBlock.getStatePropertySafe(state, FACING).getClockWise(), STYLE, 1);
			propagate(world, pos, IBlock.getStatePropertySafe(state, FACING).getCounterClockWise(), STYLE, 1);
		});
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext ctx) {
		final BlockPos pos = ctx.getClickedPos();
		final Direction side = ctx.getClickedFace();
		final Direction facing = side.getOpposite();

		if (side != Direction.UP && side != Direction.DOWN) {
			final BlockState leftState = ctx.getLevel().getBlockState(pos.relative(facing.getCounterClockWise()));
			final BlockState rightState = ctx.getLevel().getBlockState(pos.relative(facing.getClockWise()));

			final int nearbyStyle;
			if (leftState.getBlock() instanceof BlockStationNameEntrance) {
				nearbyStyle = IBlock.getStatePropertySafe(leftState, STYLE);
			} else if (rightState.getBlock() instanceof BlockStationNameEntrance) {
				nearbyStyle = IBlock.getStatePropertySafe(rightState, STYLE);
			} else {
				nearbyStyle = 0;
			}

			return defaultBlockState()
					.setValue(FACING, facing)
					.setValue(STYLE, nearbyStyle);
		} else {
			return null;
		}
	}

	@Nonnull
	@Override
	public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
		final boolean tall = IBlock.getStatePropertySafe(state, STYLE) % 2 == 1;
		return IBlock.getVoxelShapeByDirection(0, tall ? 0 : 4, 0, 16, tall ? 16 : 12, 1, IBlock.getStatePropertySafe(state, FACING));
	}

	@Nonnull
	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Nonnull
	@Override
	public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos blockPos, BlockState blockState) {
		return new BlockEntity(blockPos, blockState);
	}

	@Override
	public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
		builder.add(STYLE);
	}

	public static class BlockEntity extends BlockEntityBase {

		public BlockEntity(BlockPos pos, BlockState state) {
			super(BlockEntityTypes.STATION_NAME_ENTRANCE.get(), pos, state, 0, 0.00625F, false);
		}

		@Override
		public int getColor(BlockState state) {
			switch (IBlock.getStatePropertySafe(state, BlockStationNameBase.COLOR)) {
				case 1:
					return ARGB_LIGHT_GRAY;
				case 2:
					return ARGB_BLACK;
				default:
					return ARGB_WHITE;
			}
		}
	}
}
