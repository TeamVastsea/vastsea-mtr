package org.mtr.mod.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;

import org.mtr.core.data.Rail;
import org.mtr.core.data.TransportMode;
import org.mtr.core.data.TwoPositionsBase;
import org.mtr.core.operation.RailsRequest;
import org.mtr.core.operation.RailsResponse;
import org.mtr.core.servlet.OperationProcessor;
import org.mtr.core.tool.Angle;
import org.mtr.core.tool.EnumHelper;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockNode;
import org.mtr.mod.generated.lang.TranslationProvider;

import javax.annotation.Nullable;
import java.util.function.Consumer;

public abstract class ItemNodeModifierBase extends ItemBlockClickingBase {

	protected final boolean forNonContinuousMovementNode;
	protected final boolean forContinuousMovementNode;
	protected final boolean forAirplaneNode;
	protected final boolean isConnector;

	protected static final String TAG_TRANSPORT_MODE = "transport_mode";

	public ItemNodeModifierBase(boolean forNonContinuousMovementNode, boolean forContinuousMovementNode, boolean forAirplaneNode, boolean isConnector, Item.Properties itemSettings) {
		super(itemSettings.stacksTo(1));
		this.forNonContinuousMovementNode = forNonContinuousMovementNode;
		this.forContinuousMovementNode = forContinuousMovementNode;
		this.forAirplaneNode = forAirplaneNode;
		this.isConnector = isConnector;
	}

	@Override
	protected void onStartClick(UseOnContext context, CompoundTag compoundTag) {
		compoundTag.putString(TAG_TRANSPORT_MODE, ((BlockNode) context.getLevel().getBlockState(context.getClickedPos()).getBlock()).transportMode.toString());
	}

	@Override
	protected void onEndClick(UseOnContext context, BlockPos posEnd, CompoundTag compoundTag) {
		final Level world = context.getLevel();
		final BlockPos posStart = context.getClickedPos();
		final BlockState stateStart = world.getBlockState(posStart);
		final Block blockStart = stateStart.getBlock();
		final BlockState stateEnd = world.getBlockState(posEnd);
		final Player player = context.getPlayer();

		if ((player != null && player instanceof ServerPlayer) && stateEnd.getBlock() instanceof BlockNode && ((BlockNode) blockStart).transportMode.toString().equals(compoundTag.getString(TAG_TRANSPORT_MODE))) {
			if (isConnector) {
				if (!posStart.equals(posEnd)) {
					final ObjectObjectImmutablePair<Angle, Angle> angles = Rail.getAngles(Init.blockPosToPosition(posStart), BlockNode.getAngle(stateStart), Init.blockPosToPosition(posEnd), BlockNode.getAngle(stateEnd));
					onConnect(world, context.getItemInHand(), ((BlockNode) blockStart).transportMode, stateStart, stateEnd, posStart, posEnd, angles.left(), angles.right(), ((ServerPlayer) player));
				}
			} else {
				onRemove(world, posStart, posEnd, ((ServerPlayer) player));
			}
		}

		compoundTag.remove(TAG_TRANSPORT_MODE);
	}

	@Override
	protected boolean clickCondition(UseOnContext context) {
		final Level world = context.getLevel();
		final Block blockStart = world.getBlockState(context.getClickedPos()).getBlock();
		if (blockStart instanceof BlockNode) {
			final BlockNode blockNode = (BlockNode) blockStart;
			if (blockNode.transportMode == TransportMode.AIRPLANE) {
				return forAirplaneNode;
			} else {
				return blockNode.transportMode.continuousMovement ? forContinuousMovementNode : forNonContinuousMovementNode;
			}
		} else {
			return false;
		}
	}

	protected abstract void onConnect(Level world, ItemStack stack, TransportMode transportMode, BlockState stateStart, BlockState stateEnd, BlockPos posStart, BlockPos posEnd, Angle facingStart, Angle facingEnd, @Nullable ServerPlayer player);

	protected abstract void onRemove(Level world, BlockPos posStart, BlockPos posEnd, @Nullable ServerPlayer player);

	public static void getRail(Level world, BlockPos blockPos1, BlockPos blockPos2, @Nullable ServerPlayer serverPlayerEntity, Consumer<Rail> consumer) {
		Init.sendMessageC2S(
				OperationProcessor.RAILS,
				world.getServer(),
				world,
				new RailsRequest().addRailId(TwoPositionsBase.getHexId(Init.blockPosToPosition(blockPos1), Init.blockPosToPosition(blockPos2))),
				railsResponse -> {
					final ObjectImmutableList<Rail> rails = railsResponse.getRails();
					if (rails.isEmpty()) {
						if (serverPlayerEntity != null) {
							serverPlayerEntity.displayClientMessage(TranslationProvider.GUI_MTR_RAIL_NOT_FOUND_ACTION.getText(), true);
						}
					} else {
						consumer.accept(rails.get(0));
					}
				},
				RailsResponse.class
		);
	}

	public static TransportMode getTransportMode(CompoundTag compoundTag) {
		return EnumHelper.valueOf(TransportMode.TRAIN, compoundTag.getString(TAG_TRANSPORT_MODE));
	}
}
