package org.mtr.mod.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.util.RandomSource;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.server.level.ServerPlayer;

import org.mtr.mod.packet.PacketNetwork;

import org.mtr.core.data.Depot;
import org.mtr.core.operation.NearbyAreasRequest;
import org.mtr.core.operation.NearbyAreasResponse;
import org.mtr.core.servlet.OperationProcessor;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.mtr.mod.BlockEntityTypes;
import org.mtr.mod.Init;
import org.mtr.mod.Items;
import org.mtr.mod.item.ItemDepotDriverKey;
import org.mtr.mod.packet.PacketOpenBlockEntityScreen;

import javax.annotation.Nonnull;
import java.util.List;

public class BlockDriverKeyDispenser extends BlockWaterloggable implements IBlock, EntityBlock {

	public static final BooleanProperty TRIGGERED = BooleanProperty.create("triggered");

	public BlockDriverKeyDispenser(BlockBehaviour.Properties blockSettings) {
		super(blockSettings.noOcclusion());
	}

	@Nonnull
	@Override
	public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return IBlock.checkHoldingBrush(world, player, () -> {
			final net.minecraft.world.level.block.entity.BlockEntity entity = world.getBlockEntity(pos);
			if (entity != null && entity instanceof BlockEntity) {
				((BlockEntity) entity).setChanged();
				PacketNetwork.sendPacketToClient(((ServerPlayer) player), new PacketOpenBlockEntityScreen(pos));
			}
		});
	}

	@Nonnull
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext itemPlacementContext) {
		final Direction facing = itemPlacementContext.getHorizontalDirection().getOpposite();
		return super.getStateForPlacement(itemPlacementContext).setValue(FACING, facing);
	}

	@Override
	public void neighborChanged(BlockState state, Level world, BlockPos pos, Block sourceBlock, BlockPos sourcePos, boolean notify) {
		final boolean hasPower = isReceivingRedstonePower(world, pos) || isReceivingRedstonePower(world, pos.above());
		final boolean isTriggered = state.getValue(TRIGGERED);
		if (hasPower && !isTriggered) {
			world.scheduleTick( pos, this, 4);
			world.setBlock(pos, state.setValue(TRIGGERED, true), 2);
		} else if (!hasPower && isTriggered) {
			world.setBlock(pos, state.setValue(TRIGGERED, false), 2);
		}
	}

	@Override
	public void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
		final net.minecraft.world.level.block.entity.BlockEntity blockEntity = world.getBlockEntity(pos);
		if (blockEntity != null && blockEntity instanceof BlockEntity) {
			((BlockEntity) blockEntity).dispense((state.getValue(FACING)));
		}
	}

	@Override
	public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(FACING);
		builder.add(TRIGGERED);
	}

	@Nonnull
	@Override
	public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos blockPos, BlockState blockState) {
		return new BlockEntity(blockPos, blockState);
	}

	/**
	 * See {@link net.minecraft.world.level.SignalGetter#hasNeighborSignal(net.minecraft.core.BlockPos)}
	 */
	private static boolean isReceivingRedstonePower(Level world, BlockPos pos) {
		if (world.hasSignal(pos.below(), Direction.DOWN)) {
			return true;
		} else if (world.hasSignal(pos.above(), Direction.UP)) {
			return true;
		} else if (world.hasSignal(pos.north(), Direction.NORTH)) {
			return true;
		} else if (world.hasSignal(pos.south(), Direction.SOUTH)) {
			return true;
		} else if (world.hasSignal(pos.west(), Direction.WEST)) {
			return true;
		} else {
			return world.hasSignal(pos.east(), Direction.EAST);
		}
	}

	public static class BlockEntity extends SyncedBlockEntity {

		private boolean dispenseBasicDriverKey = false;
		private boolean dispenseAdvancedDriverKey = false;
		private boolean dispenseGuardKey = false;
		private long timeout = Depot.MILLIS_PER_HOUR;

		private static final String KEY_DISPENSE_BASIC_DRIVER_KEY = "dispense_basic_driver_key";
		private static final String KEY_DISPENSE_ADVANCED_DRIVER_KEY = "dispense_advanced_driver_key";
		private static final String KEY_DISPENSE_GUARD_KEY = "dispense_gaurd_key";
		private static final String KEY_TIMEOUT = "timeout";

		public BlockEntity(BlockPos pos, BlockState state) {
			super(BlockEntityTypes.DRIVER_KEY_DISPENSER.get(), pos, state);
		}

		@Override
		public void load(CompoundTag compoundTag) {
			dispenseBasicDriverKey = compoundTag.getBoolean(KEY_DISPENSE_BASIC_DRIVER_KEY);
			dispenseAdvancedDriverKey = compoundTag.getBoolean(KEY_DISPENSE_ADVANCED_DRIVER_KEY);
			dispenseGuardKey = compoundTag.getBoolean(KEY_DISPENSE_GUARD_KEY);
			timeout = compoundTag.getLong(KEY_TIMEOUT);
			super.load(compoundTag);
		}

		@Override
		public void saveAdditional(CompoundTag compoundTag) {
			compoundTag.putBoolean(KEY_DISPENSE_BASIC_DRIVER_KEY, dispenseBasicDriverKey);
			compoundTag.putBoolean(KEY_DISPENSE_ADVANCED_DRIVER_KEY, dispenseAdvancedDriverKey);
			compoundTag.putBoolean(KEY_DISPENSE_GUARD_KEY, dispenseGuardKey);
			compoundTag.putLong(KEY_TIMEOUT, timeout);
			super.saveAdditional(compoundTag);
		}

		public void setData(boolean dispenseBasicDriverKey, boolean dispenseAdvancedDriverKey, boolean dispenseGuardKey, long timeout) {
			this.dispenseBasicDriverKey = dispenseBasicDriverKey;
			this.dispenseAdvancedDriverKey = dispenseAdvancedDriverKey;
			this.dispenseGuardKey = dispenseGuardKey;
			this.timeout = timeout;
			setChanged();
		}

		public boolean getDispenseBasicDriverKey() {
			return dispenseBasicDriverKey;
		}

		public boolean getDispenseAdvancedDriverKey() {
			return dispenseAdvancedDriverKey;
		}

		public boolean getDispenseGuardKey() {
			return dispenseGuardKey;
		}

		public long getTimeout() {
			return timeout;
		}

		private void dispense(Direction direction) {
			final Level world = getLevel();
			if (world != null && !world.isClientSide()) {
				Init.sendMessageC2S(OperationProcessor.NEARBY_DEPOTS, world.getServer(), world, new NearbyAreasRequest<>(Init.blockPosToPosition(getBlockPos()), 0), nearbyAreasResponse -> {
					for (final Depot depot : nearbyAreasResponse.getDepots()) {
						if (dispenseBasicDriverKey) {
							spawnItemStack(world, depot, Items.BASIC_DRIVER_KEY.get().getDefaultInstance(), direction);
						}

						if (dispenseAdvancedDriverKey) {
							spawnItemStack(world, depot, Items.ADVANCED_DRIVER_KEY.get().getDefaultInstance(), direction);
						}

						if (dispenseGuardKey) {
							spawnItemStack(world, depot, Items.GUARD_KEY.get().getDefaultInstance(), direction);
						}

						break;
					}
				}, NearbyAreasResponse.class);
			}
		}

		private void spawnItemStack(Level world, Depot depot, ItemStack itemStack, Direction direction) {
			ItemDepotDriverKey.setData(itemStack, depot, timeout);
			itemStack.setHoverName(Component.literal(String.format("%s (%s)", itemStack.getHoverName().getString(), depot.getName())));
			world.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(world, getBlockPos().getX() + direction.getStepX() + 0.5, getBlockPos().getY() + direction.getStepY() + 0.5, getBlockPos().getZ() + direction.getStepZ() + 0.5, itemStack));
		}
	}
}
