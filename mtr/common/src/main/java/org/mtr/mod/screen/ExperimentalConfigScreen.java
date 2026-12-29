package org.mtr.mod.screen;

import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.AbstractWidget;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.render.engine.OptimizedRenderer;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.config.Client;
import org.mtr.mod.config.Config;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;

public final class ExperimentalConfigScreen extends MTRScreenBase implements IGui {

	private final Client client = Config.getClient();
	private final MtrButton buttonEnableGpuObjInstancing;
	private final MtrButton buttonEnableGpuObjVehicleInstancing;
	private final MtrButton buttonDone;
	private int top;

	private static final int BUTTON_WIDTH = 60;
	private static final int BUTTON_HEIGHT = TEXT_HEIGHT * 2;

	public ExperimentalConfigScreen(ConfigScreen previousScreen) {
		super(previousScreen);
		buttonEnableGpuObjInstancing = new MtrButton(0, 0, 0, BUTTON_HEIGHT, Component.literal(""), button -> {
			client.toggleEnableGpuObjInstancing();
			setButtonText(button, client.getEnableGpuObjInstancing());
			Config.save();
		});
		buttonEnableGpuObjVehicleInstancing = new MtrButton(0, 0, 0, BUTTON_HEIGHT, Component.literal(""), button -> {
			client.toggleEnableGpuObjVehicleInstancing();
			setButtonText(button, client.getEnableGpuObjVehicleInstancing());
			Config.save();
		});
		buttonDone = new MtrButton(0, 0, 0, BUTTON_HEIGHT, Component.translatable("gui.done"), button -> onClose());
	}

	@Override
	protected void init() {
		super.init();
		top = Math.max(TEXT_PADDING, (height - BUTTON_HEIGHT * 5) / 2);
		IDrawing.setPositionAndWidth(buttonEnableGpuObjInstancing, width - SQUARE_SIZE - BUTTON_WIDTH, top + BUTTON_HEIGHT, BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonEnableGpuObjVehicleInstancing, width - SQUARE_SIZE - BUTTON_WIDTH, top + BUTTON_HEIGHT * 2, BUTTON_WIDTH);
		IDrawing.setPositionAndWidth(buttonDone, (width - 150) / 2, top + BUTTON_HEIGHT * 4, 150);
		setButtonText(buttonEnableGpuObjInstancing, client.getEnableGpuObjInstancing());
		setButtonText(buttonEnableGpuObjVehicleInstancing, client.getEnableGpuObjVehicleInstancing());
		buttonEnableGpuObjInstancing.active = OptimizedRenderer.hasOptimizedRendering();
		buttonEnableGpuObjVehicleInstancing.active = OptimizedRenderer.hasOptimizedRendering();
		addRenderableWidget(buttonEnableGpuObjInstancing);
		addRenderableWidget(buttonEnableGpuObjVehicleInstancing);
		addRenderableWidget(buttonDone);
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		graphicsHolder.drawCenteredText(Component.translatable("options.mtr.experimental"), width / 2, top, ARGB_WHITE);
		graphicsHolder.drawText(TranslationProvider.OPTIONS_MTR_ENABLE_GPU_OBJ_INSTANCING.getMutableText(), SQUARE_SIZE, top + BUTTON_HEIGHT + TEXT_PADDING / 2, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(TranslationProvider.OPTIONS_MTR_ENABLE_GPU_OBJ_VEHICLE_INSTANCING.getMutableText(), SQUARE_SIZE, top + BUTTON_HEIGHT * 2 + TEXT_PADDING / 2, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		super.render(graphicsHolder, mouseX, mouseY, delta);
	}

	private static void setButtonText(Button button, boolean state) {
		button.setMessage((state ? TranslationProvider.OPTIONS_MTR_ON : TranslationProvider.OPTIONS_MTR_OFF).getText());
	}
}
