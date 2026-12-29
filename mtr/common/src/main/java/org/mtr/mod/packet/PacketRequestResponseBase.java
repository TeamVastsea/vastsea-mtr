package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import org.mtr.core.serializer.JsonReader;
import org.mtr.core.serializer.SerializedDataBase;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.com.google.gson.JsonObject;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import org.mtr.mod.Init;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Sends a round trip request/response. This is meant to be used on the Minecraft client only.
 * <p>
 * Minecraft client -> Minecraft server -> Transport Simulation Core -> Minecraft server -> Minecraft client
 */
public abstract class PacketRequestResponseBase extends PacketHandler {

	private final String content;

	public PacketRequestResponseBase(FriendlyByteBuf packetBufferReceiver) {
		content = packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH);
	}

	public PacketRequestResponseBase(String content) {
		this.content = content;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		packetBufferSender.writeUtf(content, PacketHandler.MAX_STRING_LENGTH);
	}

	@Override
	public final void runServer(MinecraftServer minecraftServer, ServerPlayer serverPlayerEntity) {
		runServerOutbound(serverPlayerEntity.serverLevel(), serverPlayerEntity);
	}

	@Override
	public final void runClient() {
		runClientInbound(new JsonReader(Utilities.parseJson(content)));
	}

	protected void runServerOutbound(ServerLevel serverWorld, @Nullable ServerPlayer serverPlayerEntity) {
		Init.sendMessageC2S(getKey(), serverWorld.getServer(), serverWorld, getDataInstance(new JsonReader(Utilities.parseJson(content))), responseType() == ResponseType.NONE ? null : responseData -> {
			final JsonObject responseJson = Utilities.getJsonObjectFromData(responseData);
			if (responseType() == ResponseType.PLAYER) {
				if (serverPlayerEntity != null) {
					PacketNetwork.sendPacketToClient(serverPlayerEntity, getInstance(responseJson.toString()));
				}
			} else {
				serverWorld.players().forEach( serverPlayerEntityNew -> PacketNetwork.sendPacketToClient(serverPlayerEntityNew, getInstance(responseJson.toString())));
			}
			runServerInbound(serverWorld, responseJson);
		}, SerializedDataBase.class);
	}

	protected void runServerInbound(ServerLevel serverWorld, JsonObject jsonObject) {
	}

	protected void runClientInbound(JsonReader jsonReader) {
	}

	/**
	 * @param content the content being sent from the Minecraft server to the Minecraft client
	 * @return an instance of the packet (should be constructed using {@link #PacketRequestResponseBase(String)})
	 */
	protected abstract PacketRequestResponseBase getInstance(String content);

	protected abstract SerializedDataBase getDataInstance(JsonReader jsonReader);

	@Nonnull
	protected abstract String getKey();

	/**
	 * If a response is needed, override {@link #runClient()}.
	 *
	 * @return whether this request expects a response from the POST request
	 */
	protected abstract ResponseType responseType();

	protected enum ResponseType {
		NONE, PLAYER, ALL
	}
}
