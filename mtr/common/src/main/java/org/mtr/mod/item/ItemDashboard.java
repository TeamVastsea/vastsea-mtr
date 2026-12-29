package org.mtr.mod.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import org.mtr.core.data.*;
import org.mtr.core.data.Position;
import org.mtr.core.operation.DataRequest;
import org.mtr.core.operation.DataResponse;
import org.mtr.core.serializer.JsonReader;
import org.mtr.core.servlet.OperationProcessor;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArraySet;
import org.mtr.mod.Init;
import org.mtr.mod.Keys;
import org.mtr.mod.client.CustomResourceLoader;
import org.mtr.mod.packet.PacketOpenDashboardScreen;

import javax.annotation.Nullable;
import java.util.Comparator;

public class ItemDashboard extends Item {

	private final TransportMode transportMode;

	private static final int SEARCH_RADIUS = 5;

	public ItemDashboard(TransportMode transportMode, Item.Properties itemSettings) {
		super(itemSettings.stacksTo(1));
		this.transportMode = transportMode;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
		if (Keys.DEBUG && user.isShiftKeyDown()) {
			if (world.isClientSide()) {
				CustomResourceLoader.reload();
			}
		} else {
			if (!world.isClientSide()) {
				if (user.isShiftKeyDown()) {
					final Position playerPosition = Init.blockPosToPosition(user.blockPosition());
					Init.sendMessageC2S(OperationProcessor.GET_DATA, world.getServer(), world, new DataRequest(user.getUUID(), playerPosition, SEARCH_RADIUS), dataResponse -> {
						final ClientData tempClientData = new ClientData();
						new DataResponse(new JsonReader(Utilities.getJsonObjectFromData(dataResponse)), tempClientData).write();
						final Station station = findNearbyArea(playerPosition, tempClientData.stations);
						final Depot depot = findNearbyArea(playerPosition, tempClientData.depots);

						if (station != null) {
							final Platform platform = findNearbySavedRail(playerPosition, station.savedRails, tempClientData);
							if (platform == null) {
								PacketOpenDashboardScreen.sendDirectlyToServer(((ServerLevel) world), ((ServerPlayer) user), transportMode, PacketOpenDashboardScreen.ScreenType.STATION, station.getId());
							} else {
								PacketOpenDashboardScreen.sendDirectlyToServer(((ServerLevel) world), ((ServerPlayer) user), transportMode, PacketOpenDashboardScreen.ScreenType.PLATFORM, platform.getId());
							}
						} else if (depot != null) {
							final Siding siding = findNearbySavedRail(playerPosition, depot.savedRails, tempClientData);
							if (siding == null) {
								PacketOpenDashboardScreen.sendDirectlyToServer(((ServerLevel) world), ((ServerPlayer) user), transportMode, PacketOpenDashboardScreen.ScreenType.DEPOT, depot.getId());
							} else {
								PacketOpenDashboardScreen.sendDirectlyToServer(((ServerLevel) world), ((ServerPlayer) user), transportMode, PacketOpenDashboardScreen.ScreenType.SIDING, siding.getId());
							}
						} else {
							PacketOpenDashboardScreen.sendDirectlyToServer(((ServerLevel) world), ((ServerPlayer) user), transportMode);
						}
					}, DataResponse.class);
				} else {
					PacketOpenDashboardScreen.sendDirectlyToServer(((ServerLevel) world), ((ServerPlayer) user), transportMode);
				}
			}
		}
		return super.use(world, user, hand);
	}

	@Nullable
	private static <T extends AreaBase<T, U>, U extends SavedRailBase<U, T>> T findNearbyArea(Position position, ObjectArraySet<T> areas) {
		return areas.stream().filter(area -> area.inArea(position)).findFirst().orElse(null);
	}

	@Nullable
	private static <T extends SavedRailBase<T, U>, U extends AreaBase<U, T>> T findNearbySavedRail(Position position, ObjectArraySet<T> rails, Data data) {
		return rails.stream().filter(rail -> rail.closeTo(position, SEARCH_RADIUS)).min(Comparator.comparingDouble(rail -> rail.getApproximateClosestDistance(position, data))).orElse(null);
	}
}
