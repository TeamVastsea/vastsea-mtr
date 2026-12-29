package org.mtr.mod.screen;

import net.minecraft.client.gui.screens.Screen;
import org.mtr.mod.packet.PacketNetwork;

import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketDeleteRailAction;

public class RailActionsScreen extends MTRScreenBase implements IGui {

	private final DashboardList railActionsList;

	public RailActionsScreen(Screen previousScreen) {
		super(previousScreen);
		railActionsList = new DashboardList(null, null, null, null, null, this::onDelete, null, () -> "", text -> {
		});
	}

	@Override
	protected void init() {
		super.init();
		railActionsList.x = SQUARE_SIZE;
		railActionsList.y = SQUARE_SIZE * 2;
		railActionsList.width = width - SQUARE_SIZE * 2;
		railActionsList.height = height - SQUARE_SIZE * 2;
		railActionsList.init(this::addRenderableWidget);
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		railActionsList.render(graphicsHolder);
		graphicsHolder.drawCenteredText(TranslationProvider.GUI_MTR_RAIL_ACTIONS.getMutableText(), width / 2, SQUARE_SIZE + TEXT_PADDING, ARGB_WHITE);
		super.render(graphicsHolder, mouseX, mouseY, delta);
	}

	@Override
	public void mouseMoved(double mouseX, double mouseY) {
		railActionsList.mouseMoved(mouseX, mouseY);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		railActionsList.mouseScrolled(mouseX, mouseY, amount);
		return super.mouseScrolled(mouseX, mouseY, amount);
	}

	@Override
	public void tick() {
		railActionsList.tick();
		railActionsList.setData(MinecraftClientData.getInstance().railActions, false, false, false, false, false, true);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void onDelete(DashboardListItem dashboardListItem, int index) {
		PacketNetwork.Client.sendPacketToServer(new PacketDeleteRailAction(dashboardListItem.id));
	}
}
