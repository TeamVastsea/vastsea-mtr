package org.mtr.mod.packet;

import dev.architectury.networking.NetworkManager;
import dev.architectury.networking.transformers.SplitPacketTransformer;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

public final class PacketNetwork {

	private static final ResourceLocation CHANNEL = new ResourceLocation(Init.MOD_ID, "packet_v2");
	private static final Map<String, Function<FriendlyByteBuf, ? extends PacketHandler>> DECODERS = new HashMap<>();
	private static final SplitPacketTransformer SPLITTER = new SplitPacketTransformer();

	private PacketNetwork() {
	}

	public static <T extends PacketHandler> void registerPacket(Class<T> type, Function<FriendlyByteBuf, T> decoder) {
		if (DECODERS.putIfAbsent(type.getName(), decoder) != null) {
			throw new IllegalStateException("Duplicate MTR packet " + type.getName());
		}
	}

	public static void init() {
		NetworkManager.registerReceiver(NetworkManager.Side.C2S, CHANNEL, (buffer, context) -> {
			if (context.getPlayer() instanceof ServerPlayer player) {
				receive(NetworkManager.Side.C2S, buffer, context, packet ->
						packet.runServer(player.getServer(), player));
			}
		});
	}

	private static void receive(NetworkManager.Side side, FriendlyByteBuf buffer, NetworkManager.PacketContext context, Consumer<PacketHandler> consumer) {
		SPLITTER.inbound(side, CHANNEL, buffer, context, (packetSide, id, payload) -> {
			final FriendlyByteBuf copied = new FriendlyByteBuf(payload.copy());
			context.queue(() -> {
				try {
					final String name = copied.readUtf();
					final Function<FriendlyByteBuf, ? extends PacketHandler> decoder = DECODERS.get(name);
					if (decoder == null) {
						throw new IllegalArgumentException("Unknown MTR packet " + name);
					}
					consumer.accept(decoder.apply(copied));
				} finally {
					copied.release();
				}
			});
		});
	}

	private static void send(NetworkManager.Side side, PacketHandler packet, Consumer<FriendlyByteBuf> sender) {
		final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		buffer.writeUtf(packet.getClass().getName());
		packet.write(buffer);
		// Apply the Architectury splitter explicitly on both physical sides.
		// Server-to-client receiver registration occurs only on a client.
		SPLITTER.outbound(side, CHANNEL, buffer, (packetSide, id, fragment) -> sender.accept(fragment));
	}

	public static void sendPacketToClient(ServerPlayer player, PacketHandler packet) {
		final ServerPlayer nativePlayer = player;
		nativePlayer.getServer().execute(() -> send(NetworkManager.Side.S2C, packet,
				fragment -> NetworkManager.sendToPlayer(nativePlayer, CHANNEL, fragment)));
	}

	public static final class Client {

		private Client() {
		}

		public static void init() {
			NetworkManager.registerReceiver(NetworkManager.Side.S2C, CHANNEL,
					(buffer, context) -> receive(NetworkManager.Side.S2C, buffer, context, PacketHandler::runClient));
		}

		public static void sendPacketToServer(PacketHandler packet) {
			final Minecraft minecraft = Minecraft.getInstance();
			minecraft.execute(() -> {
				if (minecraft.getConnection() != null) {
					send(NetworkManager.Side.C2S, packet, fragment -> NetworkManager.sendToServer(CHANNEL, fragment));
				}
			});
		}
	}
}
