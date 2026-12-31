package org.mtr.mod.block;

import org.mtr.mapping.holder.*;
import org.mtr.mapping.tool.HolderBase;

import javax.annotation.Nonnull;
import java.util.List;

public abstract class BlockPSDAPGGlassBase extends BlockPSDAPGBase {

	@Nonnull
	@Override
	public ActionResult onUse2(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
		if (PlatformDoorSettings.open(world, pos, player)) return ActionResult.SUCCESS;
		return IBlock.checkHoldingBrush(world, player, () -> connectAdjacentGlass(world, pos, true));
	}

	@Override
	public void addBlockProperties(List<HolderBase<?>> properties) {
		properties.add(FACING);
		properties.add(HALF);
		properties.add(SIDE_EXTENDED);
	}

	/** Connect missing horizontal edges on both halves of the glass. Shift-brush can also repair stale edges. */
	static boolean connectAdjacentGlass(World world, BlockPos pos, boolean force) {
		final BlockState initial = world.getBlockState(pos);
		if (!(initial.getBlock().data instanceof BlockPSDAPGGlassBase)) return false;

		final Direction facing = IBlock.getStatePropertySafe(initial, FACING);
		final BlockPos lower = IBlock.getStatePropertySafe(initial, HALF) == DoubleBlockHalf.UPPER ? pos.down() : pos;
		boolean connected = false;
		for (int y = 0; y < 2; y++) {
			final BlockPos member = lower.up(y);
			final BlockState state = world.getBlockState(member);
			if (state.isOf(initial.getBlock()) && IBlock.getStatePropertySafe(state, FACING) == facing &&
					IBlock.getStatePropertySafe(state, HALF) == (y == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER)) {
				connected |= connectGlass(world, member, state, facing, force);
			}
		}
		return connected;
	}

	private static boolean connectGlass(World world, BlockPos pos, BlockState state, Direction facing, boolean force) {
		final BlockPos leftPos = pos.offset(facing.rotateYCounterclockwise()), rightPos = pos.offset(facing.rotateYClockwise());
		final BlockState leftState = world.getBlockState(leftPos), rightState = world.getBlockState(rightPos);
		final EnumSide current = IBlock.getStatePropertySafe(state, SIDE_EXTENDED);
		final EnumSide left = compatible(state, leftState, facing) ? IBlock.getStatePropertySafe(leftState, SIDE_EXTENDED) : null;
		final EnumSide right = compatible(state, rightState, facing) ? IBlock.getStatePropertySafe(rightState, SIDE_EXTENDED) : null;
		final boolean needsConnection = current.needsConnection(left, right);
		if (!force && !needsConnection) return false;

		if (left != null) setSide(world, leftPos, leftState, left, EnumSide.fromConnections(left.hasLeftConnection(), true));
		if (right != null) setSide(world, rightPos, rightState, right, EnumSide.fromConnections(true, right.hasRightConnection()));
		setSide(world, pos, state, current, EnumSide.fromConnections(left != null, right != null));
		return needsConnection;
	}

	private static boolean compatible(BlockState state, BlockState neighbor, Direction facing) {
		return state.isOf(neighbor.getBlock()) && IBlock.getStatePropertySafe(neighbor, FACING) == facing &&
				IBlock.getStatePropertySafe(neighbor, HALF) == IBlock.getStatePropertySafe(state, HALF);
	}

	private static void setSide(World world, BlockPos pos, BlockState state, EnumSide oldSide, EnumSide newSide) {
		if (oldSide != newSide) world.setBlockState(pos, state.with(new Property<>(SIDE_EXTENDED.data), newSide));
	}
}
