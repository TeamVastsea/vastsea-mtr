package org.mtr.mod.screen;

import org.mtr.mapping.holder.ButtonWidget;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.OptimizedRenderer;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.config.Client;
import org.mtr.mod.config.Config;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;

public final class ExperimentalConfigScreen extends MTRScreenBase implements IGui {

	private final Client client = Config.getClient();
	private final ButtonWidgetExtension buttonEnableGpuObjInstancing;
	private final ButtonWidgetExtension buttonEnableGpuObjVehicleInstancing;
	private final ButtonWidgetExtension buttonDone;
	private int top;

	private static final int BUTTON_WIDTH = 60;
	private static final int BUTTON_HEIGHT = TEXT_HEIGHT * 2;

	public ExperimentalConfigScreen(ConfigScreen previousScreen) {
		super(previousScreen);
		buttonEnableGpuObjInstancing = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> {
			client.toggleEnableGpuObjInstancing();
			setButtonText(button, client.getEnableGpuObjInstancing());
			Config.save();
		});
		buttonEnableGpuObjVehicleInstancing = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.literal(""), button -> {
			client.toggleEnableGpuObjVehicleInstancing();
			setButtonText(button, client.getEnableGpuObjVehicleInstancing());
			Config.save();
		});
		buttonDone = new ButtonWidgetExtension(0, 0, 0, BUTTON_HEIGHT, TextHelper.translatable("gui.done"), button -> onClose2());
	}

	@Override
	protected void init2() {
		super.init2();
		top = Math.max(TEXT_PADDING, (height - BUTTON_HEIGHT * 5) / 2);
		IDrawing.setPositionAndWidth(buttonEnableGpuObjInstancing, width - SQUARE_SIZE - BUTTON_WIDTH, top + BUTTON_HEIGHT, BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonEnableGpuObjVehicleInstancing, width - SQUARE_SIZE - BUTTON_WIDTH, top + BUTTON_HEIGHT * 2, BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonDone, (width - 150) / 2, top + BUTTON_HEIGHT * 4, 150);
		setButtonText(new ButtonWidget(buttonEnableGpuObjInstancing), client.getEnableGpuObjInstancing());
		setButtonText(new ButtonWidget(buttonEnableGpuObjVehicleInstancing), client.getEnableGpuObjVehicleInstancing());
		buttonEnableGpuObjInstancing.active = OptimizedRenderer.hasOptimizedRendering();
		buttonEnableGpuObjVehicleInstancing.active = OptimizedRenderer.hasOptimizedRendering();
		addChild(new ClickableWidget(buttonEnableGpuObjInstancing));
		addChild(new ClickableWidget(buttonEnableGpuObjVehicleInstancing));
		addChild(new ClickableWidget(buttonDone));
	}

	@Override
	public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		graphicsHolder.drawCenteredText(TextHelper.translatable("options.mtr.experimental"), width / 2, top, ARGB_WHITE);
		graphicsHolder.drawText(TranslationProvider.OPTIONS_MTR_ENABLE_GPU_OBJ_INSTANCING.getMutableText(), SQUARE_SIZE, top + BUTTON_HEIGHT + TEXT_PADDING / 2, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
		graphicsHolder.drawText(TranslationProvider.OPTIONS_MTR_ENABLE_GPU_OBJ_VEHICLE_INSTANCING.getMutableText(), SQUARE_SIZE, top + BUTTON_HEIGHT * 2 + TEXT_PADDING / 2, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
		super.render(graphicsHolder, mouseX, mouseY, delta);
	}

	private static void setButtonText(ButtonWidget button, boolean state) {
		button.setMessage((state ? TranslationProvider.OPTIONS_MTR_ON : TranslationProvider.OPTIONS_MTR_OFF).getText());
	}
}
