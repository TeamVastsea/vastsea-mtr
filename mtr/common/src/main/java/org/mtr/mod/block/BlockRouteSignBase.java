package org.mtr.mod.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.server.level.ServerPlayer;

import org.mtr.mod.packet.PacketNetwork;

import net.minecraft.world.level.block.state.properties.SlabType;
import org.mtr.mod.Blocks;
import org.mtr.mod.Init;
import org.mtr.mod.packet.PacketOpenBlockEntityScreen;

import javax.annotation.Nonnull;
import java.util.List;

public abstract class BlockRouteSignBase extends BlockDirectionalDoubleBlockBase implements IBlock, EntityBlock {

	public static final IntegerProperty ARROW_DIRECTION = IntegerProperty.create("propagate_property", 0, 3);

	public BlockRouteSignBase() {
		super(Blocks.createDefaultBlockSettings(true, blockState -> 15));
	}

	@Nonnull
	@Override
	public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		final double y = hit.getLocation().y;
		final boolean isUpper = IBlock.getStatePropertySafe(state, HALF) == DoubleBlockHalf.UPPER;
		return IBlock.checkHoldingBrush(world, player, () -> {
			if (isUpper && y - Math.floor(y) > 0.8125) {
				world.setBlock(pos, state.cycle(ARROW_DIRECTION), 3);
				propagate(world, pos, Direction.DOWN, ARROW_DIRECTION, 1);
			} else {
				final net.minecraft.world.level.block.entity.BlockEntity entity = world.getBlockEntity(pos.below(isUpper ? 1 : 0));
				if (entity != null && entity instanceof BlockEntityBase) {
					PacketNetwork.sendPacketToClient(((ServerPlayer) player), new PacketOpenBlockEntityScreen(entity.getBlockPos()));
				}
			}
		});
	}

	@Override
	public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
		builder.add(HALF);
		builder.add(ARROW_DIRECTION);
	}

	public static abstract class BlockEntityBase extends SyncedBlockEntity {

		private long platformId;
		private static final String KEY_PLATFORM_ID = "platform_id";

		public BlockEntityBase(BlockEntityType<?> type, BlockPos pos, BlockState state) {
			super(type, pos, state);
		}

		@Override
		public void load(CompoundTag compoundTag) {
			super.load(compoundTag);
			platformId = compoundTag.getLong(KEY_PLATFORM_ID);
		}

		@Override
		public void saveAdditional(CompoundTag compoundTag) {
			super.saveAdditional(compoundTag);
			compoundTag.putLong(KEY_PLATFORM_ID, platformId);
		}

		public void setPlatformId(long platformId) {
			this.platformId = platformId;
			setChanged();
		}

		public long getPlatformId() {
			return platformId;
		}
	}
}
