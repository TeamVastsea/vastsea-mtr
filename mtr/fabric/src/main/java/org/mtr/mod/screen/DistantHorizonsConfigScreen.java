package org.mtr.mod.screen;

import org.mtr.mapping.holder.ButtonWidget;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.TextHelper;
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
	private final ButtonWidgetExtension buttonRender;
	private final ButtonWidgetExtension buttonClear;
	private final ButtonWidgetExtension buttonDone;
	private int left;
	private int top;
	private String memoryUsage = "0 B";
	private long nextRefresh;

	public DistantHorizonsConfigScreen(ConfigScreen previousScreen, DistantHorizonsCompat renderer) {
		super(previousScreen);
		this.renderer = renderer;
		buttonRender = new ButtonWidgetExtension(0, 0, 0, SQUARE_SIZE, TextHelper.literal(""), button -> {
			client.setEnableDistantHorizonsRendering(!client.getEnableDistantHorizonsRendering());
			setRenderButtonText(button);
			refreshUsage();
			Config.save();
		});
		buttonClear = new ButtonWidgetExtension(0, 0, 0, SQUARE_SIZE, TranslationProvider.OPTIONS_MTR_DISTANT_HORIZONS_CLEAR_CACHE.getMutableText(), button -> {
			renderer.clearCacheUntilScreenCloses();
			refreshUsage();
		});
		buttonDone = new ButtonWidgetExtension(0, 0, 0, SQUARE_SIZE, TextHelper.translatable("gui.done"), button -> onClose2());
	}

	@Override
	protected void init2() {
		super.init2();
		final int panelWidth = Math.min(340, width - SQUARE_SIZE);
		left = (width - panelWidth) / 2;
		top = Math.max(TEXT_PADDING, (height - SQUARE_SIZE * 7) / 2);
		IDrawing.setPositionAndWidth(buttonRender, left + panelWidth - 60, top + SQUARE_SIZE, 60);
		IDrawing.setPositionAndWidth(buttonClear, left, top + SQUARE_SIZE * 4, panelWidth);
		IDrawing.setPositionAndWidth(buttonDone, left, top + SQUARE_SIZE * 6, panelWidth);
		setRenderButtonText(new ButtonWidget(buttonRender));
		refreshUsage();
		addChild(new ClickableWidget(buttonRender));
		addChild(new ClickableWidget(buttonClear));
		addChild(new ClickableWidget(buttonDone));
	}

	@Override
	public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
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

	private void drawLabel(GraphicsHolder graphicsHolder, TranslationProvider.TranslationHolder label, int row, Object... arguments) {
		graphicsHolder.drawText(label.getMutableText(arguments), left, top + SQUARE_SIZE * row + TEXT_PADDING, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
	}

	private void setRenderButtonText(ButtonWidget button) {
		button.setMessage(new Text(TextHelper.translatable(client.getEnableDistantHorizonsRendering() ? "options.on" : "options.off").data));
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
