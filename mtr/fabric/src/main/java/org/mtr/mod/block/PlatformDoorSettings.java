package org.mtr.mod.block;

import org.mtr.mapping.holder.*;
import org.mtr.mapping.mapper.DirectionHelper;
import org.mtr.mod.Init;
import org.mtr.mod.Items;
import org.mtr.mod.packet.PacketOpenPlatformDoorSettings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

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

	public enum DisplayType {
		ARROW, ROUTE, NONE;

		public String variant(boolean apg) {
			switch (this) {
				case ARROW: return apg ? "apg_arrow" : "psd_arrow";
				case ROUTE: return apg ? "apg_route" : "psd_route";
				default: return "color_strip";
			}
		}
	}

	public static DisplayType displayType(World world, BlockPos anchor, BlockState state) {
		if (state.getBlock().data instanceof BlockAPGGlass) {
			if (!isDisplay(state)) return DisplayType.NONE;
			return (Math.floorMod(anchor.getX(), 8) < 4) == (Math.floorMod(anchor.getZ(), 8) < 4) ? DisplayType.ARROW : DisplayType.ROUTE;
		}
		final BlockPSDTop.EnumPersistent persistent = IBlock.getStatePropertySafe(state, BlockPSDTop.PERSISTENT);
		switch (persistent) {
			case ARROW: return DisplayType.ARROW;
			case ROUTE: return DisplayType.ROUTE;
			case BLANK: return DisplayType.NONE;
			default:
				final Block blockBelow = world.getBlockState(anchor.down()).getBlock();
				if (blockBelow.data instanceof BlockPSDAPGDoorBase) return DisplayType.ARROW;
				return blockBelow.data instanceof BlockPSDAPGGlassEndBase ? DisplayType.NONE : DisplayType.ROUTE;
		}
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
			final boolean apg = state.getBlock().data instanceof BlockAPGGlass;
			final String previewVariant = displayType(world, anchor, anchorState).variant(apg);
			Init.REGISTRY.sendPacketToClient(ServerPlayerEntity.cast(player), new PacketOpenPlatformDoorSettings(target, style(world, anchor), direction(anchorState), apg, previewVariant, platformId(world, anchor), routeIds(world, anchor)));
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

	/** A row may contain multiple independent display groups and, for APG, door gaps between the glass. */
	private static List<BlockPos> rowDisplays(World world, BlockPos pos, Direction facing, boolean apg) {
		final List<BlockPos> members = new ArrayList<>();
		members.add(pos);
		for (Direction step : new Direction[]{facing.rotateYCounterclockwise(), facing.rotateYClockwise()}) {
			int gap = 0;
			for (BlockPos next = pos.offset(step); world.isRegionLoaded(next, next); next = next.offset(step)) {
				final BlockState state = world.getBlockState(next);
				final Object block = state.getBlock().data;
				final boolean rowMember = apg ? (block instanceof BlockAPGGlass || block instanceof BlockAPGDoor || block instanceof BlockAPGGlassEnd) &&
						IBlock.getStatePropertySafe(state, IBlock.HALF) == IBlock.DoubleBlockHalf.UPPER : block instanceof BlockPSDTop;
				if (!rowMember) {
					if (state.isAir() && ++gap <= 2) continue;
					if (!apg) {
						final BlockState below = world.getBlockState(next.down());
						if (below.getBlock().data instanceof BlockPSDDoor && IBlock.getStatePropertySafe(below, DirectionHelper.FACING) == facing) continue;
					}
					break;
				}
				if (IBlock.getStatePropertySafe(state, DirectionHelper.FACING) != facing) break;
				gap = 0;
				if (isDisplay(state)) members.add(next);
			}
		}
		return members;
	}

	public static String style(World world, BlockPos pos) {
		final BlockEntity entity = world.getBlockEntity(pos);
		return entity != null && entity.data instanceof BlockPSDTop.BlockEntityBase ? ((BlockPSDTop.BlockEntityBase) entity.data).getUiStyle() : DEFAULT_STYLE;
	}

	public static long platformId(World world, BlockPos pos) {
		final BlockEntity entity = world.getBlockEntity(pos);
		return entity != null && entity.data instanceof BlockPSDTop.BlockEntityBase ? ((BlockPSDTop.BlockEntityBase) entity.data).getUiPlatformId() : 0;
	}

	public static Set<Long> routeIds(World world, BlockPos pos) {
		final BlockEntity entity = world.getBlockEntity(pos);
		return entity != null && entity.data instanceof BlockPSDTop.BlockEntityBase ? ((BlockPSDTop.BlockEntityBase) entity.data).getUiRouteIds() : Collections.emptySet();
	}

	public static int direction(BlockState state) {
		return IBlock.getStatePropertySafe(state, state.getBlock().data instanceof BlockAPGGlass ? BlockAPGGlass.ARROW_DIRECTION : BlockPSDTop.ARROW_DIRECTION);
	}

	public static void update(World world, BlockPos pos, String style, int direction, long platformId, Set<Long> routeIds, PlayerEntity player) {
		final BlockState state = world.getBlockState(pos);
		if (!isDisplay(state) || !isStyleId(style) || direction < 0 || direction > 3) return;
		final Direction facing = IBlock.getStatePropertySafe(state, DirectionHelper.FACING);
		final List<BlockPos> row = rowDisplays(world, pos, facing, state.getBlock().data instanceof BlockAPGGlass);
		for (BlockPos member : row) {
			if (!world.canPlayerModifyAt(player, member)) return;
		}
		final Property<Integer> property = new Property<>((state.getBlock().data instanceof BlockAPGGlass ? BlockAPGGlass.ARROW_DIRECTION : BlockPSDTop.ARROW_DIRECTION).data);
		for (BlockPos member : row) {
			final BlockState memberState = world.getBlockState(member);
			world.setBlockState(member, memberState.with(property, direction));
			final BlockEntity entity = world.getBlockEntity(member);
			if (entity != null && entity.data instanceof BlockPSDTop.BlockEntityBase) ((BlockPSDTop.BlockEntityBase) entity.data).setUiSettings(style, platformId, routeIds);
		}
	}

	private PlatformDoorSettings() {}
}
