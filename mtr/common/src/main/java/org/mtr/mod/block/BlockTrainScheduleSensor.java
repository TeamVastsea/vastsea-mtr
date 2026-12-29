package org.mtr.mod.block;

import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.nbt.CompoundTag;
import org.mtr.mod.packet.PacketNetwork;

import org.mtr.core.operation.ArrivalResponse;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mod.BlockEntityTypes;
import org.mtr.mod.InitClient;
import org.mtr.mod.data.ArrivalsCacheClient;
import org.mtr.mod.packet.PacketTurnOnBlockEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class BlockTrainScheduleSensor extends BlockTrainPoweredSensorBase {

	public BlockTrainScheduleSensor() {
		super();
	}

	@Nonnull
	@Override
	public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos blockPos, BlockState blockState) {
		return new BlockEntity(blockPos, blockState);
	}

	@Override
	public <T extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(net.minecraft.world.level.Level level, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
		return (tickLevel, pos, tickState, entity) -> {
			if (entity.getType() == type && entity instanceof BlockEntity blockEntity) {
				blockEntity.tick();
			}
		};
	}

	public static class BlockEntity extends BlockEntityBase {

		private int seconds = 10;
		private boolean realtimeOnly = false;
		private static final String KEY_SECONDS = "seconds";
		private static final String KEY_REALTIME_ONLY = "realtime_only";

		public BlockEntity(BlockPos pos, BlockState state) {
			super(BlockEntityTypes.TRAIN_SCHEDULE_SENSOR.get(), pos, state);
		}

		public void tick() {
			tick(getLevel(), getBlockPos(), this);
		}

		@Override
		public void load(CompoundTag compoundTag) {
			seconds = compoundTag.getInt(KEY_SECONDS);
			realtimeOnly = compoundTag.getBoolean(KEY_REALTIME_ONLY);
			super.load(compoundTag);
		}

		@Override
		public void saveAdditional(CompoundTag compoundTag) {
			compoundTag.putInt(KEY_SECONDS, seconds);
			compoundTag.putBoolean(KEY_REALTIME_ONLY, realtimeOnly);
			super.saveAdditional(compoundTag);
		}

		public void setData(LongAVLTreeSet filterRouteIds, boolean stoppedOnly, boolean movingOnly, int seconds, boolean realtimeOnly) {
			this.seconds = seconds;
			this.realtimeOnly = realtimeOnly;
			setData(filterRouteIds, stoppedOnly, movingOnly);
		}

		public int getSeconds() {
			return seconds;
		}

		public boolean getRealtimeOnly() {
			return realtimeOnly;
		}

		public static <T extends SyncedBlockEntity> void tick(@Nullable Level world, BlockPos pos, T blockEntity) {
			if (world != null && world.isClientSide() && blockEntity instanceof BlockEntity) {
				InitClient.findClosePlatform(pos.above(), 5, platform -> {
					final ObjectArrayList<ArrivalResponse> arrivalResponseList = ArrivalsCacheClient.INSTANCE.requestArrivals(LongArrayList.of(platform.getId()));
					for (final ArrivalResponse arrival : arrivalResponseList) {
						if ((!((BlockEntity) blockEntity).realtimeOnly || arrival.getRealtime()) && BlockTrainSensorBase.matchesFilter(world, pos, arrival.getRouteId(), 1) && (arrival.getArrival() - ArrivalsCacheClient.INSTANCE.getMillisOffset() - System.currentTimeMillis()) / 1000 == ((BlockEntity) blockEntity).seconds) {
							PacketNetwork.Client.sendPacketToServer(new PacketTurnOnBlockEntity(pos));
							break;
						}
					}
				});
			}
		}
	}
}
