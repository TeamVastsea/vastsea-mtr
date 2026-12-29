package org.mtr.mod.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.server.level.ServerPlayer;

import org.mtr.mod.packet.PacketNetwork;

import net.minecraft.world.level.block.state.properties.SlabType;
import org.mtr.mod.BlockEntityTypes;
import org.mtr.mod.Blocks;
import org.mtr.mod.Init;
import org.mtr.mod.packet.PacketOpenBlockEntityScreen;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

public class BlockEyeCandy extends BlockWaterloggable implements IBlock, EntityBlock {

	public BlockEyeCandy() {
		super(Blocks.createDefaultBlockSettings(true).noOcclusion());
	}

	@Nonnull
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext itemPlacementContext) {
		return super.getStateForPlacement(itemPlacementContext).setValue(FACING, itemPlacementContext.getHorizontalDirection());
	}

	@Nonnull
	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Nonnull
	@Override
	public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
		// Prevents culling optimization mods from culling our fully transparent block
		return Shapes.empty();
	}

	@Override
	public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(FACING);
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
	public RenderShape getRenderShape(BlockState state) {
		return RenderShape.ENTITYBLOCK_ANIMATED;
	}

	@Nonnull
	@Override
	public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos blockPos, BlockState blockState) {
		return new BlockEntity(blockPos, blockState);
	}

	public static class BlockEntity extends SyncedBlockEntity {

		private String modelId = "";
		private float translateX, translateY, translateZ;
		private float rotateX, rotateY, rotateZ;
		private boolean fullBrightness;

		private static final String KEY_MODEL_ID = "prefabId";
		private static final String KEY_TRANSLATE_X = "translateX";
		private static final String KEY_TRANSLATE_Y = "translateY";
		private static final String KEY_TRANSLATE_Z = "translateZ";
		private static final String KEY_ROTATE_X = "rotateX";
		private static final String KEY_ROTATE_Y = "rotateY";
		private static final String KEY_ROTATE_Z = "rotateZ";
		private static final String KEY_FULL_BRIGHTNESS = "fullLight";

		public BlockEntity(BlockPos pos, BlockState state) {
			super(BlockEntityTypes.EYE_CANDY.get(), pos, state);
		}

		@Override
		public void load(CompoundTag compoundTag) {
			super.load(compoundTag);
			modelId = compoundTag.getString(KEY_MODEL_ID);
			translateX = compoundTag.getFloat(KEY_TRANSLATE_X);
			translateY = compoundTag.getFloat(KEY_TRANSLATE_Y);
			translateZ = compoundTag.getFloat(KEY_TRANSLATE_Z);
			rotateX = compoundTag.getFloat(KEY_ROTATE_X);
			rotateY = compoundTag.getFloat(KEY_ROTATE_Y);
			rotateZ = compoundTag.getFloat(KEY_ROTATE_Z);
			fullBrightness = compoundTag.getBoolean(KEY_FULL_BRIGHTNESS);
		}

		@Override
		public void saveAdditional(CompoundTag compoundTag) {
			super.saveAdditional(compoundTag);
			compoundTag.putString(KEY_MODEL_ID, modelId);
			compoundTag.putFloat(KEY_TRANSLATE_X, translateX);
			compoundTag.putFloat(KEY_TRANSLATE_Y, translateY);
			compoundTag.putFloat(KEY_TRANSLATE_Z, translateZ);
			compoundTag.putFloat(KEY_ROTATE_X, rotateX);
			compoundTag.putFloat(KEY_ROTATE_Y, rotateY);
			compoundTag.putFloat(KEY_ROTATE_Z, rotateZ);
			compoundTag.putBoolean(KEY_FULL_BRIGHTNESS, fullBrightness);
		}

		public void setData(String modelId, float translateX, float translateY, float translateZ, float rotateX, float rotateY, float rotateZ, boolean fullLight) {
			this.modelId = modelId;
			this.fullBrightness = fullLight;
			this.translateX = translateX;
			this.translateY = translateY;
			this.translateZ = translateZ;
			this.rotateX = rotateX;
			this.rotateY = rotateY;
			this.rotateZ = rotateZ;
			setChanged();
		}

		@Nullable
		public String getModelId() {
			return modelId.isEmpty() ? null : modelId;
		}

		public float getTranslateX() {
			return translateX;
		}

		public float getTranslateY() {
			return translateY;
		}

		public float getTranslateZ() {
			return translateZ;
		}

		public float getRotateX() {
			return rotateX;
		}

		public float getRotateY() {
			return rotateY;
		}

		public float getRotateZ() {
			return rotateZ;
		}

		public boolean getFullBrightness() {
			return fullBrightness;
		}
	}
}
