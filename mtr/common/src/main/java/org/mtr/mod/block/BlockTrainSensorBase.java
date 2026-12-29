package org.mtr.mod.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.server.level.ServerPlayer;

import org.mtr.mod.packet.PacketNetwork;

import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.mtr.mod.Blocks;
import org.mtr.mod.Init;
import org.mtr.mod.packet.PacketOpenBlockEntityScreen;

import javax.annotation.Nonnull;
import java.util.ArrayList;

public abstract class BlockTrainSensorBase extends Block implements EntityBlock {

	public BlockTrainSensorBase() {
		super(Blocks.createDefaultBlockSettings(true));
	}

	@Nonnull
	@Override
	public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return IBlock.checkHoldingBrush(world, player, () -> {
			final net.minecraft.world.level.block.entity.BlockEntity entity = world.getBlockEntity(pos);
			if (entity != null && entity instanceof BlockEntityBase) {
				((BlockEntityBase) entity).setChanged();
				PacketNetwork.sendPacketToClient(((ServerPlayer) player), new PacketOpenBlockEntityScreen(pos));
			}
		});
	}

	public static boolean matchesFilter(Level world, BlockPos pos, long routeId, double speed) {
		final net.minecraft.world.level.block.entity.BlockEntity entity = world.getBlockEntity(pos);
		return entity != null && entity instanceof BlockEntityBase && ((BlockEntityBase) entity).matchesFilter(routeId, speed);
	}

	public abstract static class BlockEntityBase extends SyncedBlockEntity {

		private boolean stoppedOnly;
		private boolean movingOnly;
		private final LongAVLTreeSet filterRouteIds = new LongAVLTreeSet();
		private static final String KEY_ROUTE_IDS = "route_ids";
		private static final String KEY_STOPPED_ONLY = "stopped_only";
		private static final String KEY_MOVING_ONLY = "moving_only";

		public BlockEntityBase(BlockEntityType<?> type, BlockPos pos, BlockState state) {
			super(type, pos, state);
		}

		@Override
		public void load(CompoundTag compoundTag) {
			super.load(compoundTag);
			final long[] routeIdsArray = compoundTag.getLongArray(KEY_ROUTE_IDS);
			for (final long routeId : routeIdsArray) {
				filterRouteIds.add(routeId);
			}
			stoppedOnly = compoundTag.getBoolean(KEY_STOPPED_ONLY);
			movingOnly = compoundTag.getBoolean(KEY_MOVING_ONLY);
		}

		@Override
		public void saveAdditional(CompoundTag compoundTag) {
			super.saveAdditional(compoundTag);
			compoundTag.putLongArray(KEY_ROUTE_IDS, new ArrayList<>(filterRouteIds));
			compoundTag.putBoolean(KEY_STOPPED_ONLY, stoppedOnly);
			compoundTag.putBoolean(KEY_MOVING_ONLY, movingOnly);
		}

		public boolean matchesFilter(long routeId, double speed) {
			if (!filterRouteIds.isEmpty() && !filterRouteIds.contains(routeId)) {
				return false;
			} else {
				return speed < 0 || !stoppedOnly && !movingOnly || stoppedOnly && speed == 0 || movingOnly && speed > 0;
			}
		}

		public LongAVLTreeSet getRouteIds() {
			return filterRouteIds;
		}

		public boolean getStoppedOnly() {
			return stoppedOnly;
		}

		public boolean getMovingOnly() {
			return movingOnly;
		}

		public void setData(LongAVLTreeSet filterRouteIds, boolean stoppedOnly, boolean movingOnly) {
			this.filterRouteIds.clear();
			this.filterRouteIds.addAll(filterRouteIds);
			this.stoppedOnly = stoppedOnly;
			this.movingOnly = movingOnly;
			setChanged();
		}
	}
}
