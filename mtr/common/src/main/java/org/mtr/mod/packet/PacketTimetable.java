package org.mtr.mod.packet;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.server.MinecraftServer;

import net.minecraft.network.FriendlyByteBuf;

import org.mtr.core.timetable.DepotTimetables;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.mtr.mod.Init;
import org.mtr.mod.InitClient;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class PacketTimetable extends PacketHandler {
    private final long depotId;
    private final String action;
    private final String value;
    public static java.util.function.Supplier<String> serverHost = () -> "localhost";
    private static final Map<Long, String> MODES = new ConcurrentHashMap<>();
    private static final java.util.Set<Long> PENDING = ConcurrentHashMap.newKeySet();

    public PacketTimetable(FriendlyByteBuf buffer) {
        this(buffer.readLong(), buffer.readUtf(PacketHandler.MAX_STRING_LENGTH), buffer.readUtf(PacketHandler.MAX_STRING_LENGTH));
    }

    private PacketTimetable(long depotId, String action, String value) {
        this.depotId = depotId;
        this.action = action;
        this.value = value;
    }

    public static void request(long depotId, String action) {
        if (isChange(action) && !PENDING.add(depotId)) return;
        if ("status".equals(action) && PENDING.contains(depotId)) return;
        PacketNetwork.Client.sendPacketToServer(new PacketTimetable(depotId, action, ""));
    }

    public static void openRoutes(org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongCollection routeIds) {
        if (routeIds.isEmpty()) return;
        String ids = routeIds.longStream().mapToObj(Long::toUnsignedString)
                .collect(java.util.stream.Collectors.joining(","));
        PacketNetwork.Client.sendPacketToServer(new PacketTimetable(0, "open-routes", ids));
    }

    private static boolean isChange(String action) {
        return "game".equals(action) || "real".equals(action) || "timetable".equals(action) || "refresh".equals(action);
    }

    public static boolean pending(long depotId) {
        return PENDING.contains(depotId);
    }

    public static void reset(long depotId) {
        if (!pending(depotId)) MODES.remove(depotId);
    }

    public static void resetClient() {
        MODES.clear();
        PENDING.clear();
    }

    public static String mode(long depotId) {
        String value = MODES.get(depotId);
        return value == null ? null : value.split("\\n", 2)[0];
    }

    public static String deployment(long depotId) {
        String value = MODES.get(depotId);
        return value == null || !value.contains("\n") ? "" : value.substring(value.indexOf('\n') + 1);
    }

    @Override
    public void write(FriendlyByteBuf buffer) {
        buffer.writeLong(depotId);
        buffer.writeUtf(action, PacketHandler.MAX_STRING_LENGTH);
        buffer.writeUtf(value, PacketHandler.MAX_STRING_LENGTH);
    }

    public static void open(ServerPlayer player, long depotId) {
        new PacketTimetable(depotId, "open", "").runServer(null, player);
    }

    @Override
    public void runServer(MinecraftServer server, ServerPlayer player) {
        if (!player.hasPermissions(2) && ("open".equals(action) || "open-routes".equals(action) || "timetable".equals(action))) {
            PacketNetwork.sendPacketToClient(player, new PacketTimetable(depotId, "change-error", "需要管理员权限。"));
            return;
        }
        final var main = Init.getSimulationMain();
        final var simulator = main == null ? null : main.getSimulator(Init.getWorldId(player.level()));
        if (simulator == null) {
            PacketNetwork.sendPacketToClient(player, new PacketTimetable(depotId, "change-error", "MTR 模拟尚未就绪。"));
            return;
        }
        if ("open".equals(action) || "open-routes".equals(action)) {
            if (Init.getServerPort() <= 0) {
                player.displayClientMessage(net.minecraft.network.chat.Component.literal("MTR 网页服务器未启用。"), false);
                return;
            }
            if ("open".equals(action)) {
                PacketOpenDashboardScreen.sendDirectlyToServer(player.serverLevel(), player,
                        org.mtr.core.data.TransportMode.TRAIN, PacketOpenDashboardScreen.ScreenType.TIMETABLE, depotId);
                return;
            }
            main.timetable.openSelectedRoutes(simulator, value).whenComplete((path, error) -> {
                if (error == null) {
                    String base = System.getProperty("mtr.timetable.url", "");
                    String address = base.isEmpty() ? Init.getServerPort() + "|" + path : base.replaceAll("/+$", "") + path;
                    player.getServer().execute(() -> PacketNetwork.sendPacketToClient(player, new PacketTimetable(depotId, "url", address)));
                } else {
                    Throwable cause = error.getCause() == null ? error : error.getCause();
                    String message = cause.getMessage() == null ? "无法打开时刻表编辑器。" : cause.getMessage();
                    player.getServer().execute(() -> PacketNetwork.sendPacketToClient(player, new PacketTimetable(depotId, "error", message)));
                }
            });
        } else if ("status".equals(action) || isChange(action)) {
            final Boolean enabled = "timetable".equals(action) ? Boolean.TRUE : "game".equals(action) || "real".equals(action) ? Boolean.FALSE : null;
            final Boolean realTime = "real".equals(action) ? Boolean.TRUE : "game".equals(action) ? Boolean.FALSE : null;
            final boolean change = isChange(action);
            DepotTimetables.query(simulator, depotId, enabled, realTime, "refresh".equals(action), player.hasPermissions(2)).whenComplete((mode, error) -> {
                player.getServer().execute(() -> {
                    if (error == null) {
                        final String scheduleMode = mode.enabled() ? "timetable" : mode.realTime() ? "real" : "game";
                        PacketNetwork.sendPacketToClient(player, new PacketTimetable(depotId, change ? "change-mode" : "mode", scheduleMode + "\n" + mode.deployment()));
                    } else {
                        PacketNetwork.sendPacketToClient(player, new PacketTimetable(depotId, change ? "change-error" : "error", error.getMessage() == null ? "时刻表操作失败" : error.getMessage()));
                    }
                });
            });
        }
    }

    @Override
    public void runClient() {
        if ("url".equals(action)) {
            final int separator = value.indexOf('|');
            if (separator < 0) Util.getPlatform().openUri(java.net.URI.create(value));
            else {
                final String host = serverHost.get();
                final String address = host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host;
                Util.getPlatform().openUri(java.net.URI.create("http://" + address + ":" + value.substring(0, separator) + value.substring(separator + 1)));
            }
        }
        else if ("change-mode".equals(action)) {
            MODES.put(depotId, value);
            PENDING.remove(depotId);
        } else if ("mode".equals(action)) {
            if (!PENDING.contains(depotId)) MODES.put(depotId, value);
        } else if ("error".equals(action) || "change-error".equals(action)) {
            if ("change-error".equals(action)) PENDING.remove(depotId);
            var player = Minecraft.getInstance().player;
            if (player != null) player.displayClientMessage(net.minecraft.network.chat.Component.literal(value), false);
        }
    }
}
