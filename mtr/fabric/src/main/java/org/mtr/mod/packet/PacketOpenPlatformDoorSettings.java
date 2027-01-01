package org.mtr.mod.packet;

import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.registry.PacketHandler;
import org.mtr.mapping.tool.PacketBufferReceiver;
import org.mtr.mapping.tool.PacketBufferSender;

import java.util.Set;
import java.util.TreeSet;

public final class PacketOpenPlatformDoorSettings extends PacketHandler {
	private final BlockPos pos;
	private final String style;
	private final int direction;
	private final long platformId;
	private final Set<Long> routeIds;
	private final boolean apg;
	private final String previewVariant;

	public PacketOpenPlatformDoorSettings(BlockPos pos, String style, int direction, boolean apg, String previewVariant, long platformId, Set<Long> routeIds) {
		this.pos = pos;
		this.style = style;
		this.direction = direction;
		this.platformId = platformId;
		this.routeIds = new TreeSet<>(routeIds);
		this.apg = apg;
		this.previewVariant = previewVariant;
	}

	public PacketOpenPlatformDoorSettings(PacketBufferReceiver buffer) {
		this(BlockPos.fromLong(buffer.readLong()), buffer.readString(), buffer.readInt(), buffer.readBoolean(), buffer.readString(), buffer.readLong(), readRoutes(buffer));
	}

	public static Set<Long> readRoutes(PacketBufferReceiver buffer) {
		final int count = buffer.readInt();
		if (count < 0 || count > 4096) throw new IllegalArgumentException("Invalid platform UI route count");
		final Set<Long> routes = new TreeSet<>();
		for (int i = 0; i < count; i++) routes.add(buffer.readLong());
		return routes;
	}

	@Override
	public void write(PacketBufferSender buffer) {
		buffer.writeLong(pos.asLong());
		buffer.writeString(style);
		buffer.writeInt(direction);
		buffer.writeBoolean(apg);
		buffer.writeString(previewVariant);
		buffer.writeLong(platformId);
		buffer.writeInt(routeIds.size());
		routeIds.forEach(buffer::writeLong);
	}

	@Override
	public void runClient() {
		ClientPacketHelper.openPlatformDoorSettings(pos, style, direction, apg, previewVariant, platformId, routeIds);
	}
}
