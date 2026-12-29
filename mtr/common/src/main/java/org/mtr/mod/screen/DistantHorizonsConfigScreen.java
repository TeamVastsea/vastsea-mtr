package org.mtr.mod.screen;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.config.Client;
import org.mtr.mod.config.Config;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.render.DistantHorizonsCompat;

import java.text.NumberFormat;

public final class DistantHorizonsConfigScreen extends MTRScreenBase implements IGui {

	private final Client client = Config.getClient();
	private final DistantHorizonsCompat renderer;
	private final MtrButton buttonRender;
	private final MtrButton buttonClear;
	private final MtrButton buttonDone;
	private int left;
	private int top;
	private String memoryUsage = "0 B";
	private long nextRefresh;

	public DistantHorizonsConfigScreen(ConfigScreen previousScreen, DistantHorizonsCompat renderer) {
		super(previousScreen);
		this.renderer = renderer;
		buttonRender = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal(""), button -> {
			client.setEnableDistantHorizonsRendering(!client.getEnableDistantHorizonsRendering());
			setRenderButtonText(button);
			refreshUsage();
			Config.save();
		});
		buttonClear = new MtrButton(0, 0, 0, SQUARE_SIZE, TranslationProvider.OPTIONS_MTR_DISTANT_HORIZONS_CLEAR_CACHE.getMutableText(), button -> {
			renderer.clearCacheUntilScreenCloses();
			refreshUsage();
		});
		buttonDone = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.translatable("gui.done"), button -> onClose());
	}

	@Override
	protected void init() {
		super.init();
		final int panelWidth = Math.min(340, width - SQUARE_SIZE);
		left = (width - panelWidth) / 2;
		top = Math.max(TEXT_PADDING, (height - SQUARE_SIZE * 7) / 2);
		IDrawing.setPositionAndWidth(buttonRender, left + panelWidth - 60, top + SQUARE_SIZE, 60);
		IDrawing.setPositionAndWidth(buttonClear, left, top + SQUARE_SIZE * 4, panelWidth);
		IDrawing.setPositionAndWidth(buttonDone, left, top + SQUARE_SIZE * 6, panelWidth);
		setRenderButtonText(buttonRender);
		refreshUsage();
		addRenderableWidget(buttonRender);
		addRenderableWidget(buttonClear);
		addRenderableWidget(buttonDone);
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		if (System.nanoTime() >= nextRefresh) {
			refreshUsage();
		}
		graphicsHolder.drawCenteredText(TranslationProvider.OPTIONS_MTR_DISTANT_HORIZONS.getMutableText(), width / 2, top, ARGB_WHITE);
		drawLabel(graphicsHolder, TranslationProvider.OPTIONS_MTR_DISTANT_HORIZONS_RENDER, 1);
		drawLabel(graphicsHolder, TranslationProvider.OPTIONS_MTR_DISTANT_HORIZONS_CACHE_MEMORY, 2, memoryUsage);
		drawLabel(graphicsHolder, TranslationProvider.OPTIONS_MTR_DISTANT_HORIZONS_CACHE_DISK, 3, "0 B");
		super.render(graphicsHolder, mouseX, mouseY, delta);
	}

	private void drawLabel(GraphicsContext graphicsHolder, TranslationProvider.TranslationHolder label, int row, Object... arguments) {
		graphicsHolder.drawText(label.getMutableText(arguments), left, top + SQUARE_SIZE * row + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
	}

	private void setRenderButtonText(Button button) {
		button.setMessage(Component.translatable(client.getEnableDistantHorizonsRendering() ? "options.on" : "options.off"));
	}

	private void refreshUsage() {
		final long memoryBytes = renderer.getEstimatedCacheMemoryBytes();
		memoryUsage = formatBytes(memoryBytes);
		buttonClear.active = memoryBytes > 0;
		nextRefresh = System.nanoTime() + 500_000_000;
	}

	private static String formatBytes(long bytes) {
		if (bytes < 1024) {
			return bytes + " B";
		}
		final NumberFormat formatter = NumberFormat.getNumberInstance();
		formatter.setMaximumFractionDigits(1);
		return bytes < 1024L * 1024 ? formatter.format(bytes / 1024.0) + " KiB" : formatter.format(bytes / (1024.0 * 1024)) + " MiB";
	}
}
