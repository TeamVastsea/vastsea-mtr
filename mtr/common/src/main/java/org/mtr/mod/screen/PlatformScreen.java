package org.mtr.mod.screen;

import net.minecraft.client.gui.screens.Screen;
import org.mtr.mod.packet.PacketNetwork;

import gg.essential.elementa.components.ScrollComponent;
import gg.essential.elementa.components.UIBlock;
import gg.essential.elementa.components.UIContainer;
import gg.essential.elementa.components.UIWrappedText;
import gg.essential.elementa.components.input.UITextInput;
import gg.essential.elementa.constraints.*;
import kotlin.Unit;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Route;
import org.mtr.core.data.RoutePlatformData;
import org.mtr.core.data.TransportMode;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateData;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class PlatformScreen extends ElementaFormScreen {

	private final Platform platform;
	private final TransportMode transportMode;
	private final List<Route> routes = new ArrayList<>();
	private UITextInput name, dwellMinutes, dwellSeconds;
	private UIContainer routeRows;

	public PlatformScreen(Platform platform, TransportMode transportMode, Screen previousScreen) {
		super(previousScreen);
		this.platform = platform;
		this.transportMode = transportMode;
		for (Route route : MinecraftClientData.getDashboardInstance().routes) {
			for (RoutePlatformData routePlatform : route.getRoutePlatforms()) {
				if (routePlatform.getPlatform() != null && routePlatform.getPlatform().getId() == platform.getId()) {
					routes.add(route);
					break;
				}
			}
		}
		Collections.sort(routes);
	}

	@Override
	protected void buildForm() {
		final ScrollComponent page = addTab(title(platform.getName()), GENERAL_ICON);
		name = labeledField(page, TranslationProvider.GUI_MTR_PLATFORM_NUMBER.getString(), platform.getName());
		name.onUpdate(value -> {
			setTabTitle(0, title(value));
			return Unit.INSTANCE;
		});
		if (!transportMode.continuousMovement) {
			label(page, TranslationProvider.GUI_MTR_DWELL_TIME.getString());
			dwellMinutes = numberField(page, TranslationProvider.GUI_MTR_MINUTES.getString(""), platform.getDwellTime() / 60000, 1, 0, 10);
			dwellSeconds = numberField(page, TranslationProvider.GUI_MTR_SECONDS.getString(""), platform.getDwellTime() % 60000 / 1000D, 0.5, 0, 59.5);
		}
		label(page, TranslationProvider.GUI_MTR_ROUTES_AT_PLATFORM.getString());
		final UITextInput search = field(page, "", TranslationProvider.GUI_MTR_SEARCH.getString());
		routeRows = new UIContainer();
		routeRows.setChildOf(page).setY(new SiblingConstraint(4)).setWidth(new RelativeConstraint()).setHeight(new ChildBasedSizeConstraint());
		search.onUpdate(text -> {
			updateRoutes(text);
			return Unit.INSTANCE;
		});
		updateRoutes("");
	}

	private void updateRoutes(String search) {
		routeRows.clearChildren();
		for (Route route : routes) {
			final String routeName = IGui.formatStationName(route.getName() + " " + route.getRouteNumber()).trim();
			if (!routeName.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))) continue;
			final UIContainer row = new UIContainer();
			row.setChildOf(routeRows).setY(new SiblingConstraint(3)).setWidth(new RelativeConstraint()).setHeight(new ChildBasedSizeConstraint());
			new UIBlock(new Color(route.getColor() & 0xFFFFFF)).setChildOf(row).setWidth(new PixelConstraint(8)).setHeight(new PixelConstraint(8));
			new UIWrappedText(routeName, false).setChildOf(row).setX(new PixelConstraint(12))
					.setWidth(new SubtractiveConstraint(new RelativeConstraint(), new PixelConstraint(12))).setColor(new Color(0x404040));
		}
	}

	private String title(String value) {
		return (IGui.formatStationName(platform.getStationName()) + "  " + TranslationProvider.GUI_MTR_PLATFORM.getString(value)).trim();
	}

	@Override
	public void onClose() {
		if (name != null) {
			platform.setName(name.getText());
			if (dwellMinutes != null) {
				final double minutes = number(dwellMinutes, platform.getDwellTime() / 60000, 0, 10);
				final double seconds = number(dwellSeconds, platform.getDwellTime() % 60000 / 1000D, 0, 59.5);
				platform.setDwellTime(Math.max(500, Math.round(Math.min(600, minutes * 60 + seconds) * 2) * 500));
			}
			PacketNetwork.Client.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getDashboardInstance()).addPlatform(platform)));
		}
		super.onClose();
	}
}
