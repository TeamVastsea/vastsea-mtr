package org.mtr.mod.screen;

import gg.essential.elementa.components.ScrollComponent;
import gg.essential.elementa.components.input.UITextInput;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Route;
import org.mtr.core.data.RouteType;
import org.mtr.core.data.Station;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.core.tool.Utilities;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketCheckRouteIdHasDisabledAnnouncements;
import org.mtr.mod.packet.PacketSetRouteIdHasDisabledAnnouncements;
import org.mtr.mod.packet.PacketUpdateData;

public class EditRouteScreen extends EditNameColorScreenBase<Route> {

	private UITextInput routeNumber;
	private RouteType routeType;
	private CheckControl hidden, disableAnnouncements, clockwise, anticlockwise;
	private Skin routeTypeButton;

	public EditRouteScreen(Route route, ScreenExtension previousScreenExtension) {
		super(route, TranslationProvider.GUI_MTR_ROUTE_NAME, TranslationProvider.GUI_MTR_ROUTE_COLOR, previousScreenExtension);
		routeType = route.getRouteType();
	}

	@Override
	protected void buildForm() {
		final ScrollComponent page = buildNameTab();
		routeNumber = labeledField(page, TranslationProvider.GUI_MTR_LIGHT_RAIL_ROUTE_NUMBER.getString(), data.getRouteNumber());
		if (data.getTransportMode().hasRouteTypeVariation) {
			routeTypeButton = buttonIn(row(page), routeTypeText(), 1F, () -> {
				routeType = routeType.next();
				routeTypeButton.setText(routeTypeText());
			});
		}
		hidden = checkbox(page, TranslationProvider.GUI_MTR_IS_ROUTE_HIDDEN.getString(), data.getHidden(), checked -> { });
		disableAnnouncements = checkbox(page, TranslationProvider.GUI_MTR_DISABLE_NEXT_STATION_ANNOUNCEMENTS.getString(), false, checked -> { });
		if (MinecraftClient.getInstance().getNetworkHandler() != null) {
			InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketCheckRouteIdHasDisabledAnnouncements(data.getId(), disableAnnouncements::setChecked));
		}
		if (isCircular()) {
			clockwise = checkbox(page, TranslationProvider.GUI_MTR_IS_CLOCKWISE_ROUTE.getString(), data.getCircularState() == Route.CircularState.CLOCKWISE, checked -> {
				if (checked) anticlockwise.setChecked(false);
			});
			anticlockwise = checkbox(page, TranslationProvider.GUI_MTR_IS_ANTICLOCKWISE_ROUTE.getString(), data.getCircularState() == Route.CircularState.ANTICLOCKWISE, checked -> {
				if (checked) clockwise.setChecked(false);
			});
		}
	}

	@Override
	protected void saveData() {
		super.saveData();
		if (routeNumber == null) return;
		data.setRouteNumber(routeNumber.getText());
		data.setRouteType(routeType);
		data.setHidden(hidden.isChecked());
		data.setCircularState(clockwise == null ? Route.CircularState.NONE : clockwise.isChecked() ? Route.CircularState.CLOCKWISE : anticlockwise.isChecked() ? Route.CircularState.ANTICLOCKWISE : Route.CircularState.NONE);
		MinecraftClientData.getInstance().setRouteIdHasDisabledAnnouncements(data.getId(), disableAnnouncements.isChecked());
		InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getDashboardInstance()).addRoute(data)));
		InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketSetRouteIdHasDisabledAnnouncements(data.getId(), disableAnnouncements.isChecked()));
	}

	private boolean isCircular() {
		if (data.getRoutePlatforms().isEmpty()) return false;
		final Platform first = Utilities.getElement(data.getRoutePlatforms(), 0).platform;
		final Platform last = Utilities.getElement(data.getRoutePlatforms(), -1).platform;
		final Station firstStation = first == null ? null : first.area;
		final Station lastStation = last == null ? null : last.area;
		return firstStation != null && lastStation != null && firstStation.getId() == lastStation.getId();
	}

	private String routeTypeText() {
		switch (data.getTransportMode()) {
			case TRAIN:
				return (routeType == RouteType.LIGHT_RAIL ? TranslationProvider.GUI_MTR_ROUTE_TYPE_TRAIN_LIGHT_RAIL : routeType == RouteType.HIGH_SPEED ? TranslationProvider.GUI_MTR_ROUTE_TYPE_TRAIN_HIGH_SPEED : TranslationProvider.GUI_MTR_ROUTE_TYPE_TRAIN_NORMAL).getString();
			case BOAT:
				return (routeType == RouteType.LIGHT_RAIL ? TranslationProvider.GUI_MTR_ROUTE_TYPE_BOAT_LIGHT_RAIL : routeType == RouteType.HIGH_SPEED ? TranslationProvider.GUI_MTR_ROUTE_TYPE_BOAT_HIGH_SPEED : TranslationProvider.GUI_MTR_ROUTE_TYPE_BOAT_NORMAL).getString();
			default:
				return "";
		}
	}
}
