package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import org.mtr.libraries.it.unimi.dsi.fastutil.longs.Long2ObjectAVLTreeMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.PersistentStateData;

import java.util.Random;
import java.util.function.Consumer;

public final class PacketCheckRouteIdHasDisabledAnnouncements extends PacketHandler {

	private final long routeId;
	private final boolean isDisabled;
	private final long callbackId;

	private static final Long2ObjectAVLTreeMap<Consumer<Boolean>> CALLBACKS = new Long2ObjectAVLTreeMap<>();

	public PacketCheckRouteIdHasDisabledAnnouncements(FriendlyByteBuf packetBufferReceiver) {
		routeId = packetBufferReceiver.readLong();
		isDisabled = packetBufferReceiver.readBoolean();
		callbackId = packetBufferReceiver.readLong();
	}

	public PacketCheckRouteIdHasDisabledAnnouncements(long routeId, Consumer<Boolean> callback) {
		this.routeId = routeId;
		isDisabled = false;
		callbackId = new Random().nextLong();
		CALLBACKS.put(callbackId, callback);
	}

	private PacketCheckRouteIdHasDisabledAnnouncements(long routeId, boolean isDisabled, long callbackId) {
		this.routeId = routeId;
		this.isDisabled = isDisabled;
		this.callbackId = callbackId;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeLong(routeId);
		packetBufferSender.writeBoolean(isDisabled);
		packetBufferSender.writeLong(callbackId);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		final PersistentStateData persistentStateData = PersistentStateData.get(serverPlayerEntity.serverLevel());
		PacketNetwork.sendPacketToClient(serverPlayerEntity, new PacketCheckRouteIdHasDisabledAnnouncements(routeId, persistentStateData.getRouteIdHasDisabledAnnouncements(routeId), callbackId));
	}

	@Override
	public void runClient() {
		MinecraftClientData.getInstance().setRouteIdHasDisabledAnnouncements(routeId, isDisabled);
		final Consumer<Boolean> callback = CALLBACKS.remove(callbackId);
		if (callback != null) {
			callback.accept(isDisabled);
		}
	}
}
