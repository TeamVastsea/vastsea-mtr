package org.mtr.mod.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.server.level.ServerLevel;

import org.mtr.core.data.Rail;
import org.mtr.core.data.TransportMode;
import org.mtr.core.tool.Angle;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.mtr.mod.Init;
import org.mtr.mod.Items;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.ClientPacketHelper;
import org.mtr.mod.packet.PacketDeleteData;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

public class BlockNode extends BlockWaterloggable implements IBlock, SimpleWaterloggedBlock {

	public final TransportMode transportMode;

	public static final BooleanProperty FACING = BooleanProperty.create("facing");
	public static final BooleanProperty IS_22_5 = BooleanProperty.create("is_22_5");
	public static final BooleanProperty IS_45 = BooleanProperty.create("is_45");
	public static final BooleanProperty IS_CONNECTED = BooleanProperty.create("is_connected");

	// Allows for ghost rails to use the correct HitResult
	private static final double SHAPE_PADDING = 0.1;

	public BlockNode(TransportMode transportMode) {
		super(org.mtr.mod.Blocks.createDefaultBlockSettings(true).noOcclusion());
		this.transportMode = transportMode;
	}

	@Nonnull
	@Override
	public InteractionResult use(BlockState blockState, Level world, BlockPos blockPos, Player playerEntity, InteractionHand hand, BlockHitResult hit) {
		if (world.isClientSide() && playerEntity.isHolding(Items.BRUSH.get())) {
			final ObjectObjectImmutablePair<Rail, BlockPos> railAndBlockPos = MinecraftClientData.getInstance().getFacingRailAndBlockPos(false);
			if (railAndBlockPos == null) {
				return InteractionResult.FAIL;
			} else {
				ClientPacketHelper.openRailShapeModifierScreen(railAndBlockPos.left().getHexId());
				return InteractionResult.SUCCESS;
			}
		} else {
			return InteractionResult.FAIL;
		}
	}

	@Nonnull
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext itemPlacementContext) {
		return getStateWithAngle(super.getStateForPlacement(itemPlacementContext), itemPlacementContext.getRotation());
	}

	@Override
	public void playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
		super.playerWillDestroy(world, pos, state, player);
		if (!world.isClientSide()) {
			PacketDeleteData.sendDirectlyToServerRailNodePosition(((ServerLevel) world), Init.blockPosToPosition(pos));
		}
	}

	@Nonnull
	@Override
	public final VoxelShape getShape(BlockState blockState, BlockGetter world, BlockPos pos, CollisionContext context) {
		return Block.box(SHAPE_PADDING, getShapeY1(), SHAPE_PADDING, 16 - SHAPE_PADDING, getShapeY2(blockState), 16 - SHAPE_PADDING);
	}

	@Nonnull
	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(FACING);
		builder.add(IS_22_5);
		builder.add(IS_45);
		builder.add(IS_CONNECTED);
	}

	double getShapeY1() {
		return SHAPE_PADDING;
	}

	double getShapeY2(BlockState blockState) {
		return IBlock.getStatePropertySafe(blockState, IS_CONNECTED) ? 1 : 16 - SHAPE_PADDING;
	}

	public static void resetRailNode(ServerLevel serverWorld, BlockPos blockPos) {
		final net.minecraft.world.level.block.state.BlockState state = serverWorld.getBlockState(blockPos);
		if (state.getBlock() instanceof BlockNode) {
			serverWorld.setBlockAndUpdate(blockPos, state.setValue(BlockNode.IS_CONNECTED, false));
		}
	}

	public static float getAngle(BlockState state) {
		return (IBlock.getStatePropertySafe(state, BlockNode.FACING) ? 0 : 90) + (IBlock.getStatePropertySafe(state, BlockNode.IS_22_5) ? 22.5F : 0) + (IBlock.getStatePropertySafe(state, BlockNode.IS_45) ? 45 : 0);
	}

	public static BlockState getStateWithAngle(BlockState state, float angle) {
		final boolean continuousMovement = state.getBlock() instanceof BlockContinuousMovementNode;
		return getStateWithAngle(state, Angle.getQuadrant(angle, !continuousMovement), continuousMovement);
	}

	private static BlockState getStateWithAngle(BlockState state, int quadrant, boolean continuousMovement) {
		return state.setValue(FACING, continuousMovement ? quadrant % 4 >= 2 : quadrant % 8 >= 4)
				.setValue(IS_45, continuousMovement ? quadrant % 2 == 1 : quadrant % 4 >= 2)
				.setValue(IS_22_5, !continuousMovement && quadrant % 2 == 1)
				.setValue(IS_CONNECTED, false);
	}

	public static class BlockContinuousMovementNode extends BlockNode {

		public final boolean upper;
		public final boolean isStation;

		public BlockContinuousMovementNode(boolean upper, boolean isStation) {
			super(TransportMode.CABLE_CAR);
			this.upper = upper;
			this.isStation = isStation;
		}

		@Nonnull
		@Override
		public BlockState getStateForPlacement(BlockPlaceContext itemPlacementContext) {
			return getStateWithAngle(super.getStateForPlacement(itemPlacementContext), itemPlacementContext.getRotation());
		}

		@Override
		public void appendHoverText(ItemStack stack, @Nullable BlockGetter world, List<Component> tooltip, TooltipFlag options) {
			final String[] strings = (isStation ? TranslationProvider.TOOLTIP_MTR_CABLE_CAR_NODE_STATION : TranslationProvider.TOOLTIP_MTR_CABLE_CAR_NODE).getString().split("\n");
			for (final String string : strings) {
				tooltip.add(Component.literal(string).withStyle(ChatFormatting.GRAY));
			}
		}

		@Override
		double getShapeY1() {
			return upper ? 8 : SHAPE_PADDING;
		}

		@Override
		double getShapeY2(BlockState blockState) {
			return upper ? 16 - SHAPE_PADDING : 8;
		}
	}
}
