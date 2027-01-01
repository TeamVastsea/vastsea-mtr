package org.mtr.mod.packet;

import org.mtr.mapping.holder.*;
import org.mtr.mapping.registry.PacketHandler;
import org.mtr.mapping.tool.PacketBufferReceiver;
import org.mtr.mapping.tool.PacketBufferSender;
import org.mtr.mod.Items;
import org.mtr.mod.block.PlatformDoorSettings;

import java.util.Set;
import java.util.TreeSet;

public final class PacketUpdatePlatformDoorSettings extends PacketHandler {
	private final BlockPos pos;
	private final String style;
	private final int direction;
	private final long platformId;
	private final Set<Long> routeIds;

	public PacketUpdatePlatformDoorSettings(BlockPos pos, String style, int direction, long platformId, Set<Long> routeIds) {
		this.pos = pos;
		this.style = style;
		this.direction = direction;
		this.platformId = platformId;
		this.routeIds = new TreeSet<>(routeIds);
	}

	public PacketUpdatePlatformDoorSettings(PacketBufferReceiver buffer) {
		this(BlockPos.fromLong(buffer.readLong()), buffer.readString(), buffer.readInt(), buffer.readLong(), PacketOpenPlatformDoorSettings.readRoutes(buffer));
	}

	@Override
	public void write(PacketBufferSender buffer) {
		buffer.writeLong(pos.asLong());
		buffer.writeString(style);
		buffer.writeInt(direction);
		buffer.writeLong(platformId);
		buffer.writeInt(routeIds.size());
		routeIds.forEach(buffer::writeLong);
	}

	@Override
	public void runServer(MinecraftServer server, ServerPlayerEntity player) {
		final World world = player.getEntityWorld();
		if (player.isSpectator() || !player.isHolding(Items.BRUSH.get().asItem()) ||
				player.squaredDistanceTo(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) > 64 ||
				!world.isRegionLoaded(pos, pos)) return;
		PlatformDoorSettings.update(world, pos, style, direction, platformId, routeIds, PlayerEntity.cast(player));
	}
}
