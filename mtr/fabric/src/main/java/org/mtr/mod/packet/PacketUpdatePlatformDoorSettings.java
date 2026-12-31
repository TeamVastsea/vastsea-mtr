package org.mtr.mod.packet;

import org.mtr.mapping.holder.*;
import org.mtr.mapping.registry.PacketHandler;
import org.mtr.mapping.tool.PacketBufferReceiver;
import org.mtr.mapping.tool.PacketBufferSender;
import org.mtr.mod.Items;
import org.mtr.mod.block.PlatformDoorSettings;

public final class PacketUpdatePlatformDoorSettings extends PacketHandler {
	private final BlockPos pos;
	private final String style;
	private final int direction;

	public PacketUpdatePlatformDoorSettings(BlockPos pos, String style, int direction) {
		this.pos = pos;
		this.style = style;
		this.direction = direction;
	}

	public PacketUpdatePlatformDoorSettings(PacketBufferReceiver buffer) {
		this(BlockPos.fromLong(buffer.readLong()), buffer.readString(), buffer.readInt());
	}

	@Override
	public void write(PacketBufferSender buffer) {
		buffer.writeLong(pos.asLong());
		buffer.writeString(style);
		buffer.writeInt(direction);
	}

	@Override
	public void runServer(MinecraftServer server, ServerPlayerEntity player) {
		final World world = player.getEntityWorld();
		if (player.isSpectator() || !player.isHolding(Items.BRUSH.get().asItem()) ||
				player.squaredDistanceTo(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) > 64 ||
				!world.isRegionLoaded(pos, pos)) return;
		PlatformDoorSettings.update(world, pos, style, direction, PlayerEntity.cast(player));
	}
}
