package org.mtr.mod.block;

import org.mtr.mapping.holder.*;
import org.mtr.mapping.mapper.DirectionHelper;
import org.mtr.mod.Init;
import org.mtr.mod.Items;
import org.mtr.mod.packet.PacketOpenPlatformDoorSettings;

/** Resolves the continuous display panel independently of the glass/door model. */
public final class PlatformDoorSettings {
	public static final String DEFAULT_STYLE = "mtr:default";

	public static boolean isStyleId(String id) {
		return id.length() <= 160 && id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") && !id.contains("..");
	}

	public static boolean isDisplay(BlockState state) {
		return state.getBlock().data instanceof BlockPSDTop ||
				state.getBlock().data instanceof BlockAPGGlass && IBlock.getStatePropertySafe(state, IBlock.HALF) == IBlock.DoubleBlockHalf.UPPER;
	}

	public static BlockPos displayPosition(World world, BlockPos pos) {
		final BlockState state = world.getBlockState(pos);
		if (isDisplay(state)) return pos;
		if (state.getBlock().data instanceof BlockAPGGlass) {
			return isDisplay(world.getBlockState(pos.up())) ? pos.up() : null;
		}
		if (state.getBlock().data instanceof BlockPSDDoor || state.getBlock().data instanceof BlockPSDGlass || state.getBlock().data instanceof BlockPSDGlassEnd) {
			final BlockPos top = pos.up(IBlock.getStatePropertySafe(state, IBlock.HALF) == IBlock.DoubleBlockHalf.UPPER ? 1 : 2);
			return world.getBlockState(top).getBlock().data instanceof BlockPSDTop ? top : null;
		}
		if (state.getBlock().data instanceof BlockAPGDoor || state.getBlock().data instanceof BlockAPGGlassEnd) {
			final BlockPos upper = IBlock.getStatePropertySafe(state, IBlock.HALF) == IBlock.DoubleBlockHalf.UPPER ? pos : pos.up();
			final Direction facing = IBlock.getStatePropertySafe(state, DirectionHelper.FACING);
			for (int i = 1; i <= 3; i++) {
				for (Direction direction : new Direction[]{facing.rotateYCounterclockwise(), facing.rotateYClockwise()}) {
					final BlockPos candidate = upper.offset(direction, i);
					final BlockState candidateState = world.getBlockState(candidate);
					if (candidateState.getBlock().data instanceof BlockAPGGlass && isDisplay(candidateState) &&
							IBlock.getStatePropertySafe(candidateState, DirectionHelper.FACING) == facing) return candidate;
				}
			}
		}
		return null;
	}

	public static boolean open(World world, BlockPos pos, PlayerEntity player) {
		if (!player.isHolding(Items.BRUSH.get().asItem()) || player.isSneaking()) return false;
		final BlockPos target = displayPosition(world, pos);
		if (!world.isClient()) {
			final BlockPos glassPos;
			if (world.getBlockState(pos).getBlock().data instanceof BlockPSDAPGGlassBase || target == null) {
				glassPos = pos;
			} else {
				glassPos = world.getBlockState(target).getBlock().data instanceof BlockPSDTop ? target.down() : target;
			}
			// The first ordinary brush click restores the original glass connection action.
			// Settings open only when no eligible edge needs connecting.
			if (BlockPSDAPGGlassBase.connectAdjacentGlass(world, glassPos, false)) return true;
			if (target == null) return false;
			final BlockState state = world.getBlockState(target);
			final Direction facing = IBlock.getStatePropertySafe(state, DirectionHelper.FACING);
			final BlockPos anchor = target.offset(facing.rotateYCounterclockwise(), span(world, target, facing, true));
			final BlockState anchorState = world.getBlockState(anchor);
			Init.REGISTRY.sendPacketToClient(ServerPlayerEntity.cast(player), new PacketOpenPlatformDoorSettings(target, style(world, anchor), direction(anchorState), state.getBlock().data instanceof BlockAPGGlass));
		}
		return target != null;
	}

	public static int span(World world, BlockPos pos, Direction facing, boolean left) {
		final BlockState initial = world.getBlockState(pos);
		int count = 0;
		final Direction step = left ? facing.rotateYCounterclockwise() : facing.rotateYClockwise();
		while (IBlock.getStatePropertySafe(world.getBlockState(pos.offset(step, count)), IBlock.SIDE_EXTENDED) != (left ? IBlock.EnumSide.LEFT : IBlock.EnumSide.RIGHT) &&
				IBlock.getStatePropertySafe(world.getBlockState(pos.offset(step, count)), IBlock.SIDE_EXTENDED) != IBlock.EnumSide.SINGLE) {
			final BlockPos next = pos.offset(step, count + 1);
			if (!world.isRegionLoaded(next, next)) break;
			final BlockState state = world.getBlockState(next);
			if (!state.isOf(initial.getBlock()) || !isDisplay(state) || IBlock.getStatePropertySafe(state, DirectionHelper.FACING) != facing ||
					IBlock.getStatePropertySafe(state, IBlock.SIDE_EXTENDED) == (left ? IBlock.EnumSide.RIGHT : IBlock.EnumSide.LEFT) ||
					IBlock.getStatePropertySafe(state, IBlock.SIDE_EXTENDED) == IBlock.EnumSide.SINGLE) break;
			count++;
		}
		return count;
	}

	public static String style(World world, BlockPos pos) {
		final BlockEntity entity = world.getBlockEntity(pos);
		return entity != null && entity.data instanceof BlockPSDTop.BlockEntityBase ? ((BlockPSDTop.BlockEntityBase) entity.data).getUiStyle() : DEFAULT_STYLE;
	}

	public static int direction(BlockState state) {
		return IBlock.getStatePropertySafe(state, state.getBlock().data instanceof BlockAPGGlass ? BlockAPGGlass.ARROW_DIRECTION : BlockPSDTop.ARROW_DIRECTION);
	}

	public static void update(World world, BlockPos pos, String style, int direction, PlayerEntity player) {
		final BlockState state = world.getBlockState(pos);
		if (!isDisplay(state) || !isStyleId(style) || direction < 0 || direction > 3) return;
		final Direction facing = IBlock.getStatePropertySafe(state, DirectionHelper.FACING);
		final int left = span(world, pos, facing, true), right = span(world, pos, facing, false);
		for (int i = -left; i <= right; i++) {
			if (!world.canPlayerModifyAt(player, pos.offset(facing.rotateYClockwise(), i))) return;
		}
		final Property<Integer> property = new Property<>((state.getBlock().data instanceof BlockAPGGlass ? BlockAPGGlass.ARROW_DIRECTION : BlockPSDTop.ARROW_DIRECTION).data);
		for (int i = -left; i <= right; i++) {
			final BlockPos member = pos.offset(facing.rotateYClockwise(), i);
			final BlockState memberState = world.getBlockState(member);
			world.setBlockState(member, memberState.with(property, direction));
			final BlockEntity entity = world.getBlockEntity(member);
			if (entity != null && entity.data instanceof BlockPSDTop.BlockEntityBase) ((BlockPSDTop.BlockEntityBase) entity.data).setUiStyle(style);
		}
	}

	private PlatformDoorSettings() {}
}
