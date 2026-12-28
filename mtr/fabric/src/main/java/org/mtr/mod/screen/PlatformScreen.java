package org.mtr.mod.screen;

import org.mtr.core.data.*;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.client.IDrawing;
import java.util.Collections;
import org.mtr.mapping.holder.MutableText;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateData;

public class PlatformScreen extends SavedRailScreenBase<Platform, Station> {

	private static final MutableText DWELL_TIME_TEXT = TranslationProvider.GUI_MTR_DWELL_TIME.getMutableText();
	private static final MutableText ROUTES_AT_PLATFORM_TEXT = TranslationProvider.GUI_MTR_ROUTES_AT_PLATFORM.getMutableText();
	private final ObjectOpenHashSet<Route> routes = new ObjectOpenHashSet<>();
	private final DashboardList routeList;
	private final ButtonWidgetExtension buttonDone;
	private String routeSearch = "";

	public PlatformScreen(Platform savedRailBase, TransportMode transportMode, ScreenExtension previousScreenExtension) {
		super(savedRailBase, transportMode, previousScreenExtension, DWELL_TIME_TEXT, ROUTES_AT_PLATFORM_TEXT);

		routeList = new DashboardList(null, null, null, null, null, null, null, () -> routeSearch, value -> routeSearch = value);
		buttonDone = new ButtonWidgetExtension(0, 0, 0, SQUARE_SIZE, TextHelper.translatable("gui.done"), button -> onClose2());
		for (Route route : MinecraftClientData.getDashboardInstance().routes) {
			for (RoutePlatformData routePlat : route.getRoutePlatforms()) {
				if (routePlat.getPlatform() != null && routePlat.getPlatform().getId() == savedRailBase.getId()) {
					routes.add(route);
				}
			}
		}
	}

	@Override
	protected void init2() {
		super.init2();
		sliderDwellTimeMin.setY2(SQUARE_SIZE * 2 + TEXT_FIELD_PADDING);
		sliderDwellTimeMin.setValue((int) Math.floor(savedRailBase.getDwellTime() / 1000F / SECONDS_PER_MINUTE));
		sliderDwellTimeSec.setY2(SQUARE_SIZE * 5 / 2 + TEXT_FIELD_PADDING);
		sliderDwellTimeSec.setValue((int) ((savedRailBase.getDwellTime() / 500) % (SECONDS_PER_MINUTE * 2)));
		routeList.x = SQUARE_SIZE;
		routeList.y = SQUARE_SIZE * (showScheduleControls ? 5 : 3);
		routeList.width = width - SQUARE_SIZE * 2;
		routeList.height = height - routeList.y - SQUARE_SIZE * 2;
		routeList.init(this::addChild);
		final ObjectArrayList<DashboardListItem> items = new ObjectArrayList<>();
		for (Route route : routes) {
			items.add(new DashboardListItem(route.getId(), route.getName() + " " + route.getRouteNumber(), route.getColor()));
		}
		Collections.sort(items);
		routeList.setData(items, false, false, false, false, false, false);
		IDrawing.setPositionAndWidth(buttonDone, SQUARE_SIZE, height - SQUARE_SIZE, width - SQUARE_SIZE * 2);
		addChild(new ClickableWidget(buttonDone));
	}

	@Override
	public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
		super.render(graphicsHolder, mouseX, mouseY, delta);
		if (showScheduleControls) {
			drawSavedRailLabel(graphicsHolder, DWELL_TIME_TEXT, SQUARE_SIZE * 2 + TEXT_FIELD_PADDING + TEXT_PADDING);
		}

		graphicsHolder.drawText(ROUTES_AT_PLATFORM_TEXT, SQUARE_SIZE, routeList.y - TEXT_HEIGHT - TEXT_PADDING, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
		routeList.render(graphicsHolder);
	}

	@Override
	public void tick2() {
		super.tick2();
		routeList.tick();
	}

	@Override
	public void mouseMoved2(double mouseX, double mouseY) {
		routeList.mouseMoved(mouseX, mouseY);
	}

	@Override
	public boolean mouseScrolled2(double mouseX, double mouseY, double amount) {
		routeList.mouseScrolled(mouseX, mouseY, amount);
		return super.mouseScrolled2(mouseX, mouseY, amount);
	}

	@Override
	public void onClose2() {
		final int minutes = sliderDwellTimeMin.getIntValue();
		final float second = sliderDwellTimeSec.getIntValue() / 2F;
		if (showScheduleControls) savedRailBase.setDwellTime((long) ((second + (long) minutes * SECONDS_PER_MINUTE) * 1000));

		InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getDashboardInstance()).addPlatform(savedRailBase)));

		super.onClose2();
	}

	@Override
	protected TranslationProvider.TranslationHolder getNumberStringKey() {
		return TranslationProvider.GUI_MTR_PLATFORM_NUMBER;
	}
}
