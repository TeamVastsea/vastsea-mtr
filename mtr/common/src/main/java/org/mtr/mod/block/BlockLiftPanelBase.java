package org.mtr.mod.block;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.mtr.mod.Items;
import org.mtr.mod.generated.lang.TranslationProvider;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

public abstract class BlockLiftPanelBase extends Block implements IBlock, TripleHorizontalBlock, EntityBlock {

	private final boolean isOdd;
	private final boolean isFlat;

	public BlockLiftPanelBase(boolean isOdd, boolean isFlat) {
		super(org.mtr.mod.Blocks.createDefaultBlockSettings(true, blockState -> 5));
		this.isOdd = isOdd;
		this.isFlat = isFlat;
	}

	@Nonnull
	@Override
	public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor world, BlockPos pos, BlockPos neighborPos) {
		if (isOdd) {
			return TripleHorizontalBlock.getStateForNeighborUpdate(state, direction, neighborState.is(this), super.updateShape(state, direction, neighborState, world, pos, neighborPos));
		} else {
			if (IBlock.getSideDirection(state) == direction && !neighborState.is(this)) {
				return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
			} else {
				return state;
			}
		}
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext ctx) {
		final Direction direction = ctx.getHorizontalDirection();
		if (isOdd) {
			return TripleHorizontalBlock.getPlacementState(ctx, defaultBlockState());
		} else {
			return IBlock.isReplaceable(ctx, direction.getClockWise(), 2) ? defaultBlockState().setValue(FACING, direction).setValue(SIDE, EnumSide.LEFT) : null;
		}
	}

	@Nonnull
	@Override
	public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
		return IBlock.getVoxelShapeByDirection(0, 0, 0, 16, 16, isFlat ? 1 : 4, (state.getValue(FACING)));
	}

	@Override
	public void setPlacedBy(Level world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
		if (!world.isClientSide()) {
			final Direction direction = IBlock.getStatePropertySafe(state, FACING);

			if (isOdd) {
				TripleHorizontalBlock.onPlaced(world, pos, state, defaultBlockState());
			} else {
				world.setBlock(pos.relative(direction.getClockWise()), defaultBlockState().setValue(FACING, direction).setValue(SIDE, EnumSide.RIGHT), 3);
			}

			world.updateNeighborsAt(pos, net.minecraft.world.level.block.Blocks.AIR);
			state.updateNeighbourShapes(world, pos, 3);
		}
	}

	@Override
	public void playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
		if (isOdd) {
			TripleHorizontalBlock.onBreak(world, pos, state, player);
		} else {
			if (IBlock.getStatePropertySafe(state, SIDE) == EnumSide.RIGHT) {
				IBlock.onBreakCreative(world, player, pos.relative(IBlock.getSideDirection(state)));
			}
		}
		super.playerWillDestroy(world, pos, state, player);
	}

	@Nonnull
	@Override
	public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (world.isClientSide()) {
			return InteractionResult.SUCCESS;
		} else {
			return player.isHolding(Items.LIFT_BUTTONS_LINK_CONNECTOR.get()) || player.isHolding(Items.LIFT_BUTTONS_LINK_REMOVER.get()) ? InteractionResult.PASS : InteractionResult.FAIL;
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, @Nullable BlockGetter world, List<Component> tooltip, TooltipFlag options) {
		tooltip.add((isOdd ? TranslationProvider.TOOLTIP_MTR_RAILWAY_SIGN_ODD : TranslationProvider.TOOLTIP_MTR_RAILWAY_SIGN_EVEN).getMutableText().withStyle(ChatFormatting.GRAY));
	}

	public abstract static class BlockEntityBase extends SyncedBlockEntity {

		private BlockPos trackPosition = null;
		private static final String KEY_TRACK_FLOOR_POS = "track_floor_pos";

		public BlockEntityBase(BlockEntityType<?> type, BlockPos pos, BlockState state, boolean isOdd) {
			super(type, pos, state);
		}

		@Override
		public void load(CompoundTag compoundTag) {
			final long data = compoundTag.getLong(KEY_TRACK_FLOOR_POS);
			trackPosition = data == 0 ? null : BlockPos.of(data);
			super.load(compoundTag);
		}

		@Override
		public void saveAdditional(CompoundTag compoundTag) {
			super.saveAdditional(compoundTag);
			compoundTag.putLong(KEY_TRACK_FLOOR_POS, trackPosition == null ? 0 : trackPosition.asLong());
		}

		public void registerFloor(Level world, BlockPos pos, boolean isAdd) {
			if (IBlock.getStatePropertySafe(world, getBlockPos(), SIDE) == EnumSide.RIGHT) {
				final net.minecraft.world.level.block.entity.BlockEntity blockEntity = world.getBlockEntity(getBlockPos().relative(IBlock.getStatePropertySafe(world, getBlockPos(), FACING).getCounterClockWise()));
				if (blockEntity != null && blockEntity instanceof BlockLiftPanelBase.BlockEntityBase) {
					((BlockEntityBase) blockEntity).registerFloor(world, pos, isAdd);
				}
			} else {
				if (isAdd) {
					trackPosition = pos;
				} else {
					trackPosition = null;
				}
				setChanged();
			}
		}

		@Nullable
		public BlockPos getTrackPosition() {
			return trackPosition;
		}
	}
}
