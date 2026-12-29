package org.mtr.mod.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.AbstractWidget;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.Init;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;

public class DeleteConfirmationScreen extends MTRScreenBase implements IGui {

	private final Runnable deleteCallback;
	private final String name;
	private final MtrButton buttonYes;
	private final MtrButton buttonNo;

	private static final int BUTTON_WIDTH = 100;
	private static final int BUTTON_HALF_PADDING = 10;

	public DeleteConfirmationScreen(Runnable deleteCallback, String name, Screen previousScreen) {
		super(previousScreen);

		this.deleteCallback = deleteCallback;
		this.name = name;
		buttonYes = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.translatable("gui.yes"), button -> onYes());
		buttonNo = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.translatable("gui.no"), button -> onNo());
	}

	@Override
	protected void init() {
		super.init();
		IDrawing.setPositionAndWidth(buttonYes, width / 2 - BUTTON_WIDTH - BUTTON_HALF_PADDING, height / 2, BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonNo, width / 2 + BUTTON_HALF_PADDING, height / 2, BUTTON_WIDTH);
		addRenderableWidget(buttonYes);
		addRenderableWidget(buttonNo);
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		try {
			renderBackground(graphicsHolder);
			super.render(graphicsHolder, mouseX, mouseY, delta);
			graphicsHolder.drawCenteredText(TranslationProvider.GUI_MTR_DELETE_CONFIRMATION.getMutableText(IGui.formatStationName(name)), width / 2, height / 2 - SQUARE_SIZE * 2 + TEXT_PADDING, ARGB_WHITE);
		} catch (Exception e) {
			Init.LOGGER.error("", e);
		}
	}

	private void onYes() {
		deleteCallback.run();
		onClose();
	}

	private void onNo() {
		onClose();
	}
}
