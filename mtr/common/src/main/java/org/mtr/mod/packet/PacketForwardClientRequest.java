package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import org.mtr.libraries.it.unimi.dsi.fastutil.longs.Long2ObjectAVLTreeMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;

import javax.annotation.Nullable;
import java.util.Random;
import java.util.function.BiConsumer;

public final class PacketForwardClientRequest extends PacketHandler {

	private final String endpoint;
	private final String content;
	private final String path;
	private final long callbackId;

	private static final Long2ObjectAVLTreeMap<BiConsumer<String, String>> CALLBACKS = new Long2ObjectAVLTreeMap<>();

	public PacketForwardClientRequest(FriendlyByteBuf packetBufferReceiver) {
		endpoint = packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH);
		content = packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH);
		path = packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH);
		callbackId = packetBufferReceiver.readLong();
	}

	public PacketForwardClientRequest(String endpoint, @Nullable String content, BiConsumer<String, String> callback) {
		this.endpoint = endpoint;
		this.content = content == null ? "" : content;
		path = "";
		callbackId = new Random().nextLong();
		CALLBACKS.put(callbackId, callback);
	}

	private PacketForwardClientRequest(@Nullable String content, String path, long callbackId) {
		endpoint = "";
		this.content = content == null ? "" : content;
		this.path = path;
		this.callbackId = callbackId;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeUtf(endpoint, PacketHandler.MAX_STRING_LENGTH);
		packetBufferSender.writeUtf(content, PacketHandler.MAX_STRING_LENGTH);
		packetBufferSender.writeUtf(path, PacketHandler.MAX_STRING_LENGTH);
		packetBufferSender.writeLong(callbackId);
	}

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		Init.REQUEST_HELPER.sendRequest(
				String.format("http://localhost:%s%s", Init.getServerPort(), endpoint),
				content.isEmpty() ? null : content,
				(response, path) -> PacketNetwork.sendPacketToClient(serverPlayerEntity, new PacketForwardClientRequest(response, path, callbackId))
		);
	}

	@Override
	public void runClient() {
		final BiConsumer<String, String> callback = CALLBACKS.remove(callbackId);
		if (callback != null) {
			callback.accept(content, path);
		}
	}
}
