package org.mtr.mod.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import org.mtr.mod.packet.PacketNetwork;

import org.mtr.core.data.Lift;
import org.mtr.core.data.LiftFloor;
import org.mtr.core.data.Position;
import org.mtr.core.servlet.OperationProcessor;
import org.mtr.core.tool.Utilities;
import org.mtr.core.tool.Vector;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockLiftTrackBase;
import org.mtr.mod.block.BlockLiftTrackFloor;
import org.mtr.mod.client.CustomResourceLoader;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketOpenLiftCustomizationScreen;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class ItemLiftRefresher extends Item {

	public ItemLiftRefresher(Item.Properties itemSettings) {
		super(itemSettings.stacksTo(1));
	}

	@Nonnull
	@Override
	public InteractionResult useOn(UseOnContext context) {
		final Level world = context.getLevel();
		final Player playerEntity = context.getPlayer();

		if (world.isClientSide() || playerEntity == null) {
			return super.useOn(context);
		} else {
			final BlockPos blockPos = context.getClickedPos();
			final ObjectOpenHashSet<BlockPos> blacklistedBlockPos = new ObjectOpenHashSet<>();

			final ObjectArrayList<LiftFloor> liftFloors1 = new ObjectArrayList<>();
			if (!findPath(world, blockPos, null, liftFloors1, new ObjectArrayList<>(), blacklistedBlockPos, true, false)) {
				playerEntity.displayClientMessage(TranslationProvider.GUI_MTR_LIFT_TRACK_REQUIRED.getText(), true);
				return InteractionResult.FAIL;
			}

			blacklistedBlockPos.remove(blockPos);
			final ObjectArrayList<LiftFloor> liftFloors2 = new ObjectArrayList<>();
			findPath(world, blockPos, null, liftFloors2, new ObjectArrayList<>(), blacklistedBlockPos, false, false);

			if (liftFloors1.isEmpty() && liftFloors2.isEmpty()) {
				return InteractionResult.FAIL;
			}

			final ObjectArrayList<LiftFloor> liftFloors = new ObjectArrayList<>();
			liftFloors.addAll(reverseList(liftFloors1));
			liftFloors.addAll(liftFloors2);

			if (liftFloors.size() == 1) {
				playerEntity.displayClientMessage(TranslationProvider.GUI_MTR_LIFT_MIN_FLOORS_REQUIRED.getText(), true);
				return InteractionResult.FAIL;
			}

			final boolean needsReverse = Utilities.getElement(liftFloors, -1).getPosition().getY() < Utilities.getElement(liftFloors, 0).getPosition().getY();
			sendUpdate(((ServerLevel) world), needsReverse ? reverseList(liftFloors) : liftFloors);
			PacketNetwork.sendPacketToClient(((ServerPlayer) playerEntity), new PacketOpenLiftCustomizationScreen(Init.positionToBlockPos(liftFloors.get(0).getPosition())));
			return InteractionResult.SUCCESS;
		}
	}

	/**
	 * Find a path (of lift tracks) from one floor to another
	 */
	public static ObjectArrayList<Vector> findPath(Level world, Position startPosition, Position endPosition) {
		final ObjectOpenHashSet<BlockPos> blacklistedBlockPos = new ObjectOpenHashSet<>();
		final BlockPos startBlockPos = Init.positionToBlockPos(startPosition);

		for (int i = 0; i < 2; i++) {
			final ObjectArrayList<LiftFloor> liftFloors = new ObjectArrayList<>();
			final ObjectArrayList<Vector> liftTrackPositions = new ObjectArrayList<>();
			if (findPath(world, startBlockPos, null, liftFloors, liftTrackPositions, blacklistedBlockPos, false, true)) {
				if (liftFloors.size() == 1 && liftFloors.get(0).getPosition().equals(endPosition)) {
					return liftTrackPositions;
				}
				blacklistedBlockPos.remove(startBlockPos);
			}
		}

		return ObjectArrayList.of(new Vector(startPosition.getX(), startPosition.getY(), startPosition.getZ()), new Vector(endPosition.getX(), endPosition.getY(), endPosition.getZ()));
	}

	/**
	 * Find a path (both lift tracks and lift track floors)
	 */
	private static boolean findPath(Level world, BlockPos blockPos, @Nullable Direction direction, ObjectArrayList<LiftFloor> liftFloors, ObjectArrayList<Vector> liftTrackPositions, ObjectOpenHashSet<BlockPos> blacklistedBlockPos, boolean addFirstFloor, boolean findOneFloorOnly) {
		if (blacklistedBlockPos.contains(blockPos)) {
			return false;
		}

		blacklistedBlockPos.add(blockPos);
		final BlockState blockState = world.getBlockState(blockPos);
		final Block block = blockState.getBlock();

		if (!(block instanceof BlockLiftTrackBase)) {
			return false;
		}

		final ObjectArrayList<Direction> connectingDirections = ((BlockLiftTrackBase) (block)).getConnectingDirections(blockState);

		if (direction != null && !connectingDirections.contains(direction.getOpposite())) {
			return false;
		}

		liftTrackPositions.add(((BlockLiftTrackBase) block).getCenterPoint(blockPos, blockState));
		final BlockEntity blockEntity = world.getBlockEntity(blockPos);
		if (addFirstFloor && blockEntity != null && blockEntity instanceof BlockLiftTrackFloor.BlockEntity) {
			liftFloors.add(new LiftFloor(
					Init.blockPosToPosition(blockPos),
					((BlockLiftTrackFloor.BlockEntity) (blockEntity)).getFloorNumber(),
					((BlockLiftTrackFloor.BlockEntity) (blockEntity)).getFloorDescription()
			));

			if (findOneFloorOnly) {
				return true;
			}
		}

		for (final Direction connectingDirection : connectingDirections) {
			if (findPath(world, blockPos.relative(connectingDirection), connectingDirection, liftFloors, liftTrackPositions, blacklistedBlockPos, true, findOneFloorOnly)) {
				break;
			}
		}

		return true;
	}

	private static ObjectArrayList<LiftFloor> reverseList(ObjectArrayList<LiftFloor> liftFloors) {
		final ObjectArrayList<LiftFloor> liftFloorsReversed = new ObjectArrayList<>();
		for (final LiftFloor liftFloor : liftFloors) {
			liftFloorsReversed.add(0, liftFloor);
		}
		return liftFloorsReversed;
	}

	private static void sendUpdate(ServerLevel serverWorld, ObjectArrayList<LiftFloor> liftFloors) {
		final Lift lift = new Lift(new MinecraftClientData());
		lift.setFloors(liftFloors);
		lift.setDimensions(3, 2, 2, 0, 0, 0);
		lift.setStyle(CustomResourceLoader.DEFAULT_LIFT_TRANSPARENT_ID);
		Init.sendMessageC2S(OperationProcessor.GENERATE_BY_LIFT, serverWorld.getServer(), serverWorld, lift, null, null);
	}
}
