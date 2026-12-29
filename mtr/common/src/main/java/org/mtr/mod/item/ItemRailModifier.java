package org.mtr.mod.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.TransportMode;
import org.mtr.core.data.TwoPositionsBase;
import org.mtr.core.tool.Angle;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockNode;
import org.mtr.mod.data.RailType;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketDeleteData;
import org.mtr.mod.packet.PacketUpdateData;
import org.mtr.mod.packet.PacketUpdateLastRailStyles;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

public class ItemRailModifier extends ItemNodeModifierBase {

	private final boolean isOneWay;
	private final RailType railType;

	public ItemRailModifier(Item.Properties itemSettings) {
		super(true, true, true, false, itemSettings);
		isOneWay = false;
		railType = null;
	}

	public ItemRailModifier(boolean forNonContinuousMovementNode, boolean forContinuousMovementNode, boolean forAirplaneNode, boolean isOneWay, RailType railType, Item.Properties itemSettings) {
		super(forNonContinuousMovementNode, forContinuousMovementNode, forAirplaneNode, true, itemSettings);
		this.isOneWay = isOneWay;
		this.railType = railType;
	}

	@Override
	public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag options) {
		if (isConnector && railType != null && railType.canAccelerate) {
			tooltip.add(TranslationProvider.TOOLTIP_MTR_RAIL_SPEED_LIMIT.getMutableText(railType.speedLimit).withStyle(ChatFormatting.GRAY));
		}
		super.appendHoverText(stack, world, tooltip, options);
	}

	@Nonnull
	@Override
	public InteractionResult useOn(UseOnContext context) {
		final Player player = context.getPlayer();
		final CompoundTag compoundTag = context.getItemInHand().getOrCreateTag();
		if (isConnector && railType != null && player != null && player.isShiftKeyDown() && compoundTag.contains(TAG_POS)) {
			return context.getLevel().isClientSide() ? InteractionResult.SUCCESS : placeNodeAndConnect(context, compoundTag, player);
		} else {
			return super.useOn(context);
		}
	}

	@Override
	protected void onConnect(Level world, ItemStack stack, TransportMode transportMode, BlockState stateStart, BlockState stateEnd, BlockPos posStart, BlockPos posEnd, Angle facingStart, Angle facingEnd, @Nullable ServerPlayer player) {
		if (railType != null) {
			final Rail rail = createRail(player == null ? null : player.getUUID(), transportMode, stateStart, stateEnd, posStart, posEnd, facingStart, facingEnd);
			if (rail != null) {
				world.setBlockAndUpdate(posStart, stateStart.setValue(BlockNode.IS_CONNECTED, true));
				world.setBlockAndUpdate(posEnd, stateEnd.setValue(BlockNode.IS_CONNECTED, true));
				PacketUpdateData.sendDirectlyToServerRail(((ServerLevel) world), rail);
			} else if (player != null) {
				player.displayClientMessage(TranslationProvider.GUI_MTR_INVALID_ORIENTATION.getText(), true);
			}
		}
	}

	@Override
	protected void onRemove(Level world, BlockPos posStart, BlockPos posEnd, @Nullable ServerPlayer player) {
		PacketDeleteData.sendDirectlyToServerRailId(((ServerLevel) world), TwoPositionsBase.getHexId(Init.blockPosToPosition(posStart), Init.blockPosToPosition(posEnd)));
	}

	@Nullable
	public Rail createRail(@Nullable UUID uuid, TransportMode transportMode, BlockState stateStart, BlockState stateEnd, BlockPos posStart, BlockPos posEnd, Angle facingStart, Angle facingEnd) {
		if (railType != null && uuid != null) {
			final boolean isValidContinuousMovement;
			final RailType newRailType;

			if (transportMode.continuousMovement) {
				final Block blockStart = stateStart.getBlock();
				final Block blockEnd = stateEnd.getBlock();

				if (blockStart instanceof BlockNode.BlockContinuousMovementNode && blockEnd instanceof BlockNode.BlockContinuousMovementNode && ((BlockNode.BlockContinuousMovementNode) blockStart).isStation && ((BlockNode.BlockContinuousMovementNode) blockEnd).isStation) {
					isValidContinuousMovement = true;
					newRailType = railType.isSavedRail ? railType : RailType.CABLE_CAR_STATION;
				} else {
					final int differenceX = posEnd.getX() - posStart.getX();
					final int differenceZ = posEnd.getZ() - posStart.getZ();
					isValidContinuousMovement = !railType.isSavedRail && facingStart.isParallel(facingEnd)
							&& ((facingStart == Angle.N || facingStart == Angle.S) && differenceX == 0
							|| (facingStart == Angle.E || facingStart == Angle.W) && differenceZ == 0
							|| (facingStart == Angle.NE || facingStart == Angle.SW) && differenceX == -differenceZ
							|| (facingStart == Angle.SE || facingStart == Angle.NW) && differenceX == differenceZ);
					newRailType = RailType.CABLE_CAR;
				}
			} else {
				isValidContinuousMovement = true;
				newRailType = railType;
			}

			final Position positionStart = Init.blockPosToPosition(posStart);
			final Position positionEnd = Init.blockPosToPosition(posEnd);
			final Rail rail;

			switch (newRailType) {
				case PLATFORM:
					rail = Rail.newPlatformRail(positionStart, facingStart, positionEnd, facingEnd, Rail.Shape.QUADRATIC, 0, new ObjectArrayList<>(), transportMode);
					break;
				case SIDING:
					rail = Rail.newSidingRail(positionStart, facingStart, positionEnd, facingEnd, Rail.Shape.QUADRATIC, 0, new ObjectArrayList<>(), transportMode);
					break;
				case TURN_BACK:
					rail = Rail.newTurnBackRail(positionStart, facingStart, positionEnd, facingEnd, Rail.Shape.QUADRATIC, 0, new ObjectArrayList<>(), transportMode);
					break;
				default:
					rail = Rail.newRail(positionStart, facingStart, positionEnd, facingEnd, newRailType.railShape, 0, new ObjectArrayList<>(), isOneWay ? 0 : newRailType.speedLimit, newRailType.speedLimit, false, false, newRailType.canAccelerate, newRailType == RailType.RUNWAY, newRailType.hasSignal, transportMode);
			}

			if (rail.isValid() && isValidContinuousMovement) {
				return PacketUpdateLastRailStyles.SERVER_CACHE.getRailWithLastStyles(uuid, rail);
			}
		}

		return null;
	}

	@Nonnull
	private InteractionResult placeNodeAndConnect(UseOnContext context, CompoundTag compoundTag, Player player) {
		final Level world = context.getLevel();
		final BlockPos posEnd = BlockPos.of(compoundTag.getLong(TAG_POS));
		final BlockState stateEnd = world.getBlockState(posEnd);
		final Block blockEnd = stateEnd.getBlock();

		if (!(blockEnd instanceof BlockNode) || !(player != null && player instanceof ServerPlayer)) {
			return InteractionResult.FAIL;
		}

		final BlockNode blockNodeEnd = (BlockNode) blockEnd;
		if (!canConnectToNode(blockNodeEnd) || blockNodeEnd.transportMode != getTransportMode(compoundTag)) {
			return InteractionResult.FAIL;
		}

		final Vec3 hitPos = context.getClickLocation();
		final BlockPos posStart = BlockPos.containing(hitPos);
		if (posStart.equals(posEnd)) {
			return InteractionResult.FAIL;
		}

		final BlockState replacedState = world.getBlockState(posStart);
		final boolean targetContainsWater = world.getFluidState(posStart).getType() == Fluids.WATER;
		if (!replacedState.isAir() && !targetContainsWater) {
			return InteractionResult.FAIL;
		}

		final float angleEnd = BlockNode.getAngle(stateEnd);
		final float playerYaw = player.getYRot();
		final boolean continuousMovementNode = blockEnd instanceof BlockNode.BlockContinuousMovementNode;
		final float nodeAngleStart = continuousMovementNode ? angleEnd : playerYaw;
		final float railAngleStart = continuousMovementNode ? angleEnd : playerYaw + 90;
		final BlockState stateStart = BlockNode.getStateWithAngle(blockEnd.defaultBlockState(), nodeAngleStart)
				.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, targetContainsWater);
		final ObjectObjectImmutablePair<Angle, Angle> angles = Rail.getAngles(Init.blockPosToPosition(posStart), railAngleStart, Init.blockPosToPosition(posEnd), angleEnd);
		final Rail rail = createRail(player.getUUID(), blockNodeEnd.transportMode, stateStart, stateEnd, posStart, posEnd, angles.left(), angles.right());

		if (rail == null) {
			player.displayClientMessage(TranslationProvider.GUI_MTR_INVALID_ORIENTATION.getText(), true);
			return InteractionResult.FAIL;
		}

		world.setBlockAndUpdate(posStart, stateStart.setValue(BlockNode.IS_CONNECTED, true));
		world.setBlockAndUpdate(posEnd, stateEnd.setValue(BlockNode.IS_CONNECTED, true));
		PacketUpdateData.sendDirectlyToServerRail(((ServerLevel) world), rail);
		compoundTag.remove(TAG_POS);
		compoundTag.remove(TAG_TRANSPORT_MODE);
		return InteractionResult.SUCCESS;
	}

	private boolean canConnectToNode(BlockNode blockNode) {
		if (blockNode.transportMode == TransportMode.AIRPLANE) {
			return forAirplaneNode;
		} else {
			return blockNode.transportMode.continuousMovement ? forContinuousMovementNode : forNonContinuousMovementNode;
		}
	}
}
