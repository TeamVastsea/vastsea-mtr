package org.mtr.mod.packet;

import net.minecraft.network.FriendlyByteBuf;

import org.mtr.core.data.TransportMode;
import org.mtr.core.operation.ListDataResponse;
import org.mtr.core.serializer.JsonReader;
import org.mtr.core.serializer.ReaderBase;
import org.mtr.core.serializer.SerializedDataBase;
import org.mtr.core.serializer.WriterBase;
import org.mtr.core.servlet.OperationProcessor;
import org.mtr.core.tool.EnumHelper;
import org.mtr.libraries.com.google.gson.JsonObject;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import org.mtr.mod.client.MinecraftClientData;

import javax.annotation.Nonnull;

public final class PacketOpenDashboardScreen extends PacketRequestResponseBase {

	private final TransportMode transportMode;
	private final ScreenType screenType;
	private final long dataId;

	public PacketOpenDashboardScreen(FriendlyByteBuf packetBufferReceiver) {
		super(packetBufferReceiver);
		transportMode = EnumHelper.valueOf(TransportMode.TRAIN, packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH));
		screenType = EnumHelper.valueOf(ScreenType.DEFAULT, packetBufferReceiver.readUtf(PacketHandler.MAX_STRING_LENGTH));
		dataId = packetBufferReceiver.readLong();
	}

	private PacketOpenDashboardScreen(String content, TransportMode transportMode) {
		super(content);
		this.transportMode = transportMode;
		this.screenType = ScreenType.DEFAULT;
		this.dataId = 0;
	}

	private PacketOpenDashboardScreen(String content, TransportMode transportMode, ScreenType screenType, long dataId) {
		super(content);
		this.transportMode = transportMode;
		this.screenType = screenType;
		this.dataId = dataId;
	}

	@Override
	public void write(FriendlyByteBuf packetBufferSender) {
		super.write(packetBufferSender);
		packetBufferSender.writeUtf(transportMode.toString(), PacketHandler.MAX_STRING_LENGTH);
		packetBufferSender.writeUtf(screenType.toString(), PacketHandler.MAX_STRING_LENGTH);
		packetBufferSender.writeLong(dataId);
	}

	@Override
	protected void runClientInbound(JsonReader jsonReader) {
		new ListDataResponse(jsonReader, MinecraftClientData.getDashboardInstance()).write();
		ClientPacketHelper.openDashboardScreen(transportMode, screenType, dataId);
	}

	@Override
	protected PacketRequestResponseBase getInstance(String content) {
		return new PacketOpenDashboardScreen(content, transportMode, screenType, dataId);
	}

	@Override
	protected SerializedDataBase getDataInstance(JsonReader jsonReader) {
		return new SerializedDataBase() {
			@Override
			public void updateData(ReaderBase readerBase) {
			}

			@Override
			public void serializeData(WriterBase writerBase) {
			}
		};
	}

	@Nonnull
	@Override
	protected String getKey() {
		return OperationProcessor.LIST_DATA;
	}

	@Override
	protected PacketRequestResponseBase.ResponseType responseType() {
		return PacketRequestResponseBase.ResponseType.PLAYER;
	}

	public static void sendDirectlyToServer(ServerLevel serverWorld, ServerPlayer serverPlayerEntity, TransportMode transportMode) {
		new PacketOpenDashboardScreen(new JsonObject().toString(), transportMode).runServerOutbound(serverWorld, serverPlayerEntity);
	}

	public static void sendDirectlyToServer(ServerLevel serverWorld, ServerPlayer serverPlayerEntity, TransportMode transportMode, ScreenType screenType, long id) {
		new PacketOpenDashboardScreen(new JsonObject().toString(), transportMode, screenType, id).runServerOutbound(serverWorld, serverPlayerEntity);
	}

	public enum ScreenType {DEFAULT, STATION, PLATFORM, DEPOT, SIDING, TIMETABLE}
}
