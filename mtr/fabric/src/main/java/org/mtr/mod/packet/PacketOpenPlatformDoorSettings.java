package org.mtr.mod.packet;

import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.registry.PacketHandler;
import org.mtr.mapping.tool.PacketBufferReceiver;
import org.mtr.mapping.tool.PacketBufferSender;

public final class PacketOpenPlatformDoorSettings extends PacketHandler {
	private final BlockPos pos;
	private final String style;
	private final int direction;
	private final boolean apg;

	public PacketOpenPlatformDoorSettings(BlockPos pos, String style, int direction, boolean apg) {
		this.pos = pos;
		this.style = style;
		this.direction = direction;
		this.apg = apg;
	}

	public PacketOpenPlatformDoorSettings(PacketBufferReceiver buffer) {
		this(BlockPos.fromLong(buffer.readLong()), buffer.readString(), buffer.readInt(), buffer.readBoolean());
	}

	@Override
	public void write(PacketBufferSender buffer) {
		buffer.writeLong(pos.asLong());
		buffer.writeString(style);
		buffer.writeInt(direction);
		buffer.writeBoolean(apg);
	}

	@Override
	public void runClient() {
		ClientPacketHelper.openPlatformDoorSettings(pos, style, direction, apg);
	}
}
