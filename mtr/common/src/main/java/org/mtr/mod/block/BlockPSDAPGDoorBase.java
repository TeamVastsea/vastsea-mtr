package org.mtr.mod.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.StateDefinition;
import org.mtr.core.data.Vehicle;
import org.mtr.core.tool.Utilities;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.render.RenderVehicleHelper;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

public abstract class BlockPSDAPGDoorBase extends BlockPSDAPGBase implements EntityBlock {

	public static final BooleanProperty END = BooleanProperty.create("end");
	public static final BooleanProperty UNLOCKED = BooleanProperty.create("unlocked");

	@Nonnull
	@Override
	public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor world, BlockPos pos, BlockPos neighborPos) {
		if (IBlock.getSideDirection(state) == direction && !neighborState.is(this)) {
			return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
		} else {
			final BlockState superState = super.updateShape(state, direction, neighborState, world, pos, neighborPos);
			if (superState.getBlock().equals(net.minecraft.world.level.block.Blocks.AIR)) {
				return superState;
			} else {
				final boolean end = world.getBlockState(pos.relative(IBlock.getSideDirection(state).getOpposite())).getBlock() instanceof BlockPSDAPGGlassEndBase;
				return superState.setValue(END, end);
			}
		}
	}

	@Override
	public void playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
		BlockPos offsetPos = pos;
		if (IBlock.getStatePropertySafe(state, HALF) == DoubleBlockHalf.UPPER) {
			offsetPos = offsetPos.below();
		}
		if (IBlock.getStatePropertySafe(state, SIDE) == EnumSide.RIGHT) {
			offsetPos = offsetPos.relative(IBlock.getSideDirection(state));
		}
		IBlock.onBreakCreative(world, player, offsetPos);
		super.playerWillDestroy(world, pos, state, player);
	}

	@Nonnull
	@Override
	public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return IBlock.checkHoldingBrush(world, player, () -> {
			final boolean unlocked = IBlock.getStatePropertySafe(state, UNLOCKED);
			for (int y = -1; y <= 1; y++) {
				final BlockState scanState = world.getBlockState(pos.above(y));
				if (state.is(scanState.getBlock())) {
					lockDoor(world, pos.above(y), scanState, !unlocked);
				}
			}
			player.displayClientMessage((unlocked ? TranslationProvider.GUI_MTR_PSD_APG_DOOR_LOCKED : TranslationProvider.GUI_MTR_PSD_APG_DOOR_UNLOCKED).getText(), true);
		});
	}

	@Nonnull
	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
		// The serverside collision shape is always empty, and the clientside collision shape is determined by the vehicle door positions the client sees
		final net.minecraft.world.level.block.entity.BlockEntity entity = world.getBlockEntity(pos);
		if (entity != null && entity instanceof BlockEntityBase && entity.getLevel() != null && entity.getLevel().isClientSide() && ((BlockEntityBase) entity).getDoorValue() == 0) {
			return super.getCollisionShape(state, world, pos, context);
		} else {
			return Shapes.empty();
		}
	}

	@Override
	public void entityInside(BlockState state, Level world, BlockPos pos, Entity entity) {
		if (world.isClientSide() && entity instanceof Player) {
			final Direction facing = IBlock.getStatePropertySafe(state, FACING);
			final boolean inDoorHitbox;

			// TODO don't hard code these bounds
			switch (facing) {
				case NORTH:
					inDoorHitbox = entity.getZ() + RenderVehicleHelper.HALF_PLAYER_WIDTH > pos.getZ() + 0.01 && entity.getZ() - RenderVehicleHelper.HALF_PLAYER_WIDTH < pos.getZ() + 0.24;
					break;
				case EAST:
					inDoorHitbox = entity.getX() + RenderVehicleHelper.HALF_PLAYER_WIDTH > pos.getX() + 1 - 0.24 && entity.getX() - RenderVehicleHelper.HALF_PLAYER_WIDTH < pos.getX() + 1 - 0.01;
					break;
				case SOUTH:
					inDoorHitbox = entity.getZ() + RenderVehicleHelper.HALF_PLAYER_WIDTH > pos.getZ() + 1 - 0.24 && entity.getZ() - RenderVehicleHelper.HALF_PLAYER_WIDTH < pos.getZ() + 1 - 0.01;
					break;
				case WEST:
					inDoorHitbox = entity.getX() + RenderVehicleHelper.HALF_PLAYER_WIDTH > pos.getX() + 0.01 && entity.getX() - RenderVehicleHelper.HALF_PLAYER_WIDTH < pos.getX() + 0.24;
					break;
				default:
					inDoorHitbox = false;
			}

			if (inDoorHitbox) {
				final boolean southWest = facing == Direction.SOUTH || facing == Direction.WEST;
				final boolean side = IBlock.getStatePropertySafe(state, SIDE) == EnumSide.RIGHT;
				final double doorBlockedAmount;

				switch (facing) {
					case NORTH:
					case SOUTH:
						doorBlockedAmount = Utilities.isBetween(entity.getX(), pos.getX(), pos.getX() + 1) ? ((side == southWest) ? pos.getX() + 1 - entity.getX() : entity.getX() - pos.getX()) + RenderVehicleHelper.HALF_PLAYER_WIDTH : 0;
						break;
					case EAST:
					case WEST:
						doorBlockedAmount = Utilities.isBetween(entity.getZ(), pos.getZ(), pos.getZ() + 1) ? ((side == southWest) ? pos.getZ() + 1 - entity.getZ() : entity.getZ() - pos.getZ()) + RenderVehicleHelper.HALF_PLAYER_WIDTH : 0;
						break;
					default:
						doorBlockedAmount = 0;
				}

				if (doorBlockedAmount > 0) {
					// TODO
				}
			}
		}
	}

	@Nonnull
	@Override
	public RenderShape getRenderShape(BlockState state) {
		return RenderShape.ENTITYBLOCK_ANIMATED;
	}

	@Override
	public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(END);
		builder.add(FACING);
		builder.add(HALF);
		builder.add(SIDE);
		builder.add(UNLOCKED);
	}

	private static void lockDoor(Level world, BlockPos pos, BlockState state, boolean unlocked) {
		final Direction facing = IBlock.getStatePropertySafe(state, FACING);
		final BlockPos leftPos = pos.relative(facing.getCounterClockWise());
		final BlockPos rightPos = pos.relative(facing.getClockWise());
		final BlockState leftState = world.getBlockState(leftPos);
		final BlockState rightState = world.getBlockState(rightPos);

		if (leftState.is(state.getBlock())) {
			final BlockState toggled = leftState.setValue(UNLOCKED, unlocked);
			world.setBlock(leftPos, toggled, 3);
		}

		if (rightState.is(state.getBlock())) {
			final BlockState toggled = rightState.setValue(UNLOCKED, unlocked);
			world.setBlock(rightPos, toggled, 3);
		}

		world.setBlock(pos, state.setValue(UNLOCKED, unlocked), 3);
	}

	@Nullable
	private static BlockEntityBase getBottomBlockEntity(@Nullable Level world, BlockPos pos) {
		final net.minecraft.world.level.block.entity.BlockEntity blockEntity = world == null ? null : world.getBlockEntity(pos.below(IBlock.getStatePropertySafe(world.getBlockState(pos), HALF) == DoubleBlockHalf.UPPER ? 1 : 0));
		return blockEntity != null && blockEntity instanceof BlockEntityBase ? (BlockEntityBase) blockEntity : null;
	}

	public static abstract class BlockEntityBase extends SyncedBlockEntity implements IGui {

		private double doorValue;
		private double doorOverrideValue;
		private int doorTarget;

		private static final int REDSTONE_DETECT_DEPTH = 3;

		public BlockEntityBase(BlockEntityType<?> type, BlockPos pos, BlockState state) {
			super(type, pos, state);
		}

		public void setDoorValue(double vehicleDoorValue) {
			final BlockEntityBase blockEntityBase = getBottomBlockEntity(getLevel(), getBlockPos());
			if (blockEntityBase != null) {
				blockEntityBase.doorValue = Utilities.clamp(vehicleDoorValue, 0, 1);
				blockEntityBase.doorTarget = 1;
			}
		}

		public double getDoorValue() {
			final BlockState state = getBlockState();
			final Direction facing = IBlock.getStatePropertySafe(state, FACING);
			final Direction otherDirection = IBlock.getStatePropertySafe(state, SIDE) == EnumSide.RIGHT ? facing.getCounterClockWise() : facing.getClockWise();
			final BlockEntityBase blockEntityBase1 = getBottomBlockEntity(getLevel(), getBlockPos());
			final BlockEntityBase blockEntityBase2 = getBottomBlockEntity(getLevel(), getBlockPos().relative(otherDirection));
			return Math.max(blockEntityBase1 == null ? 0 : blockEntityBase1.doorValue, blockEntityBase2 == null ? 0 : blockEntityBase2.doorValue);
		}

		public void tick(float tickDelta) {
			final Level world = getLevel();
			if (world == null) {
				return;
			}

			// Only tick the bottom blocks
			if (IBlock.getStatePropertySafe(getBlockState(), HALF) == DoubleBlockHalf.UPPER) {
				return;
			}

			if (receivedRedstonePower(world, getBlockPos(), getBlockState())) {
				doorTarget = 2;
			}

			final double millisElapsed = tickDelta * 20;

			if (doorTarget == 2) {
				doorValue = Math.min(1, doorValue + millisElapsed / Vehicle.DOOR_MOVE_TIME * 2);
			}

			if (doorTarget >= 0) {
				doorTarget--;
			} else {
				doorValue = Math.max(doorOverrideValue, doorValue - millisElapsed / Vehicle.DOOR_MOVE_TIME * 2);
			}

			doorOverrideValue = 0;
		}

		private static boolean receivedRedstonePower(Level world, BlockPos pos, BlockState state) {
			if (!IBlock.getStatePropertySafe(state, UNLOCKED)) {
				return false;
			}

			final Direction facing = IBlock.getStatePropertySafe(state, FACING);
			final Direction otherDirection = IBlock.getStatePropertySafe(state, SIDE) == EnumSide.RIGHT ? facing.getCounterClockWise() : facing.getClockWise();

			for (int i = 2; i <= REDSTONE_DETECT_DEPTH; i++) {
				final BlockPos checkPos = pos.below(i);
				final boolean emit = world.hasSignal(checkPos, Direction.UP);
				final boolean emitNearby = world.hasSignal(checkPos.relative(otherDirection), Direction.UP);
				if (emit || emitNearby) {
					return true;
				}
			}

			return false;
		}
	}
}